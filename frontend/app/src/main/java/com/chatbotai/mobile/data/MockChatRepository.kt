package com.chatbotai.mobile.data

import com.chatbotai.mobile.data.model.ChatOutcome
import com.chatbotai.mobile.data.model.ChatReply
import com.chatbotai.mobile.data.model.MessageReference
import com.chatbotai.mobile.data.remote.ApiError
import java.io.IOException

/**
 * Placeholder assistant used until a real chat API is wired up.
 * Prompts containing "offline" fail on purpose to exercise the error state.
 */
class MockChatRepository : ChatRepository {

    override suspend fun send(sessionId: Long?, prompt: String, clientMessageId: String): ChatOutcome {
        if (prompt.contains("offline", ignoreCase = true)) {
            return ChatOutcome.Failure(ApiError.Network(IOException("NETBOT unreachable")), sessionId)
        }
        return ChatOutcome.Success(
            sessionId = sessionId ?: 1L,
            reply = ChatReply(
                reply = answerFor(prompt),
                source = "fallback",
                sessionTitle = prompt.take(48),
                references = referencesFor(prompt),
                materialsUsed = referencesFor(prompt).mapNotNull { it.materialTitle },
            ),
        )
    }

    private fun referencesFor(prompt: String): List<MessageReference> {
        val text = prompt.lowercase()
        return when {
            text.contains("subnet") -> listOf(
                MessageReference(
                    materialTitle = "Modul 3 - Subnetting",
                    displayLabel = "Modul 3 - Subnetting — Slide 4–5",
                    slideNumbers = listOf(4, 5),
                ),
            )
            text.contains("tcp") || text.contains("udp") -> listOf(
                MessageReference(
                    materialTitle = "Modul 2 - TCP/IP",
                    displayLabel = "Modul 2 - TCP/IP — Slide 7–9",
                    slideNumbers = listOf(7, 8, 9),
                ),
            )
            else -> emptyList()
        }
    }

    private fun answerFor(prompt: String): String {
        val text = prompt.lowercase()
        return when {
            text.contains("tcp") && text.contains("udp") -> """
                ## Reliability or speed?
                Both carry data between applications, but they make different trade-offs.

                **TCP · reliable and ordered**
                Establishes a connection, retries lost data and delivers bytes in order. Used for web pages and file transfers.

                **UDP · lightweight datagrams**
                No built-in delivery or ordering guarantees. Useful for live calls and games where low latency matters.

                Think of TCP as tracked delivery; UDP as a live announcement.
            """.trimIndent()

            text.contains("subnet") -> """
                ## Four equal subnets
                Borrow two host bits to create four /26 networks from a /24.

                **192.168.1.0/26**
                Hosts .1 to .62

                **192.168.1.64/26**
                Hosts .65 to .126

                **192.168.1.128/26**
                Hosts .129 to .190

                **192.168.1.192/26**
                Hosts .193 to .254
            """.trimIndent()

            text.contains("osi") -> """
                ## Seven layers, one trip
                The OSI model describes how data moves from an app down to a cable and back.

                **Application and presentation**
                What the user sees: services, formats, encoding and encryption.

                **Session and transport**
                Keeping conversations together and delivering data end to end.

                **Network, data link and physical**
                Addressing, framing and the signals on the wire.
            """.trimIndent()

            text.contains("rps") -> """
                ## No RPS connected yet
                Upload your semester learning plan to get answers tied to your course, topic and meeting.

                Until then, answers use general networking knowledge.
            """.trimIndent()

            else -> """
                ## Here's the short version
                I'd start by naming the goal in one sentence, then break the problem into the smallest question you can answer first.

                > This reply comes from sample data. Connect a real model to replace it.

                Tell me which part you want to unpack and we can go deeper.
            """.trimIndent()
        }
    }
}
