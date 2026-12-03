package com.ideary.app.presentation.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.ZoneId

class DateTimeFormatterUtilTest {

    @Test
    fun formatFullTimestamp_respectsPassedZoneIdDynamically() {
        val instantMillis = 1_700_000_000_000L // 2023-11-14T22:13:20Z
        val utc = DateTimeFormatterUtil.formatFullTimestamp(instantMillis, ZoneId.of("UTC"))
        val tokyo = DateTimeFormatterUtil.formatFullTimestamp(instantMillis, ZoneId.of("Asia/Tokyo"))

        assertNotEquals(utc, tokyo)
        assertEquals("Nov 14, 2023 22:13", utc)
        assertEquals("Nov 15, 2023 07:13", tokyo)
    }
}
