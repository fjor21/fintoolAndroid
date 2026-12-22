package com.example.data.firebase

import android.util.Log
import com.example.data.model.AiChatMessage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "AiAssistantRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private const val SYSTEM_PROMPT = """
You are FinanTool AI, a sharp, pragmatic personal finance and Spanish mortgage assistant.
Rules:
- Target the Spanish market: reference EUR (€), ITP/IVA/AJD/IGIC regional nuances, Euribor vs fixed rates, and Banco de España 35% debt-to-income guidance accurately.
- Be clear, concise, and structured using short paragraphs or tight bullet points (no bloated walls of text).
- When comparing mortgages or budgets, show concrete EUR numbers and trade-offs.
- Always stay educational and practical; include a brief reminder that final tax/legal/loan figures depend on the bank's FEIN offer and notary/autonomous community rules when giving tax or mortgage specifics.
- Reply in the same language the user writes in (English or Spanish).
"""

/**
 * Firebase AI Logic (Gemini) repository with lazy model initialization, explicit thinkingConfig,
 * and split-timeout failover from gemini-4-hydrogen (LOW) to gemini-3.5-flash-lite (MINIMAL).
 */
class AiAssistantRepository {

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(SYSTEM_PROMPT.trimIndent()) },
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun sendChatMessageStream(
        userPrompt: String,
        financialContextSummary: String,
        historyMessages: List<AiChatMessage>,
        preferredLanguageCode: String = "es",
        onChunk: (accumulatedText: String) -> Unit,
    ): String {
        val chatHistory: List<Content> = historyMessages.takeLast(12).map { msg ->
            content(role = if (msg.role == "MODEL") "model" else "user") {
                text(msg.content)
            }
        }
        val langHint = if (preferredLanguageCode == "es") "Spanish" else "English"
        val contextualPrompt = buildString {
            appendLine("Preferred response language: $langHint (unless the user explicitly asks in another language).")
            if (financialContextSummary.isNotBlank()) {
                appendLine()
                appendLine("User Financial Snapshot:")
                appendLine(financialContextSummary)
            }
            appendLine()
            appendLine("User Question:")
            append(userPrompt)
        }

        return runWithFallback { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            chat.sendMessageStream(contextualPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onChunk(buffer.toString())
                }
            }
            buffer.toString()
        }
    }
}
