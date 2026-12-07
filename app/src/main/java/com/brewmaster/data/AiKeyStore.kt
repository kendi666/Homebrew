package com.brewmaster.data

import android.content.Context

/**
 * The key the user types in Settings. Nothing here is a built-in secret.
 *
 * It lives in its own preferences file, which the backup rules
 * (res/xml/backup_rules.xml, res/xml/data_extraction_rules.xml) leave out, so the
 * key is not copied to a cloud backup or to a new phone.
 */
object AiKeyStore {
    private const val PREFS = "brew_ai_key"
    /** Where earlier versions kept the key. Read once and moved. */
    private const val OLD_PREFS = "brew_settings"
    private const val FIELD = "ai_api_key"

    fun read(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString(FIELD, null)?.let { return it }
        val old = context.getSharedPreferences(OLD_PREFS, Context.MODE_PRIVATE)
        val legacy = old.getString(FIELD, null)?.trim().orEmpty()
        if (legacy.isNotEmpty()) {
            prefs.edit().putString(FIELD, legacy).apply()
            old.edit().remove(FIELD).apply()
        }
        return legacy
    }

    fun write(context: Context, value: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(FIELD, value.trim())
            .apply()
        context.getSharedPreferences(OLD_PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(FIELD)
            .apply()
    }
}
