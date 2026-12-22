package com.vibemusic.app.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit

/**
 * Media3 DataSource backed by Square OkHttp instead of Android's legacy HttpURLConnection,
 * avoiding TLS handshake EOF failures on googlevideo CDN routes over VPN.
 */
@UnstableApi
class OkHttpStreamDataSource(
    private val client: OkHttpClient,
    private val userAgent: String
) : BaseDataSource(true) {

    class Factory(
        private val client: OkHttpClient,
        private val userAgent: String
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = OkHttpStreamDataSource(client, userAgent)
    }

    companion object {
        fun createVideoOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    private var currentDataSpec: DataSpec? = null
    private var response: Response? = null
    private var inputStream: InputStream? = null
    private var opened = false
    private var bytesToRead = C.LENGTH_UNSET.toLong()
    private var bytesRead = 0L

    override fun open(dataSpec: DataSpec): Long {
        currentDataSpec = dataSpec
        bytesRead = 0L
        transferInitializing(dataSpec)

        val urlString = dataSpec.uri.toString()
        val effectiveUa = com.vibemusic.app.data.remote.StreamHttpConfig.userAgentForUrl(urlString, userAgent)

        fun buildRequest(ua: String): Request {
            val requestBuilder = Request.Builder()
                .url(urlString)
                .header("User-Agent", ua)

            dataSpec.httpRequestHeaders.forEach { (key, value) ->
                if (!key.equals("User-Agent", ignoreCase = true) && !key.equals("Range", ignoreCase = true)) {
                    requestBuilder.header(key, value)
                }
            }

            if (dataSpec.position > 0L || dataSpec.length != C.LENGTH_UNSET.toLong()) {
                val rangeHeader = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                    "bytes=${dataSpec.position}-${dataSpec.position + dataSpec.length - 1}"
                } else {
                    "bytes=${dataSpec.position}-"
                }
                requestBuilder.header("Range", rangeHeader)
            }
            return requestBuilder.build()
        }

        var resp = try {
            client.newCall(buildRequest(effectiveUa)).execute()
        } catch (e: IOException) {
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                e,
                dataSpec,
                HttpDataSource.HttpDataSourceException.TYPE_OPEN
            )
        }

        if (!resp.isSuccessful && resp.code == 403 &&
            urlString.contains("googlevideo.com", ignoreCase = true) &&
            effectiveUa != userAgent
        ) {
            runCatching { resp.close() }
            resp = try {
                client.newCall(buildRequest(userAgent)).execute()
            } catch (e: IOException) {
                throw HttpDataSource.HttpDataSourceException.createForIOException(
                    e,
                    dataSpec,
                    HttpDataSource.HttpDataSourceException.TYPE_OPEN
                )
            }
        }

        response = resp
        if (!resp.isSuccessful) {
            val headers = resp.headers.toMultimap()
            val code = resp.code
            val message = resp.message
            closeResources()
            throw HttpDataSource.InvalidResponseCodeException(
                code,
                message,
                null,
                headers,
                dataSpec,
                Util.EMPTY_BYTE_ARRAY
            )
        }

        val body = resp.body
        val stream = body?.byteStream()
        inputStream = stream

        // If we requested a byte offset (Range) but upstream ignored Range and returned 200 OK from byte 0, skip ahead
        if (resp.code == 200 && dataSpec.position > 0L && stream != null) {
            var toSkip = dataSpec.position
            val skipBuf = ByteArray(16 * 1024)
            while (toSkip > 0L) {
                val n = stream.read(skipBuf, 0, minOf(skipBuf.size.toLong(), toSkip).toInt())
                if (n <= 0) break
                toSkip -= n
            }
        }

        bytesToRead = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            dataSpec.length
        } else {
            val contentLength = body?.contentLength() ?: -1L
            if (contentLength >= 0L) {
                if (resp.code == 200 && dataSpec.position > 0L) {
                    (contentLength - dataSpec.position).coerceAtLeast(0L)
                } else {
                    contentLength
                }
            } else {
                C.LENGTH_UNSET.toLong()
            }
        }

        opened = true
        transferStarted(dataSpec)
        return bytesToRead
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesToRead != C.LENGTH_UNSET.toLong()) {
            val remaining = bytesToRead - bytesRead
            if (remaining <= 0L) return C.RESULT_END_OF_INPUT
        }

        val toRead = if (bytesToRead == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            minOf(length.toLong(), bytesToRead - bytesRead).toInt()
        }

        val stream = inputStream ?: return C.RESULT_END_OF_INPUT
        val readCount = try {
            stream.read(buffer, offset, toRead)
        } catch (e: IOException) {
            val spec = currentDataSpec ?: throw e
            throw HttpDataSource.HttpDataSourceException.createForIOException(
                e,
                spec,
                HttpDataSource.HttpDataSourceException.TYPE_READ
            )
        }

        if (readCount < 0) {
            return C.RESULT_END_OF_INPUT
        }
        bytesRead += readCount
        bytesTransferred(readCount)
        return readCount
    }

    override fun getUri(): Uri? =
        response?.request?.url?.toString()?.let(Uri::parse) ?: currentDataSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        response?.headers?.toMultimap().orEmpty()

    override fun close() {
        currentDataSpec = null
        closeResources()
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    private fun closeResources() {
        runCatching { inputStream?.close() }
        runCatching { response?.close() }
        inputStream = null
        response = null
    }
}
