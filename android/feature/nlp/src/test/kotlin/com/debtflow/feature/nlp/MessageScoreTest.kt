package com.debtflow.feature.nlp

import com.debtflow.feature.nlp.MessageScore.Outcome.*
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageScoreTest {
    // The ones left over ask, but still show amounts where the answer key has none.
    private val rightNeeded = 427

    /** Set DEBTFLOW_MESSAGES to a file in the same format to mark the parser on other messages. */
    @Test fun readsRealMessages() {
        val other = System.getenv("DEBTFLOW_MESSAGES")
        val marked = MessageScore.run(if (other != null) MessageScore.file(other) else MessageScore.resource("messages-dev.txt"))
        val report = MessageScore.report(marked)
        println(report)
        if (other == null) assertTrue(report, marked.none { it.outcome == SILENTLY_WRONG } && marked.count { it.outcome == RIGHT } >= rightNeeded)
    }

    /** Written by somebody who had not seen the parser, and only marked after each round of work on it: 62 of the first 70 and 38 of the last 48 were right the first time. */
    @Test fun readsMessagesItWasNotBuiltOn() {
        val marked = MessageScore.run(MessageScore.resource("messages-unseen.txt"))
        val report = MessageScore.report(marked)
        println(report)
        assertTrue(report, marked.count { it.outcome == SILENTLY_WRONG } <= 1 && marked.count { it.outcome == RIGHT } >= 116)
    }
}
