package com.cucno.feature.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HeardDishesTest {
    private val bill = listOf("Bún bò Huế đặc biệt", "Phở chín nạm", "Nước ép cam", "Chả giò (5 cuốn)", "Bia Tiger", "Trà đá", "Cơm bò lúc lắc", "Lẩu thái hải sản")

    private fun heard(text: String, vararg otherwise: String, dishes: List<String> = bill) = dishesIn(Speech(text, otherwise.toList()), dishes)

    @Test fun shortFormsNameTheirDish() {
        assertEquals(mapOf(0 to 1, 5 to 1), heard("bún bò trà đá").sure)
        assertEquals(mapOf(1 to 1, 2 to 1), heard("cho phở nạm với một ly nước cam nha").sure)
        assertEquals(mapOf(6 to 1), heard("bò lúc lắc").sure)
        assertEquals(mapOf(4 to 1), heard("bia").sure)
    }

    @Test fun aNumberBeforeADishIsPortions() {
        assertEquals(mapOf(4 to 2), heard("hai bia").sure)
        assertEquals(mapOf(5 to 2), heard("2 ly trà đá").sure)
        assertEquals(mapOf(0 to 3), heard("ba tô bún bò").sure)
        assertEquals(emptyMap<Int, Int>(), heard("bà tô bún bò").sure)
        assertEquals(mapOf(0 to 2), heard("hai chè ba màu", dishes = listOf("Chè ba màu")).sure)
    }

    @Test fun whatFitsSeveralDishesIsAskedAbout() {
        val two = listOf("Bún bò Huế", "Bún bò đặc biệt", "Bún riêu")
        assertEquals(HeardDishes(emptyMap(), listOf(0, 1), false), heard("bún bò", dishes = two))
        assertEquals(listOf(0, 1, 2), heard("bún", dishes = two).maybe.sorted())
        assertEquals(mapOf(0 to 1), heard("trà đá", dishes = listOf("Trà đá", "Trà sữa đá")).sure)
    }

    @Test fun aLoneWordFromInsideANameIsOnlyAGuess() {
        assertEquals(HeardDishes(emptyMap(), listOf(5), false), heard("đá"))
        assertEquals(HeardDishes(emptyMap(), listOf(4), false), heard("tiger"))
    }

    @Test fun billsWithoutAccentsOrMisreadStillMatch() {
        val printed = listOf("BUN BO HUE DB", "TRA DA", "PHO CHIN NAM")
        assertEquals(mapOf(0 to 1, 1 to 1), heard("bún bò trà đá", dishes = printed).sure)
        assertEquals(mapOf(0 to 1), heard("bún bò đặc biệt", dishes = printed).sure)
        assertEquals(listOf(0), heard("bánh cuốn", dishes = listOf("Bánh cuôm")).maybe)
    }

    @Test fun everybody() {
        assertEquals(HeardDishes(mapOf(7 to 1), emptyList(), true), heard("lẩu cả bàn"))
        assertTrue(heard("lẩu thái ăn chung").everybody)
        assertTrue(!heard("cả bàn").everybody)
    }

    @Test fun aNoMakesNothingSure() =
        assertEquals(HeardDishes(emptyMap(), listOf(0, 5), false), heard("bún bò không trà đá"))

    @Test fun wordsNobodyCanPlaceAreADoubtButNamesAreNot() {
        assertEquals(emptyMap<Int, Int>(), heard("bún bò xe máy").sure)
        assertEquals(mapOf(0 to 1), heard("Lan ăn bún bò").sure)
        assertEquals(HeardDishes(emptyMap(), emptyList(), false), heard("hôm qua đi ngủ trễ ghê"))
    }

    @Test fun theSecondModelHasToAgree() {
        assertEquals(emptyMap<Int, Int>(), heard("trà đá", "trà đào", dishes = listOf("Trà đá", "Trà đào")).sure)
        assertEquals(emptyMap<Int, Int>(), heard("trà đào").sure)
        assertEquals(emptyMap<Int, Int>(), heard("hai bia", "ba bia").sure)
        assertEquals(mapOf(5 to 1), heard("trà đá", "trà đào", "trà đá").sure)
        assertEquals(mapOf(5 to 1), heard("trà đá", "chờ đã").sure)
        assertEquals(emptyMap<Int, Int>(), heard("bia", "gì").sure)
    }

    @Test fun formsToListenFor() {
        assertEquals(listOf("cơm bò lúc lắc", "cơm bò", "cơm bò lúc", "bò lúc lắc"), dishForms(listOf("Cơm bò lúc lắc")))
        assertEquals(listOf("trà đá", "đá"), dishForms(listOf("TRA DA", "XYZ QWE")))
    }

    @Test fun whatTheBillReaderSlipsOnDoesNotMatter() {
        val printed = listOf("Lâủ thái hải sản", "Bún bò Huê")
        assertEquals(mapOf(0 to 1, 1 to 1), heard("lẩu thái bún bò huế", dishes = printed).sure)
        assertEquals(listOf("lẩu thái hải sản", "lẩu thái", "lẩu thái hải", "thái hải sản", "bún bò huế", "bún bò", "bò huế"), dishForms(printed))
        assertEquals(listOf("sâủ"), listOf("sâủ").filter { dishForms(listOf(it)).isEmpty() })
    }

    @Test fun aStrayWordThatIsAlsoADishWordSpoilsTheCertainty() {
        val two = listOf("Bún riêu cua", "Bún chả", "Chả giò", "Trà đá")
        assertEquals(emptyMap<Int, Int>(), heard("đã bún riêu", dishes = two).sure)
        assertEquals(emptyMap<Int, Int>(), heard("bún chả giò", dishes = listOf("Bún riêu", "Bún mọc", "Chả giò")).sure)
    }
}
