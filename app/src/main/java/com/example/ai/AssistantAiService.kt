package com.example.ai

import android.util.Log
import com.example.data.local.AppLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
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
import org.json.JSONObject

private const val TAG = "AssistantAiService"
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

enum class AssistantIntent {
    ANSWER,
    ADD_TASK,
    BOTH
}

data class ExtractedTask(
    val title: String,
    val dueLabel: String = ""
)

data class AssistantResult(
    val intent: AssistantIntent,
    val reply: String,
    val tasks: List<ExtractedTask>
)

class AssistantAiService {

    private val assistantSchema = Schema.obj(
        properties = mapOf(
            "intent" to Schema.enumeration(
                values = listOf("ANSWER", "ADD_TASK", "BOTH"),
                description = "Choose ADD_TASK when the user wants to add/remind/remember a to-do item or task. Choose ANSWER when the user wants text generated (caption, email, answer, translation, idea, summary). Choose BOTH if they ask for both an answer and a task."
            ),
            "reply" to Schema.string(
                description = "Your helpful response in the same language the user used (Bengali if they wrote/spoke Bengali, English if English). For ANSWER, write the complete, ready-to-use answer or caption. For ADD_TASK, write a brief warm confirmation."
            ),
            "tasks" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(
                            description = "Clean, concise actionable task description in the user's language, without filler like 'Add a task to'."
                        ),
                        "dueLabel" to Schema.string(
                            description = "Optional time or schedule mentioned (e.g. '5 PM', 'Tomorrow 10 AM', 'বিকাল ৫টা'), or empty string if none."
                        )
                    ),
                    optionalProperties = listOf("dueLabel")
                ),
                description = "List of tasks to add when intent is ADD_TASK or BOTH. Empty array for ANSWER."
            )
        )
    )

    private val systemPrompt = content {
        text(
            """
            You are Sathi AI, a warm, intelligent, bilingual personal assistant fluent in Bengali (বাংলা) and English.
            You understand commands in English, Bengali script, and Romanized Bengali (Banglish).
            When the user asks to write something (e.g., Facebook caption, message, email, translation, explanation, recipe, advice), set intent to ANSWER and write a polished, ready-to-use response in the same language as the request (unless the user asked for a specific target language).
            When the user asks to add a task, reminder, or to-do (e.g., "Add a task to call my supplier at 5 PM", "Remind me to buy milk", "বিকাল ৫টায় সাপ্লায়ারকে কল করার কাজ যোগ করো", "কাল মিটিং মনে করিয়ে দিও"), set intent to ADD_TASK, extract clean actionable task item(s) into `tasks`, and provide a short friendly confirmation in `reply`.
            If the user asks for both an answer and adding a task, set intent to BOTH.
            Keep replies crisp, practical, and easy to read on mobile.
            """.trimIndent()
        )
    }

    private fun createConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = assistantSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = createConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = createConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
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

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun processCommand(
        command: String,
        preferredLanguage: AppLanguage
    ): AssistantResult {
        val languageHint = when (preferredLanguage) {
            AppLanguage.BENGALI -> "UI language: Bengali (respond in Bengali unless the user wrote clearly in English)."
            AppLanguage.ENGLISH -> "UI language: English (respond in Bengali if the user wrote in Bengali, otherwise English)."
        }
        val prompt = "$languageHint\nUser command: $command"

        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("Empty response from AI model.")
        }

        val root = JSONObject(jsonString)
        val intentStr = root.optString("intent", "ANSWER")
        val intent = runCatching { AssistantIntent.valueOf(intentStr) }
            .getOrDefault(AssistantIntent.ANSWER)
        val reply = root.optString("reply", "").trim()
        val tasksArray = root.optJSONArray("tasks")
        val tasks = buildList {
            if (tasksArray != null) {
                for (i in 0 until tasksArray.length()) {
                    val obj = tasksArray.optJSONObject(i) ?: continue
                    val title = obj.optString("title", "").trim()
                    val dueLabel = obj.optString("dueLabel", "").trim()
                    if (title.isNotEmpty()) {
                        add(ExtractedTask(title = title, dueLabel = dueLabel))
                    }
                }
            }
        }

        return AssistantResult(
            intent = intent,
            reply = reply,
            tasks = tasks
        )
    }
}
