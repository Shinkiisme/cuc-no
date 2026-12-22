package com.debtflow.core.domain.model

import org.junit.Assert.*
import org.junit.Test

class PayToTest {
    private val to = PayTo(Banks.first { it.name == "ACB" }, "0123456789", "NGUYEN VAN PHUC")

    @Test fun checksumOfPublishedCodes() {
        // The two sample codes in the VietQR documentation.
        assertEquals("9E6F", checksum("00020101021138570010A00000072701270006970403011300110123456780208QRIBFTTA53037045802VN6304"))
        assertEquals("2E2E", checksum("00020101021238570010A00000072701270006970403011300110123456780208QRIBFTTA530370454061800005802VN62340107NPS68690819thanh toan don hang6304"))
    }

    @Test fun codeCarriesAccountAmountAndNote() {
        val text = to.vietQr(45000, "CN7K2PX MINH")
        assertTrue(text, text.startsWith("00020101021238540010A00000072701240006970416" + "0110" + "0123456789" + "0208QRIBFTTA5303704540545000" + "5802VN" + "6216" + "0812CN7K2PX MINH" + "6304"))
        assertEquals(checksum(text.dropLast(4)), text.takeLast(4))
    }

    @Test fun payCodesAreStableAndDiffer() {
        assertEquals(payCode("s", "p"), payCode("s", "p"))
        val codes = (1..60).flatMap { s -> (1..10).map { payCode("session-$s", "person-$it") } }
        assertEquals(codes.size, codes.toSet().size)
        assertTrue(codes.all { Regex("CN[2-9A-HJ-NP-Z]{5}").matches(it) })
    }

    @Test fun noteFitsTheBank() {
        assertEquals("CN7K2PX BAO CHAU", payNote("CN7K2PX", "Bảo Châu"))
        assertTrue(payNote("CN7K2PX", "Nguyễn Hoàng Bảo Châu Anh Thư").length <= 25)
        assertEquals("CN7K2PX", payNote("CN7K2PX", "🍜"))
    }

    @Test fun accountNumbers() {
        assertEquals("0123456789", accountNumber(" 0123 456-789"))
        assertEquals("PHUC123", accountNumber("phuc123"))
        assertNull(accountNumber("12"))
        assertNull(accountNumber("số 1234567"))
        assertFalse(to.toString().contains("0123"))
    }

    @Test fun shortAndBankNames() {
        assertTrue(maybeSameName("Huy", "NGUYEN VAN HUY"))
        assertTrue(maybeSameName(null, "NGUYEN VAN HUY"))
        assertFalse(maybeSameName("Huy", "NGUYEN VAN THUY"))
        assertFalse(maybeSameName("Huy", "LE LAN"))
    }
}
