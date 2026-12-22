package com.debtflow.app.ui

import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.PathParser
import com.debtflow.app.ui.components.Crawl
import com.debtflow.app.ui.components.Duck
import com.debtflow.app.ui.components.Forms
import com.debtflow.app.ui.components.Symbol
import com.debtflow.app.ui.components.Symbols
import com.debtflow.app.ui.components.crawl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SymbolsTest {
    @Test fun everySymbolIsDrawnFromPathsThatParse() {
        val all = Symbols::class.java.declaredMethods.filter { it.returnType == Symbol::class.java }.map { it.invoke(Symbols) as Symbol }
        assertTrue("found ${all.size}", all.size >= 16)
        all.flatMap { s -> listOf(s.body) + (s.behind + s.front).map { it.path } }.forEach { path ->
            val nodes = PathParser().parsePathString(path).toNodes()
            assertTrue(path, nodes.size > 1 && nodes.first() is PathNode.MoveTo)
        }
    }

    @Test fun theLoaderIsTheDuck() = assertEquals("con vịt", Forms[Duck].name)

    @Test fun theWormArrivesAndIsNeverInsideOut() {
        val near = Crawl(0f, 90f, 0f); val far = Crawl(260f, 330f, 0f)
        for ((from, to) in listOf(near to far, far to near)) {
            for (i in 0..100) crawl(from, to, i / 100f).let {
                assertTrue("$i", it.left <= it.right); assertTrue("$i", it.left >= -0.01f && it.right <= 330.01f); assertTrue("$i", it.hunch in 0f..1f)
            }
            crawl(from, to, 0f).let { assertEquals(from.left, it.left, 0.01f); assertEquals(from.right, it.right, 0.01f) }
            crawl(from, to, 1f).let { assertEquals(to.left, it.left, 0.01f); assertEquals(to.right, it.right, 0.01f); assertEquals(0f, it.hunch, 0f) }
        }
    }
}
