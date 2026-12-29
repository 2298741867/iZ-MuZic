// SPDX-License-Identifier: Apache-2.0
// Copyright 2026 iZzuddin Slaton with Gemini, Muse, Cloudflare, Firebase, and AI Studio
package com.synchrostream.app.ai

/**
 * Builds valid Gemini startChat history from prior messages.
 *
 * Callers pass the messages that existed BEFORE the new user prompt, so no
 * previous turn depends on dropLast(1) bookkeeping. The result alternates
 * user/model starting with user, skips blank and error placeholder turns,
 * ends with a model turn (the new prompt becomes the next user turn), and
 * keeps at most [maxTurns] turns.
 */
fun <T> validChatHistory(
    priorMessages: List<T>,
    sender: (T) -> String,
    content: (T) -> String,
    maxTurns: Int = 10
): List<AiHistoryTurn> {
    val turns = mutableListOf<AiHistoryTurn>()
    var expectingUser = true
    for (msg in priorMessages) {
        val text = content(msg)
        if (text.isBlank() || text.startsWith("[Error")) continue
        if (expectingUser && sender(msg) == "user") {
            turns.add(AiHistoryTurn("user", text))
            expectingUser = false
        } else if (!expectingUser && sender(msg) == "user") {
            // A retry after a failed/blank model turn replaces the unclosed user turn.
            turns[turns.size - 1] = AiHistoryTurn("user", text)
        } else if (!expectingUser && sender(msg) == "model") {
            turns.add(AiHistoryTurn("model", text))
            expectingUser = true
        }
    }
    if (turns.lastOrNull()?.role == "user") {
        turns.removeAt(turns.size - 1)
    }
    return turns.takeLast(maxTurns)
}
