package com.cucno.feature.scan

import com.cucno.core.domain.model.BillDraft
import com.cucno.core.domain.model.OcrLine
import com.cucno.core.domain.model.Person
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class BillParserTest {
    /** One string per row, cells separated by "|" and placed in fixed columns. */
    private fun bill(vararg rows: String) = rows.flatMapIndexed { r, row ->
        row.split("|").mapIndexedNotNull { c, text ->
            text.trim().takeIf { it.isNotEmpty() }
                ?.let { OcrLine(it, c * 300, r * 50, c * 300 + minOf(280, it.length * 14), r * 50 + 30) }
        }
    }

    private fun BillDraft.short() = items.map { Triple(it.name, it.quantity, it.amountVnd) }

    @Test fun columnsSlipsAndTotals() {
        val draft = BillParser.parse(bill(
            "QUÁN CÔ BA",
            "Tên món|SL|Đơn giá|Thành tiền",
            "Phở bò|2|45.OOO|9O.000",
            "Trà đá|l|5 000|5.000đ",
            "Cơm tấm sườn",
            "|2 x 45k|90.000",
            "Tạm tính|||185.000",
            "Giảm giá|||10.000",
            "Phí dịch vụ|||5,000",
            "Tổng cộng|||180.000",
            "Tiền mặt|||200.000",
            "Tiền thừa|||20.000"
        ))
        assertEquals(listOf(Triple("Phở bò", 2, 90000L), Triple("Trà đá", 1, 5000L), Triple("Cơm tấm sườn", 2, 90000L)), draft.short())
        assertEquals(listOf(-10000L, 5000L), draft.charges.map { it.amountVnd })
        assertEquals(180000L, draft.statedTotalVnd)
        assertEquals("Quán Cô Ba", draft.title)
    }

    @Test fun includedVatIsDroppedAndMismatchFlagged() {
        val draft = BillParser.parse(bill("Lẩu|2|100.000|250.000", "VAT 8%|||18.519", "Tổng cộng|||250.000"))
        assertEquals(250000L, draft.items.single().amountVnd)
        assertNotNull(draft.items.single().reviewReason)
        assertEquals(emptyList<Long>(), draft.charges.map { it.amountVnd })
    }

    @Test fun groupOrderMatchesSavedPeople() {
        val draft = BillParser.parse(bill(
            "Đơn nhóm", "Minh Anh (2 món)", "1x Trà sữa|45.000", "đường đen", "2x Bánh flan|30.000",
            "tuan|1 món", "1x Cà phê|29.000", "Tổng cộng (3 món)|104.000"
        ), listOf(Person("t", "Tuấn", createdAtMillis = 0)))
        assertEquals(listOf("Minh Anh", "Minh Anh", "Tuấn"), draft.items.map { it.personName })
        assertEquals("Trà sữa đường đen", draft.items.first().name)
        assertEquals(104000L, draft.statedTotalVnd)
    }

    @Test fun aDoubledCurrencyMarkKeepsTheDish() {
        val draft = BillParser.parse(bill("1x Trà sữa|45.000đ", "1x Bánh tráng trộn|25.000dđ", "Tổng cộng|70.000đ"))
        assertEquals(listOf(Triple("Trà sữa", 1, 45000L), Triple("Bánh tráng trộn", 1, 25000L)), draft.short())
    }

    @Test fun headingsAndAccentsDoNotEndTheList() {
        val draft = BillParser.parse(bill(
            "Phiếu thanh toán", "Nấm tổng hợp", "2,00 x 45,000.00|90,000.00", "Bò nhúng giấm|1|195.000|195.000",
            "Cam vắt|2 @ 20,000|40,000 VND", "Tổng cộng|||325.000"
        ))
        assertEquals(listOf(Triple("Nấm tổng hợp", 2, 90000L), Triple("Bò nhúng giấm", 1, 195000L), Triple("Cam vắt", 2, 40000L)), draft.short())
        assertEquals(emptyList<Long>(), draft.charges.map { it.amountVnd })
    }

    @Test fun pricesInThousands() {
        val draft = BillParser.parse(bill("Bún đậu|3|55|165", "Nước mơ|1|15|15", "Tổng cộng|||180"))
        assertEquals(listOf(Triple("Bún đậu", 3, 165000L), Triple("Nước mơ", 1, 15000L)), draft.short())
        assertEquals(180000L, draft.statedTotalVnd)
    }

    @Test fun aLonePriceIsEachOnlyWhenThatAddsUp() {
        val rows = arrayOf("Trà vải x2", "Size L", "|30.000đ", "Bánh flan x3", "|15.000đ")
        assertEquals(listOf(60000L, 45000L), BillParser.parse(bill(*rows, "Tổng cộng|105.000đ")).items.map { it.amountVnd })
        assertEquals(listOf(30000L, 15000L), BillParser.parse(bill(*rows, "Tổng cộng|45.000đ")).items.map { it.amountVnd })
    }

    @Test fun negativeShippingAndFreeshipAreDiscounts() {
        val draft = BillParser.parse(bill("Cơm gà|50.000đ", "Miễn phí vận chuyển|-15.000đ", "Freeship|-5.000đ", "Tổng cộng|30.000đ"))
        assertEquals(listOf(Triple("Cơm gà", 1, 50_000L)), draft.short())
        assertEquals(listOf(-15_000L, -5_000L), draft.charges.map { it.amountVnd })
        assertEquals(30_000L, draft.statedTotalVnd)
    }

    @Test fun nothingReadable() {
        assertEquals(BillDraft(emptyList(), emptyList()), BillParser.parse(emptyList()))
        assertEquals(emptyList<Any>(), BillParser.parse(bill("@@@", "0901 234 567", "99999999999999999999")).items)
    }
}
