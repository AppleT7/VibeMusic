package com.vibemusic.app.data.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmailDomainValidatorTest {

    @Test
    fun allowsLegitimateMailComAndGmailCom() {
        assertNull(EmailDomainValidator.validateSyntaxAndPolicy("user@mail.com"))
        assertNull(EmailDomainValidator.validateSyntaxAndPolicy("user@mail.ru"))
        assertNull(EmailDomainValidator.validateSyntaxAndPolicy("user@gmail.com"))
    }

    @Test
    fun rejectsTyposAndDisposableDomains() {
        val typo1 = EmailDomainValidator.validateSyntaxAndPolicy("user@maill.ru")
        assertNotNull(typo1)
        assertFalse(typo1!!.isValid)

        val typo2 = EmailDomainValidator.validateSyntaxAndPolicy("user@gmail.ru")
        assertNotNull(typo2)
        assertFalse(typo2!!.isValid)

        val disposable = EmailDomainValidator.validateSyntaxAndPolicy("user@mailinator.com")
        assertNotNull(disposable)
        assertFalse(disposable!!.isValid)
        assertTrue(disposable.errorMessage.contains("Временные"))
    }
}
