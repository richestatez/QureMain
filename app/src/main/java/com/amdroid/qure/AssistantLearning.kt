package com.amdroid.qure

import android.content.Context

class AssistantLearning(context: Context) {
    private val preferences = context.getSharedPreferences("assistant-learning", Context.MODE_PRIVATE)

    fun recordFeedback(helpful: Boolean) {
        val key = if (helpful) HELPFUL_COUNT else NOT_HELPFUL_COUNT
        val count = preferences.getInt(key, 0)
        check(preferences.edit().putInt(key, count + 1).commit()) {
            "Could not save assistant feedback on this device."
        }
    }

    fun responseStyle(): String {
        val helpful = preferences.getInt(HELPFUL_COUNT, 0)
        val notHelpful = preferences.getInt(NOT_HELPFUL_COUNT, 0)
        return when {
            notHelpful > helpful -> "detailed"
            else -> "concise"
        }
    }

    companion object {
        private const val HELPFUL_COUNT = "helpful_count"
        private const val NOT_HELPFUL_COUNT = "not_helpful_count"
    }
}
