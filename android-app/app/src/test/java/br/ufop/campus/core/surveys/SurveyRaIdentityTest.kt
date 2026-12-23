package br.ufop.campus.core.surveys

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SurveyRaIdentityTest {

    @Test
    fun normalizeRa_acceptsValidUfopMatriculasAndRejectsInvalidInputs() {
        assertEquals("26.1.4018", SurveyRaIdentity.normalizeRa("26.1.4018"))
        assertEquals("25.2.0001", SurveyRaIdentity.normalizeRa("  25.2.0001  "))
        assertTrue(SurveyRaIdentity.isValidRa("24.1.9999"))

        assertNull(SurveyRaIdentity.normalizeRa(""))
        assertNull(SurveyRaIdentity.normalizeRa("   "))
        assertNull(SurveyRaIdentity.normalizeRa("26.3.4018"))
        assertNull(SurveyRaIdentity.normalizeRa("2614018"))
        assertNull(SurveyRaIdentity.normalizeRa("2026.1.4018"))
        assertNull(SurveyRaIdentity.normalizeRa("26.1.401"))
        assertFalse(SurveyRaIdentity.isValidRa("aluno@ufop.edu.br"))
    }

    @Test
    fun computeClientRaHash_matchesCrossPlatformVectorAndNeverLeaksRawRa() {
        val hash = SurveyRaIdentity.computeClientRaHash(" 26.1.4018 ")
        // Shared canonical SHA-256 vector ("vida-academica:ra:v1:26.1.4018") verified against Worker & iOS
        assertEquals(
            "d65f907b7160f52261c681add74c0457bd3bffae96fc5c7bfe42027105d0e396",
            hash
        )
        assertEquals(64, hash!!.length)
        assertFalse(hash.contains("26.1.4018"))
        assertFalse(hash.contains("4018"))

        val otherHash = SurveyRaIdentity.computeClientRaHash("25.2.1099")
        assertNotEquals(hash, otherHash)
        assertNull(SurveyRaIdentity.computeClientRaHash("invalido"))
    }
}
