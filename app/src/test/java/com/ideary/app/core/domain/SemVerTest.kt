package com.ideary.app.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SemVerTest {

    @Test
    fun parse_handlesStandardPrefixesShortFormsAndMetadata() {
        assertEquals(SemVer(1, 0, 0), SemVer.parse("v1.0.0"))
        assertEquals(SemVer(2, 3, 0), SemVer.parse("2.3"))
        assertEquals(SemVer(1, 2, 3, listOf("beta", "1")), SemVer.parse("V1.2.3-beta.1+build.99"))
        assertNull(SemVer.parse("release-candidate"))
        assertNull(SemVer.parse("v1.2.3-"))
    }

    @Test
    fun compareTo_followsSemVerPrecedence() {
        val v100Alpha = SemVer.parse("v1.0.0-alpha")!!
        val v100Alpha1 = SemVer.parse("v1.0.0-alpha.1")!!
        val v100Beta = SemVer.parse("v1.0.0-beta")!!
        val v100 = SemVer.parse("v1.0.0")!!
        val v120 = SemVer.parse("v1.2.0")!!
        val v1100 = SemVer.parse("v1.10.0")!!

        assertTrue(v100Alpha < v100Alpha1)
        assertTrue(v100Alpha1 < v100Beta)
        assertTrue(v100Beta < v100)
        assertTrue(v100 < v120)
        assertTrue(v120 < v1100)
    }
}
