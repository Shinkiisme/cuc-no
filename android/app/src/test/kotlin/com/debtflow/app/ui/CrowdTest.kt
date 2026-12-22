package com.debtflow.app.ui

import com.debtflow.app.ui.components.Crowd
import com.debtflow.app.ui.components.Forms
import com.debtflow.app.ui.components.LooseMoney
import com.debtflow.app.ui.components.MaxOnStage
import com.debtflow.app.ui.components.Seat
import com.debtflow.app.ui.components.anotherLook
import com.debtflow.app.ui.components.dress
import com.debtflow.app.ui.components.rowsFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class CrowdTest {
    private fun seats(vararg owes: Long) = owes.mapIndexed { i, vnd -> Seat("p$i", "Bạn $i", i % Forms.size, vnd, "") }
    private fun crowd(seats: List<Seat>, money: LooseMoney? = null, w: Float = 360f, h: Float = 400f) = Crowd(dice = Random(7)).apply { show(seats, money); resize(w, h, 28f) }
    private fun Crowd.run(seconds: Float) = repeat((seconds * 60).toInt()) { tick(1 / 60f) }
    private fun Crowd.mate(i: Int) = mates.first { it.seat.id == "p$i" }

    @Test fun everybodyKeepsOneLookAndNobodySharesItWhileThereAreEnough() {
        val first = dress(listOf("a", "b", "c"), emptyMap())
        val later = dress(listOf("a", "c") + (1..20).map { "n$it" }, first)
        assertEquals(first["a"], later["a"]); assertEquals(first["c"], later["c"])
        assertEquals("a colour is never repeated with the same form", later.size, later.values.toSet().size)
        assertEquals(Forms.size, dress((1..Forms.size).map { "x$it" }, emptyMap()).values.map { it % Forms.size }.toSet().size)
        repeat(50) { assertFalse(anotherLook(3, listOf(3, 5, 7)) in listOf(3, 5, 7)) }
        assertTrue(anotherLook(3, Forms.indices.toList()) != 3)
    }

    @Test fun everyoneFitsAndWhoOwesMostStandsInFront() {
        for (n in 1..MaxOnStage) for ((w, h) in listOf(320f to 270f, 360f to 400f, 412f to 480f)) {
            val c = crowd(seats(*LongArray(n) { (it + 1) * 40_000L }), w = w, h = h)
            assertEquals(n, rowsFor(n).sum())
            assertEquals(0, c.mates.maxByOrNull { it.seat.owesVnd }!!.row)
            for (m in c.mates) {
                assertTrue("$n people on $w x $h: ${m.name} at ${m.homeX}", m.homeX - m.homeW / 2 >= -1 && m.homeX + m.homeW / 2 <= w + 1)
                assertTrue("$n people on $w x $h: ${m.name} is ${m.homeH} tall at ${m.homeY}", m.homeH > 10 && m.homeY - m.homeH >= 0 && m.homeY <= h - 28)
            }
            // Heads never reach the names of the row behind.
            for (a in c.mates) for (b in c.mates) if (a.row == b.row + 1) assertTrue(b.homeY - b.homeH >= a.homeY + 28)
        }
    }

    @Test fun playNeverChangesDebtsAndEverybodyGoesHome() {
        val before = seats(620_000, 320_000, 280_000, 90_000, 0)
        val c = crowd(before)
        c.shake(); c.run(0.5f)
        assertTrue(c.mates.any { abs(it.y - it.homeY) > 20 })
        c.run(8f)
        for (m in c.mates) { assertEquals(m.homeY, m.y, 1f); assertTrue("${m.name} is ${m.x - m.homeX} from home", abs(m.x - m.homeX) < 140) }
        c.tiltTo = 20f; c.run(2f)
        assertTrue(c.mates.count { it.x > it.homeX + 5 } >= 2)
        c.tiltTo = 0f; c.run(6f)
        assertEquals(before.map { it.owesVnd }, c.mates.map { it.seat.owesVnd })
    }

    @Test fun aTapOpensAPullStretchesAndADropStacks() {
        val c = crowd(seats(620_000, 320_000, 280_000, 90_000))
        val front = c.mate(0); val back = c.mate(3)
        assertTrue(c.press(front.x, front.y - 20)); assertEquals("p0", (c.release() as Seat).id)
        assertFalse("nobody up there", c.press(2f, 2f))

        assertTrue(c.press(back.x, back.y - 10)); c.run(0.05f)
        for (i in 1..30) { c.move(back.x, back.y - 10 - i * back.h * 0.15f); c.tick(1 / 60f) }
        c.move(front.x, front.y - front.h * 1.6f); c.run(0.3f)
        assertNull("a throw opens nothing", c.release())
        c.run(1.2f)
        assertEquals(front, back.on)
        assertTrue(back.y < front.y - front.h * 0.6f)
    }

    @Test fun aSwipeKnocksOverAndTheyGetUp() {
        val c = crowd(seats(300_000, 300_000)); val y = c.mate(0).y - 20
        c.sweep(0f, 180f, y); c.sweep(180f, 360f, y)
        assertEquals(2, c.mates.count { it.fallTo != 0 })
        c.run(6f)
        assertTrue(c.mates.count { it.fallTo != 0 } < 2)
    }

    @Test fun theCoinWaitsAndOnlyOpensWhenTappedOrDroppedOnSomebody() {
        val money = LooseMoney("t3", "50k")
        val c = crowd(seats(300_000, 200_000), money); c.run(6f)
        val coin = c.coin!!
        assertTrue(coin.x > 320 && coin.y > 340)
        assertTrue(c.press(coin.x, coin.y)); assertEquals(money, c.release())
        assertTrue(c.press(coin.x, coin.y)); c.move(200f, 380f); c.run(0.5f); c.move(c.mate(0).x, c.mate(0).y - 20); c.run(0.5f)
        assertEquals(money, c.release())
        c.show(seats(300_000, 200_000), null); assertNull(c.coin)
    }

    @Test fun whenAllHavePaidTheyLieDownAndGetUpAgainWhenSomeoneOwes() {
        val c = crowd(seats(0, 0, 0)); c.run(6f)
        assertEquals(3, c.mates.count { it.staysDown })
        assertTrue("a finished order does not keep the phone busy", c.still)
        c.show(seats(50_000, 0, 0), null); c.run(3f)
        assertEquals(0, c.mates.count { it.staysDown })
    }

    @Test fun calmPeopleOnlyOpen() {
        val c = crowd(seats(300_000, 200_000)); c.calm = true
        c.shake(); c.sweep(0f, 360f, c.mate(0).y - 20); c.tiltTo = 30f; c.run(12f)
        for (m in c.mates) { assertEquals(m.homeX, m.x, 1f); assertEquals(0, m.fallTo) }
        assertTrue(c.still)
        c.press(c.mate(1).x, c.mate(1).y - 10); assertNotNull(c.release())
    }

    @Test fun shortAmountsAreNeverRounded() = assertEquals(
        listOf("45k", "999k", "1tr", "1tr840", "2tr005", "45.500đ", "500đ", "0đ"),
        listOf(45_000L, 999_000, 1_000_000, 1_840_000, 2_005_000, 45_500, 500, 0).map(MainUiFormatting::shortVnd))
}
