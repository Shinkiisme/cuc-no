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
}
