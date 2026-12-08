package com.example.agriculture_management.data.repository

import com.example.agriculture_management.core.PasswordHasher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthAndPasswordUnitTest {

    @Test
    fun passwordHasher_hashesWithRandomSaltAndVerifiesCorrectly() {
        val h1 = PasswordHasher.hash("MatKhau123")
        val h2 = PasswordHasher.hash("MatKhau123")

        assertNotEquals(h1, h2)
        assertTrue(PasswordHasher.verify("MatKhau123", h1))
        assertTrue(PasswordHasher.verify("MatKhau123", h2))
        assertFalse(PasswordHasher.verify("SaiMatKhau", h1))
        assertFalse(PasswordHasher.verify("MatKhau123", ""))
        assertFalse(PasswordHasher.verify("MatKhau123", "malformed-hash"))
    }

    @Test
    fun validateRegistration_checksNameEmailPhoneAndPasswordLength() {
        assertNotNull(AuthRepository.validateRegistration("", "a@b.com", "", "123456"))
        assertNotNull(AuthRepository.validateRegistration("An", "invalid-email", "", "123456"))
        assertNotNull(AuthRepository.validateRegistration("An", "an@farm.vn", "123", "123456"))
        assertNotNull(AuthRepository.validateRegistration("An", "an@farm.vn", "", "12345"))
        assertNull(AuthRepository.validateRegistration("Nguyễn Văn An", "an@farm.vn", "0912345678", "123456"))
        assertNull(AuthRepository.validateRegistration("Nguyễn Văn An", "an@farm.vn", "", "123456"))
    }
}
