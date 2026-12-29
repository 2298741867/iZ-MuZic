// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 iZzuddin Slaton with Gemini, Muse, Cloudflare, Firebase, and AI Studio
package com.synchrostream.app

import com.synchrostream.app.ai.validChatHistory
import org.junit.Assert.assertEquals
import org.junit.Test

class ChatHistoryTest {
    private data class Msg(val sender: String, val content: String)

    private fun history(messages: List<Msg>, maxTurns: Int = 10) =
        validChatHistory(messages, sender = { it.sender }, content = { it.content }, maxTurns = maxTurns)

    @Test
    fun greetingFirstIsSkippedAndTurnsAlternate() {
        val result = history(
            listOf(
                Msg("model", "Hello!"),
                Msg("user", "First question"),
                Msg("model", "First answer"),
                Msg("user", "Second question"),
                Msg("model", "Second answer")
            )
        )
        assertEquals(
            listOf("user", "model", "user", "model"),
            result.map { it.role }
        )
        assertEquals("Second answer", result.last().text)
    }

    @Test
    fun unclosedUserTurnIsNotSentAsHistory() {
        val result = history(
            listOf(
                Msg("user", "Answered question"),
                Msg("model", "Answer"),
                Msg("user", "Unanswered question")
            )
        )
        assertEquals(listOf("Answered question", "Answer"), result.map { it.text })
    }

    @Test
    fun blankAndErrorTurnsAreSkipped() {
        val result = history(
            listOf(
                Msg("user", "Question"),
                Msg("model", "[Error: failed]"),
                Msg("user", "Retry"),
                Msg("model", "Answer")
            )
        )
        assertEquals(listOf("Retry", "Answer"), result.map { it.text })
    }

    @Test
    fun historyIsCappedAtMaxTurns() {
        val messages = (1..8).flatMap { i ->
            listOf(Msg("user", "Q$i"), Msg("model", "A$i"))
        }
        val result = history(messages, maxTurns = 10)
        assertEquals(10, result.size)
        assertEquals("Q4", result.first().text)
        assertEquals("A8", result.last().text)
    }
}
