package com.brewmaster.data

import android.content.Context
import com.brewmaster.domain.gear.Dripper
import com.brewmaster.domain.gear.Drippers

/** The person's own gear, picked from the catalogue in Settings. Stays on this phone. */
object GearStore {
    private const val PREFS = "brew_gear"
    private const val DRIPPERS = "drippers"
    private const val LAST_DRIPPER = "last_dripper"

    fun drippers(context: Context): List<Dripper> {
        val ids = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(DRIPPERS, emptySet())
            .orEmpty()
        return Drippers.ALL.filter { it.id in ids }
    }

    fun setDrippers(context: Context, ids: Set<String>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            // A fresh set: SharedPreferences must not be handed back the set it returned.
            .putStringSet(DRIPPERS, HashSet(ids))
            .apply()
    }

    /** The dripper used last in Ez Brew, so the next brew starts there. */
    fun lastDripper(context: Context): Dripper? =
        Drippers.byId(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(LAST_DRIPPER, null))

    fun setLastDripper(context: Context, id: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(LAST_DRIPPER, id)
            .apply()
    }
}
