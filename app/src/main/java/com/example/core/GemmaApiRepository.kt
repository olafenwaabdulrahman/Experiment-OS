package com.example.core

import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GemmaApiRepository {
    companion object {
        private const val TAG = "GemmaApiRepository"
        private const val MODEL_ID = "gemma-4-31b-it"
        private const val ENDPOINT =
            "https://generativelanguage.googleapis.com/v1beta/models/$MODEL_ID:generateContent"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    /**
     * Checks whether a real GEMINI_API_KEY was injected via AI Studio Secrets into BuildConfig.
     * No API key is ever hardcoded in source code.
     */
    fun isApiKeyConfigured(): Boolean {
        val key = try { BuildConfig.GEMINI_API_KEY } catch (_: Exception) { "" }
        return key.isNotBlank() && key != "MY_GEMINI_API_KEY"
    }

    fun generateAnswer(prompt: String, docsSystemContext: String? = null): Flow<RiaCloudState> = flow {
        val apiKey = try { BuildConfig.GEMINI_API_KEY } catch (_: Exception) { "" }
        if (apiKey.isBlank() || apiKey == "MY_GEMINI_API_KEY") {
            emit(
                RiaCloudState.Error(
                    "Gemma 4 31B requires GEMINI_API_KEY set in the AI Studio Secrets panel (never in source code). Switch Ria to Auto or Firebase AI Logic for keyless answers."
                )
            )
            return@flow
        }

        val systemText = docsSystemContext?.takeIf { it.isNotBlank() }
            ?: "You are Ria, the built-in privacy-first assistant of Experiment OS. Answer concisely and accurately."

        emit(RiaCloudState.Loading)
        try {
            val payload = JSONObject().apply {
                put(
                    "system_instruction",
                    JSONObject().apply {
                        put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put("text", systemText)
                            )
                        )
                    }
                )
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().apply {
                            put("role", "user")
                            put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                        }
                    )
                )
            }

            val req = Request.Builder()
                .url("$ENDPOINT?key=$apiKey")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()

            client.newCall(req).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    Log.e(TAG, "Gemma API error ${response.code}: $bodyStr")
                    emit(RiaCloudState.Error("Gemma 4 31B error (${response.code}). Check your GEMINI_API_KEY in Secrets."))
                    return@flow
                }
                val json = JSONObject(bodyStr)
                val candidates = json.optJSONArray("candidates")
                val parts = candidates?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                val text = buildString {
                    if (parts != null) {
                        for (i in 0 until parts.length()) {
                            append(parts.optJSONObject(i)?.optString("text", "").orEmpty())
                        }
                    }
                }.trim()
                if (text.isBlank()) {
                    emit(RiaCloudState.Error("Gemma 4 31B returned an empty response."))
                } else {
                    emit(RiaCloudState.Streaming(text))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemma 4 31B call failed", e)
            emit(RiaCloudState.Error(e.localizedMessage ?: "Gemma 4 31B request failed."))
        }
    }.flowOn(Dispatchers.IO)
}
