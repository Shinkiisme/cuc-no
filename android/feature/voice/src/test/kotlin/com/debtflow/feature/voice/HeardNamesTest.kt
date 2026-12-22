package com.debtflow.feature.voice

import org.junit.Assert.assertEquals
import org.junit.Test

class HeardNamesTest {
    private val names = listOf("Minh", "Vy", "Nam", "Dũng", "Minh Anh")

    @Test fun savedNamesGetTheirSpellingBack() =
        assertEquals("Minh Anh năm chục Dũng chín mươi nghìn", putNamesBack("MINH ANH NĂM CHỤC DŨNG CHÍN MƯƠI NGHÌN", names))

    @Test fun aWordThatSoundsLikeANameCountsOnlyWhereAPersonIsExpected() {
        assertEquals("Vy trà sữa ba mươi nghìn Dũng chín mươi nghìn", putNamesBack("VÌ TRÀ SỮA BA MƯƠI NGHÌN DÙNG CHÍN MƯƠI NGHÌN", names))
        assertEquals("Minh mua vì thích năm chục", putNamesBack("MINH MUA VÌ THÍCH NĂM CHỤC", names))
    }

    @Test fun numbersAreNeverTakenForNames() =
        assertEquals("Vy hai mươi năm nghìn", putNamesBack("VY HAI MƯƠI NĂM NGHÌN", names))

    @Test fun aWordAloneBetweenTwoAmountsIsSomebody() {
        assertEquals("Bình bảy chục Hàng tám lăm nghìn", putNamesBack("BÌNH BẢY CHỤC HÀNG TÁM LĂM NGHÌN", emptyList()))
        assertEquals("Bình bảy chục ship tám nghìn", putNamesBack("BÌNH BẢY CHỤC SHIP TÁM NGHÌN", emptyList()))
    }

    @Test fun commonNamesAreCapitalisedBeforeAnybodyIsSaved() {
        assertEquals("Trang cơm bốn mươi nghìn Minh Anh năm chục Huy và Lan mỗi người ba chục", putNamesBack("TRANG CƠM BỐN MƯƠI NGHÌN MINH ANH NĂM CHỤC HUY VÀ LAN MỖI NGƯỜI BA CHỤC", emptyList()))
        assertEquals("bún hương vị cũ năm chục", putNamesBack("BÚN HƯƠNG VỊ CŨ NĂM CHỤC", emptyList()))
    }
}
