package com.cucno.feature.nlp

import org.junit.Assert.assertEquals
import org.junit.Test

class AmountsTest {
    private fun read(text: String) = amounts(tokenize(text)).map { it.vnd }

    @Test fun slang() {
        for ((text, value) in mapOf("nửa củ" to 500_000L, "trả nửa triệu nha" to 500_000L, "1 lít" to 100_000L, "2 lít rưỡi tiền giày" to 250_000L,
            "1 lít 2 là tiền xe" to 120_000L, "1 xị rưỡi" to 150_000L, "3 xị" to 300_000L, "triệu tám" to 1_800_000L, "triệu rưỡi" to 1_500_000L, "triệu tư nhé" to 1_400_000L,
            "1 trăm 2" to 120_000L, "1 tram 2" to 120_000L, "1 trăm lẻ 8 ngàn" to 108_000L, "1 trăm 20 ngàn" to 120_000L, "2 trăm 50k" to 250_000L, "chục ngàn tiền đá" to 10_000L,
            "2 trăm" to 200_000L, "trăm rưỡi" to 150_000L, "hai trăm rưỡi" to 250_000L, "1tr2" to 1_200_000L, "1.2M" to 1_200_000L, "mỗi nhà 120.000 tiền quà" to 120_000L, "phòng 2.000.000" to 2_000_000L, "Bà Năm 312.000" to 312_000L,
            "hai trăm mười hai nghìn năm trăm đồng" to 212_500L, "một trăm chín chục bữa hổm" to 190_000L, "1 triệu 2" to 1_200_000L))
            assertEquals(text, listOf(value), read(text))
    }

    @Test fun notMoney() {
        for (text in listOf("đổ 1 lít xăng", "2 lít nước", "mấy triệu", "chục người", "triệu lần", "nửa tiếng", "phòng 302", "nhà 120", "năm 2025")) assertEquals(text, emptyList<Long>(), read(text))
        assertEquals(listOf(100_000L), read("1 trăm 2 ly trà"))
    }
}
