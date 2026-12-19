package com.debtflow.feature.nlp

import com.debtflow.core.domain.model.SanitizedRelationPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Pass a complete proxy endpoint, or an OpenAI-compatible base URL ending in /v1. */
class GroqRelationClient(
    baseUrl: String, private val bearerToken: String? = null,
    private val model: String = "openai/gpt-oss-20b"
) {
    private val endpoint = baseUrl.trimEnd('/').let { if (it.endsWith("/v1")) "$it/chat/completions" else it }
    private val http = OkHttpClient.Builder()
        .callTimeout(3000, TimeUnit.MILLISECONDS)
        .connectTimeout(3000, TimeUnit.MILLISECONDS)
        .readTimeout(3000, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .followRedirects(false)
        .followSslRedirects(false)
        // OkHttp can otherwise repeat a 503 response with Retry-After: 0.
        .addNetworkInterceptor { chain ->
            val response = chain.proceed(chain.request())
            if (response.code == 503) response.newBuilder().removeHeader("Retry-After").build() else response
        }.build()

    private val schema = Json.parseToJsonElement("""
        {
          "type":"json_schema",
          "json_schema":{
            "name":"relation","strict":true,
            "schema":{
              "type":"object","additionalProperties":false,
              "required":["target","relation","source","needs_review"],
              "properties":{
                "target":{"type":"string"},
                "relation":{"type":"string","enum":["same_amount","unknown"]},
                "source":{"type":"string"},
                "needs_review":{"type":"boolean"}
              }
            }
          }
        }
    """)

    /** Returns untrusted JSON for StrictLlmRelationValidator, or null to keep the local draft. */
    suspend fun requestRelation(payload: SanitizedRelationPayload): String? = withContext(Dispatchers.IO) {
        if (!payload.isSafe()) return@withContext null
        val body = buildJsonObject {
            put("model", model)
            put("response_format", schema)
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "system")
                    put("content", "Identify Vietnamese same_amount relations between P codes. Use unknown if unsure. Always require review.")
                }
                addJsonObject {
                    put("role", "user")
                    put("content", payload.sanitizedText)
                }
            }
        }
        try {
            val request = Request.Builder().url(endpoint)
                .post(body.toString().toRequestBody("application/json".toMediaType()))
                .apply { if (!bearerToken.isNullOrBlank()) header("Authorization", "Bearer $bearerToken") }
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val data = response.body?.string() ?: return@use null
                Json.parseToJsonElement(data).jsonObject["choices"]?.jsonArray?.firstOrNull()
                    ?.jsonObject?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
            }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
