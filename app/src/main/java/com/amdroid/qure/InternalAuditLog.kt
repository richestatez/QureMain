package com.amdroid.qure

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** App-private encrypted audit journal. Read-only UI access; no edit/delete API is exposed. */
class InternalAuditLog(context: Context) {
    private val file = File(context.noBackupFilesDir, "sentinel-audit.jsonl.enc")
    private val alias = "sentinel_internal_audit_v1"

    @Synchronized
    fun append(action: String, detail: String = "") {
        val payload = JSONObject()
            .put("timestamp", System.currentTimeMillis())
            .put("action", action.take(80))
            .put("detail", detail.take(500))
            .toString().toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(payload)
        val line = Base64.encodeToString(cipher.iv + encrypted, Base64.NO_WRAP)
        file.appendText(line + "\n", Charsets.UTF_8)
    }

    @Synchronized
    fun readOnlyEntries(limit: Int = 100): List<String> {
        if (!file.exists()) return emptyList()
        return file.readLines().asReversed().take(limit).mapNotNull { line ->
            try {
                val bytes = Base64.decode(line, Base64.NO_WRAP)
                val iv = bytes.copyOfRange(0, 12)
                val ciphertext = bytes.copyOfRange(12, bytes.size)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
                val json = JSONObject(String(cipher.doFinal(ciphertext), Charsets.UTF_8))
                "${json.optString("timestamp")} · ${json.optString("action")} · ${json.optString("detail")}"
            } catch (_: Exception) { "An audit entry failed integrity verification." }
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }
}
