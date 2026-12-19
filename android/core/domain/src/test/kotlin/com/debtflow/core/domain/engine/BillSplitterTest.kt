package com.debtflow.core.domain.engine

import com.debtflow.core.domain.model.*
import com.debtflow.core.domain.model.SplitComputationResult.*
import org.junit.Assert.*
import org.junit.Test

class BillSplitterTest {
    private val splitter = BillSplitter()
    private val people = listOf(SplitParticipant("p", "Phúc", true), SplitParticipant("m", "Minh"), SplitParticipant("v", "Vy"))
    private val items = food.map { SplitItemInput(it.id, it.personId, it.personId, it.description, it.amountVnd) }

    @Test fun displayOrder() {
        val result = splitter.splitEqual(100000, people) as Valid
        assertEquals(listOf(33334L, 33333L, 33333L), result.lines.map { it.amountVnd })
        assertEquals(66666L, result.collectibleTotalVnd)
        assertEquals(result.lines.drop(1), result.collectibleLines)
    }

    @Test fun invalidInput() {
        for (bad in listOf(emptyList(), people.drop(1), people + people.first().copy(personId = "b")))
            assertTrue(splitter.splitEqual(1, bad) is ValidationError)
        assertTrue(splitter.splitEqual(0, people) is ValidationError)
        assertTrue(splitter.splitCustom(items + items.first().copy(amountVnd = 0), 215000) is ValidationError)
    }

    @Test fun customBothScopes() {
        val friends = splitter.splitCustom(items, 215000, "p") as Valid
        assertEquals(215000L, friends.collectibleTotalVnd)
        assertEquals(2, friends.lines.count { it.personId == "Minh" })
        val all = splitter.splitCustom(items + SplitItemInput("6","p","Phúc","Cơm",50000),
            payerPersonId = "p", expectedGrandTotalVnd = 265000) as Valid
        assertEquals(friends.collectibleLines, all.collectibleLines)
    }

    @Test fun missingTea() {
        assertEquals(-30000L, (splitter.splitCustom(items.filter { it.id != "2" }, 215000) as ValidationError).diffVnd)
    }

    @Test fun overflow() {
        assertTrue(splitter.splitCustom(items + items.first().copy(amountVnd = Long.MAX_VALUE), 1) is ValidationError)
    }
}
