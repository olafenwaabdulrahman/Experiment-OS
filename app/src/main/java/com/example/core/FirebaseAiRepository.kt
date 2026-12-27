package com.example.core

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

class FirebaseAiRepository {
    companion object {
        private const val TAG = "FirebaseAiRepository"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
        private const val RIA_SYSTEM_PROMPT =
            "You are Ria, the built-in privacy-first assistant of Experiment OS. " +
                "Answer questions clearly, concisely, and helpfully. Focus on accuracy and practical guidance."
    }

    private fun buildModel(modelName: String, level: ThinkingLevel, systemText: String = RIA_SYSTEM_PROMPT): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = content { text(systemText) },
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private fun isTransient(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    fun streamAnswer(prompt: String, docsSystemContext: String? = null): Flow<RiaCloudState> = flow {
        emit(RiaCloudState.Loading)
        val systemText = docsSystemContext?.takeIf { it.isNotBlank() } ?: RIA_SYSTEM_PROMPT
        val primaryModel = buildModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW, systemText = systemText)
        val fallbackModel = buildModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL, systemText = systemText)
        try {
            val text = try {
                withTimeout(PRIMARY_TIMEOUT_MS) {
                    collectStream(primaryModel, prompt) { partial ->
                        emit(RiaCloudState.Streaming(partial))
                    }
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary model timed out; failing over", e)
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    collectStream(fallbackModel, prompt) { partial ->
                        emit(RiaCloudState.Streaming(partial))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransient(e)) throw e
                Log.w(TAG, "Primary model hit transient error; failing over", e)
                withTimeout(FALLBACK_TIMEOUT_MS) {
                    collectStream(fallbackModel, prompt) { partial ->
                        emit(RiaCloudState.Streaming(partial))
                    }
                }
            }
            if (text.isBlank()) {
                emit(RiaCloudState.Error("Ria received an empty cloud response."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI request timed out", e)
            emit(RiaCloudState.Error("Cloud request timed out. Try again or use offline commands."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI Logic error", e)
            emit(RiaCloudState.Error(e.localizedMessage ?: "Cloud AI request failed."))
        }
    }

    private suspend fun collectStream(
        model: GenerativeModel,
        prompt: String,
        onPartial: suspend (String) -> Unit
    ): String {
        val buf = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buf.append(delta)
                onPartial(buf.toString())
            }
        }
        return buf.toString()
    }
}
