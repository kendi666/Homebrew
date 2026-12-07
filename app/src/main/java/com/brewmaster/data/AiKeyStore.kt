package com.brewmaster.data

import android.content.Context

/** The key the user types in Settings. Nothing here is a built-in secret. */
object AiKeyStore {
    private const val PREFS = "brew_settings"
    private const val FIELD = "ai_api_key"

    fun read(context: Context): String {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(FIELD, "")
            .orEmpty()
    }

    fun write(context: Context, value: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(FIELD, value.trim())
            .apply()
    }
}
