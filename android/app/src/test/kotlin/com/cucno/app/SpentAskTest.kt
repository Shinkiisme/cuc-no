package com.cucno.app

import com.cucno.core.domain.model.Banks
import com.cucno.core.domain.model.PayTo
import com.cucno.core.domain.model.vietQr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpentAskTest {
    @Test fun wording() {
        assertEquals("Vừa trả 600.000đ. Ai ăn cùng?", spentTitle(600_000))
        assertEquals("Mỗi người 150.000đ", eachShare(listOf(150_000, 150_000)))
        assertEquals("Mỗi người khoảng 33.333đ", eachShare(listOf(33_334, 33_333, 33_333)))
    }

    @Test fun crowdIsShortenedWhenLong() {
        assertNull(crowdLabel(emptyList()))
        assertEquals("Huy, Lan, Vy", crowdLabel(listOf("Huy", "Lan", "Vy")))
        assertEquals("Huy, Lan +2", crowdLabel(listOf("Huy", "Lan", "Vy", "Nam")))
        assertEquals("Phương, Quỳnh +1", crowdLabel(listOf("Phương", "Quỳnh", "Vy")))
    }

    @Test fun codeForUnequalSharesCarriesNoAmount() {
        val code = PayTo(Banks[0], "0123456789", "LE B").vietQr(null, "DON 2312")
        assertTrue(code, code.startsWith("000201010211") && code.contains("53037045802VN"))
    }
}
