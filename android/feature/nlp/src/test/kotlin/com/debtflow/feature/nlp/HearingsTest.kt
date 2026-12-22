package com.debtflow.feature.nlp

import com.debtflow.core.domain.model.Person
import org.junit.Assert.assertEquals
import org.junit.Test

class HearingsTest {
    private val parser = VietnameseTextParser()
    private val people = listOf("Khoa", "Linh").mapIndexed { i, n -> Person("p$i", n, createdAtMillis = 0) }
    private fun asks(heard: String, vararg otherwise: String) =
        parser.parse(heard, people).checkedBy(otherwise.map { parser.parse(it, people) }).lines.map { it.personName to it.needsReview }

    @Test fun onlyWhatWasHeardDifferentlyIsAsked() {
        assertEquals(listOf("Khoa" to false, "Linh" to false), asks("Khoa ba mươi nghìn Linh bốn mươi nghìn", "Khoa ba mươi nghìn thì Linh bốn mươi nghìn"))
        assertEquals(listOf("Khoa" to false, "Linh" to true), asks("Khoa ba mươi nghìn Linh bốn mươi nghìn", "Khoa ba mươi nghìn Linh năm mươi nghìn"))
    }

    @Test fun somebodyWhoMayBeMissingIsAskedAbout() {
        assertEquals(listOf("Khoa" to true), asks("Khoa ba mươi nghìn", "Khoa ba mươi nghìn Linh bốn mươi nghìn"))
        assertEquals(listOf("Khoa" to true), asks("hoa", "Khoa ba mươi nghìn"))
    }
}
