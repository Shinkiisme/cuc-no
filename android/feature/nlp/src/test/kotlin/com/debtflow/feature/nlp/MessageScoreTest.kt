package com.debtflow.feature.nlp

import com.debtflow.feature.nlp.MessageScore.Outcome.*
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageScoreTest {
    // The ones left over ask, but still show amounts where the answer key has none.
    private val rightNeeded = 223

    /** Set DEBTFLOW_MESSAGES to a file in the same format to mark the parser on other messages. */
    @Test fun readsRealMessages() {
        val other = System.getenv("DEBTFLOW_MESSAGES")
        val marked = MessageScore.run(if (other != null) MessageScore.file(other) else MessageScore.resource("messages-dev.txt"))
        val report = MessageScore.report(marked)
        println(report)
        if (other == null) assertTrue(report, marked.none { it.outcome == SILENTLY_WRONG } && marked.count { it.outcome == RIGHT } >= rightNeeded)
    }
}
