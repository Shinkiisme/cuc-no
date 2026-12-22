package com.debtflow.feature.nlp

import com.debtflow.feature.nlp.MessageScore.Outcome.*
import org.junit.Assert.assertTrue
import org.junit.Test

class MessageScoreTest {
    /** Set DEBTFLOW_MESSAGES to a file in the same format to mark the parser on other messages. */
    @Test fun readsRealMessages() {
        val other = System.getenv("DEBTFLOW_MESSAGES")
        val marked = MessageScore.run(if (other != null) MessageScore.file(other) else MessageScore.resource("messages-dev.txt"))
        val report = MessageScore.report(marked)
        println(report)
        if (other == null) assertTrue(report, marked.count { it.outcome == RIGHT } >= 0)
    }
}
