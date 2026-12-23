package com.amdroid.qure

import com.google.mlkit.genai.common.DownloadCallback
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.GenerateContentRequest
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.java.GenerativeModelFutures
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class OnDeviceAssistant {
    private val model = GenerativeModelFutures.from(Generation.getClient())

    suspend fun status(): Int = withContext(Dispatchers.IO) {
        model.checkStatus().get(30, TimeUnit.SECONDS)
    }

    suspend fun downloadModel() = suspendCancellableCoroutine { continuation ->
        model.download(object : DownloadCallback {
            override fun onDownloadStarted(bytesToDownload: Long) = Unit
            override fun onDownloadProgress(totalBytesDownloaded: Long) = Unit
            override fun onDownloadCompleted() {
                if (continuation.isActive) continuation.resume(Unit)
            }
            override fun onDownloadFailed(e: GenAiException) {
                if (continuation.isActive) continuation.resumeWithException(e)
            }
        })
    }

    suspend fun answer(question: String, responseStyle: String): String = withContext(Dispatchers.IO) {
        check(model.checkStatus().get(30, TimeUnit.SECONDS) == FeatureStatus.AVAILABLE) {
            "Gemini Nano is not ready on this device. Download it or choose cloud AI."
        }
        val prompt = """
            You are Qure's assistant for general app usage, troubleshooting, and programming help.
            Offer code as a reviewable suggestion only. Never claim to edit or install executable code.
            Do not ask the user to share passwords, API keys, or other secrets.
            Keep security guidance defensive and authorized; do not provide exploit instructions or code.
            ${if (responseStyle == "detailed") "Prefer detailed, step-by-step explanations with examples." else "Prefer concise, practical answers."}

            User request:
            $question
        """.trimIndent()
        val request = GenerateContentRequest.Builder(TextPart(prompt)).build()
        model.generateContent(request).get(120, TimeUnit.SECONDS)
            .candidates.firstOrNull()?.text?.takeIf { it.isNotBlank() }
            ?: "Gemini Nano did not return a response."
    }
}

class CloudAssistantClient(private val backendUrl: String) {
    suspend fun answer(firebaseToken: String, question: String, responseStyle: String): String =
        withContext(Dispatchers.IO) {
            val baseUrl = backendUrl.trimEnd('/')
            val baseUri = URI(baseUrl)
            require(
                baseUri.scheme == "https" &&
                    baseUri.host != null &&
                    baseUri.userInfo == null &&
                    baseUri.rawQuery == null &&
                    baseUri.rawFragment == null
            ) {
                "Cloud assistant requires a configured HTTPS backend."
            }
            val connection = (URL("$baseUrl/v1/assistant/chat").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 10_000
                readTimeout = 35_000
                doOutput = true
                instanceFollowRedirects = false
                setRequestProperty("Authorization", "Bearer $firebaseToken")
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            try {
                val body = JSONObject()
                    .put("message", question)
                    .put("style", responseStyle)
                    .toString()
                    .toByteArray(Charsets.UTF_8)
                connection.outputStream.use { it.write(body) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val responseBytes = stream?.use { readBounded(it, 262_144) } ?: byteArrayOf()
                val response = responseBytes.toString(Charsets.UTF_8)
                if (status !in 200..299) {
                    throw IOException("Cloud assistant request failed (HTTP $status).")
                }
                JSONObject(response).getString("reply").takeIf { it.isNotBlank() }
                    ?: throw IOException("Cloud assistant returned an empty response.")
            } finally {
                connection.disconnect()
            }
        }
}

private fun readBounded(input: InputStream, limit: Int): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val count = input.read(buffer)
        if (count < 0) return output.toByteArray()
        if (output.size() + count > limit) throw IOException("Cloud assistant response was too large.")
        output.write(buffer, 0, count)
    }
}
