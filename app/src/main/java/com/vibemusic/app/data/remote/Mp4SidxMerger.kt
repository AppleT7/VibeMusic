package com.vibemusic.app.data.remote

import android.util.Log
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Lossless ISO-BMFF (fMP4 / .m4a) multi-SIDX merger and repair utility.
 *
 * SoundCloud / HLS AAC streams consist of an initialization segment (`ftyp` + `moov`)
 * concatenated with N media fragments (`styp` + `sidx` + `moof` + `mdat`).
 * When concatenated raw into a single `.m4a` file, standard MP4/fMP4 extractors read ONLY
 * the first 10-second `sidx` box, causing any seek > 10s (including backward seeks!) to clamp
 * or jump straight to EOF / next track.
 *
 * This utility scans top-level MP4 boxes, strips intermediate `styp` and per-segment `sidx`
 * boxes, patches `mvhd` duration when 0, and writes ONE unified master `sidx` (version 1)
 * indexing every `moof + mdat` fragment byte-accurately.
 */
object Mp4SidxMerger {

    private data class Mp4Box(
        val offset: Long,
        val size: Long,
        val headerSize: Int,
        val type: String
    )

    private data class SidxEntry(
        val referencedSize: Int,
        val durationTicks: Int
    )

    fun repairIfNeeded(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < 1024L) return false
        return runCatching {
            val boxes = scanTopLevelBoxes(file) ?: return false
            if (boxes.isEmpty() || boxes.first().type != "ftyp") return false

            val sidxBoxes = boxes.filter { it.type == "sidx" }
            val stypBoxes = boxes.filter { it.type == "styp" }
            val moofBoxes = boxes.filter { it.type == "moof" }
            val moovBox = boxes.firstOrNull { it.type == "moov" } ?: return false

            // Already a clean single-sidx fMP4 (with no leftover styp boxes) or standard non-fragmented MP4
            if (moofBoxes.isEmpty()) return false
            if (sidxBoxes.size <= 1 && stypBoxes.isEmpty()) return false

            // Parse fragment entries: pair each (moof + following mdat) with its preceding sidx duration
            var masterReferenceId = 1
            var masterTimescale = 44100
            var firstEarliestPts = 0L
            var gotFirstSidx = false

            val entries = ArrayList<SidxEntry>(moofBoxes.size)
            val fragmentsToCopy = ArrayList<Pair<Mp4Box, Mp4Box>>(moofBoxes.size)

            RandomAccessFile(file, "r").use { raf ->
                var pendingSidxDur = 0
                var i = 0
                while (i < boxes.size) {
                    val b = boxes[i]
                    when (b.type) {
                        "sidx" -> {
                            val parsed = parseSidxBox(raf, b)
                            if (parsed != null) {
                                if (!gotFirstSidx) {
                                    masterReferenceId = parsed.refId
                                    masterTimescale = parsed.timescale
                                    firstEarliestPts = parsed.earliestPts
                                    gotFirstSidx = true
                                }
                                pendingSidxDur += parsed.totalDuration
                            }
                            i++
                        }
                        "moof" -> {
                            val next = boxes.getOrNull(i + 1)
                            if (next != null && next.type == "mdat") {
                                val fragBytes = (b.size + next.size).toInt()
                                val dur = if (pendingSidxDur > 0) {
                                    pendingSidxDur
                                } else {
                                    estimateMoofDuration(raf, b) ?: (masterTimescale * 10)
                                }
                                entries.add(SidxEntry(referencedSize = fragBytes, durationTicks = dur))
                                fragmentsToCopy.add(b to next)
                                pendingSidxDur = 0
                                i += 2
                            } else {
                                i++
                            }
                        }
                        else -> i++
                    }
                }
            }

            if (entries.isEmpty() || fragmentsToCopy.isEmpty()) return false

            val totalDurationTicks = entries.sumOf { it.durationTicks.toLong() }
            val masterSidxBytes = buildMasterSidxV1(
                referenceId = masterReferenceId,
                timescale = masterTimescale,
                earliestPts = firstEarliestPts,
                entries = entries
            )

            val tmpFile = File(file.parentFile, "${file.name}.sidxtmp")
            try {
                RandomAccessFile(file, "r").use { raf ->
                    BufferedOutputStream(FileOutputStream(tmpFile), 64 * 1024).use { out ->
                        // 1. Write ftyp and any boxes before moov (excluding styp/sidx)
                        for (b in boxes) {
                            if (b.offset >= moovBox.offset) break
                            if (b.type != "styp" && b.type != "sidx") {
                                copySlice(raf, b.offset, b.size, out)
                            }
                        }

                        // 2. Read moov, patch mvhd duration if 0, and write moov
                        val moovBytes = ByteArray(moovBox.size.toInt())
                        raf.seek(moovBox.offset)
                        raf.readFully(moovBytes)
                        patchMoovMvhdDuration(moovBytes, totalDurationTicks, masterTimescale)
                        out.write(moovBytes)

                        // 3. Write single unified master sidx box immediately before first moof
                        out.write(masterSidxBytes)

                        // 4. Stream all (moof + mdat) pairs contiguously without styp or duplicate sidx
                        for ((moof, mdat) in fragmentsToCopy) {
                            copySlice(raf, moof.offset, moof.size, out)
                            copySlice(raf, mdat.offset, mdat.size, out)
                        }
                        out.flush()
                    }
                }

                if (tmpFile.length() < file.length() / 2) {
                    tmpFile.delete()
                    return false
                }
                if (file.exists()) file.delete()
                if (!tmpFile.renameTo(file)) {
                    tmpFile.copyTo(file, overwrite = true)
                    tmpFile.delete()
                }
                Log.i(
                    "Mp4SidxMerger",
                    "Repaired fMP4 '${file.name}': merged ${entries.size} fragments (${totalDurationTicks / masterTimescale.coerceAtLeast(1)}s)"
                )
                true
            } catch (t: Throwable) {
                runCatching { tmpFile.delete() }
                throw t
            }
        }.getOrElse { err ->
            Log.w("Mp4SidxMerger", "Skipped fMP4 repair for ${file.name}: ${err.message}")
            false
        }
    }

    private fun scanTopLevelBoxes(file: File): List<Mp4Box>? {
        val len = file.length()
        val result = ArrayList<Mp4Box>(64)
        RandomAccessFile(file, "r").use { raf ->
            val hdr = ByteArray(16)
            var pos = 0L
            while (pos + 8L <= len) {
                raf.seek(pos)
                raf.readFully(hdr, 0, 8)
                val bb = ByteBuffer.wrap(hdr).order(ByteOrder.BIG_ENDIAN)
                val sz32 = bb.int.toLong() and 0xFFFFFFFFL
                val type = String(hdr, 4, 4, Charsets.ISO_8859_1)
                var boxSize = sz32
                var headerSize = 8
                if (sz32 == 1L) {
                    if (pos + 16L > len) return null
                    raf.readFully(hdr, 8, 8)
                    boxSize = ByteBuffer.wrap(hdr, 8, 8).order(ByteOrder.BIG_ENDIAN).long
                    headerSize = 16
                } else if (sz32 == 0L) {
                    boxSize = len - pos
                }
                if (boxSize < headerSize || pos + boxSize > len) {
                    return null
                }
                // Validate printable 4CC
                if (type.any { it.code !in 32..126 }) return null
                result.add(Mp4Box(pos, boxSize, headerSize, type))
                pos += boxSize
            }
            if (pos != len) return null
        }
        return result
    }

    private data class ParsedSidx(
        val refId: Int,
        val timescale: Int,
        val earliestPts: Long,
        val totalDuration: Int
    )

    private fun parseSidxBox(raf: RandomAccessFile, box: Mp4Box): ParsedSidx? {
        if (box.size < 32L || box.size > 65536L) return null
        val bytes = ByteArray(box.size.toInt())
        raf.seek(box.offset)
        raf.readFully(bytes)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        bb.position(box.headerSize)
        val version = bb.get().toInt() and 0xFF
        bb.get(); bb.get(); bb.get() // flags
        val refId = bb.int
        val timescale = bb.int
        if (timescale <= 0) return null
        val earliestPts = if (version == 0) (bb.int.toLong() and 0xFFFFFFFFL) else bb.long
        if (version == 0) bb.int else bb.long // first_offset
        bb.short // reserved
        val refCount = bb.short.toInt() and 0xFFFF
        var totalDur = 0
        for (k in 0 until refCount) {
            if (bb.remaining() < 12) break
            bb.int // type + referenced_size
            val subDur = bb.int
            bb.int // sap
            if (subDur > 0) totalDur += subDur
        }
        return ParsedSidx(refId, timescale, earliestPts, totalDur)
    }

    private fun estimateMoofDuration(raf: RandomAccessFile, moof: Mp4Box): Int? {
        if (moof.size > 128 * 1024L) return null
        val bytes = ByteArray(moof.size.toInt())
        raf.seek(moof.offset)
        raf.readFully(bytes)
        // Fallback only if sidx was missing: search for trun sample_count * 1024 AAC samples
        var pos = moof.headerSize
        while (pos + 8 <= bytes.size) {
            val bb = ByteBuffer.wrap(bytes, pos, bytes.size - pos).order(ByteOrder.BIG_ENDIAN)
            val sz = bb.int
            val typ = String(bytes, pos + 4, 4, Charsets.ISO_8859_1)
            if (sz < 8 || pos + sz > bytes.size) break
            if (typ == "traf") {
                var tPos = pos + 8
                var defaultDur = 1024
                while (tPos + 8 <= pos + sz) {
                    val tbb = ByteBuffer.wrap(bytes, tPos, pos + sz - tPos).order(ByteOrder.BIG_ENDIAN)
                    val tSz = tbb.int
                    val tTyp = String(bytes, tPos + 4, 4, Charsets.ISO_8859_1)
                    if (tSz < 8 || tPos + tSz > pos + sz) break
                    if (tTyp == "tfhd" && tSz >= 16) {
                        val flags = tbb.int and 0x00FFFFFF
                        tbb.int // track_id
                        if ((flags and 0x000001) != 0 && tbb.remaining() >= 8) tbb.long
                        if ((flags and 0x000002) != 0 && tbb.remaining() >= 4) tbb.int
                        if ((flags and 0x000008) != 0 && tbb.remaining() >= 4) defaultDur = tbb.int
                    } else if (tTyp == "trun" && tSz >= 16) {
                        tbb.int // version + flags
                        val sampleCount = tbb.int
                        if (sampleCount in 1..100000) return sampleCount * defaultDur
                    }
                    tPos += tSz
                }
            }
            pos += sz
        }
        return null
    }

    private fun buildMasterSidxV1(
        referenceId: Int,
        timescale: Int,
        earliestPts: Long,
        entries: List<SidxEntry>
    ): ByteArray {
        val totalSize = 8 + 4 + 4 + 4 + 8 + 8 + 2 + 2 + entries.size * 12
        val buf = ByteBuffer.allocate(totalSize).order(ByteOrder.BIG_ENDIAN)
        buf.putInt(totalSize)
        buf.put("sidx".toByteArray(Charsets.ISO_8859_1))
        buf.put(1.toByte()) // version 1 (64-bit pts/offset)
        buf.put(0.toByte()); buf.put(0.toByte()); buf.put(0.toByte()) // flags = 0
        buf.putInt(referenceId)
        buf.putInt(timescale)
        buf.putLong(earliestPts)
        buf.putLong(0L) // first_offset = 0 (first moof immediately follows master sidx)
        buf.putShort(0.toShort()) // reserved
        buf.putShort(entries.size.toShort())
        for (e in entries) {
            buf.putInt(e.referencedSize and 0x7FFFFFFF) // reference_type = 0 (media)
            buf.putInt(e.durationTicks)
            buf.putInt(0x80000000.toInt()) // starts_with_SAP = 1, SAP_type = 0
        }
        return buf.array()
    }

    private fun patchMoovMvhdDuration(moovBytes: ByteArray, totalTicks: Long, sidxTimescale: Int) {
        if (totalTicks <= 0L || sidxTimescale <= 0 || moovBytes.size < 40) return
        var pos = 8
        while (pos + 8 <= moovBytes.size) {
            val bb = ByteBuffer.wrap(moovBytes, pos, moovBytes.size - pos).order(ByteOrder.BIG_ENDIAN)
            val sz = bb.int
            val typ = String(moovBytes, pos + 4, 4, Charsets.ISO_8859_1)
            if (sz < 8 || pos + sz > moovBytes.size) break
            if (typ == "mvhd") {
                val ver = moovBytes[pos + 8].toInt() and 0xFF
                if (ver == 0 && sz >= 32) {
                    val mvhdTs = ByteBuffer.wrap(moovBytes, pos + 20, 4).order(ByteOrder.BIG_ENDIAN).int
                    val curDur = ByteBuffer.wrap(moovBytes, pos + 24, 4).order(ByteOrder.BIG_ENDIAN).int
                    if (mvhdTs > 0 && curDur == 0) {
                        val patched = ((totalTicks.toDouble() / sidxTimescale.toDouble()) * mvhdTs.toDouble()).toLong()
                            .coerceIn(1L, 0x7FFFFFFFL).toInt()
                        ByteBuffer.wrap(moovBytes, pos + 24, 4).order(ByteOrder.BIG_ENDIAN).putInt(patched)
                    }
                } else if (ver == 1 && sz >= 44) {
                    val mvhdTs = ByteBuffer.wrap(moovBytes, pos + 28, 4).order(ByteOrder.BIG_ENDIAN).int
                    val curDur = ByteBuffer.wrap(moovBytes, pos + 32, 8).order(ByteOrder.BIG_ENDIAN).long
                    if (mvhdTs > 0 && curDur == 0L) {
                        val patched = ((totalTicks.toDouble() / sidxTimescale.toDouble()) * mvhdTs.toDouble()).toLong()
                            .coerceAtLeast(1L)
                        ByteBuffer.wrap(moovBytes, pos + 32, 8).order(ByteOrder.BIG_ENDIAN).putLong(patched)
                    }
                }
                break
            }
            pos += sz
        }
    }

    private fun copySlice(raf: RandomAccessFile, offset: Long, length: Long, out: BufferedOutputStream) {
        raf.seek(offset)
        val buf = ByteArray(32 * 1024)
        var remaining = length
        while (remaining > 0L) {
            val toRead = minOf(buf.size.toLong(), remaining).toInt()
            val n = raf.read(buf, 0, toRead)
            if (n <= 0) error("Unexpected EOF while copying MP4 slice")
            out.write(buf, 0, n)
            remaining -= n
        }
    }
}
