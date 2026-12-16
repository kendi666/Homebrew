package com.brewmaster.data

import android.content.Context
import com.brewmaster.domain.gear.Dripper
import com.brewmaster.domain.gear.Drippers
import com.brewmaster.domain.gear.Water
import com.brewmaster.domain.gear.Waters

/** The person's own gear, picked from the catalogue in Settings. Stays on this phone. */
object GearStore {
    private const val PREFS = "brew_gear"
    private const val DRIPPERS = "drippers"
    private const val LAST_DRIPPER = "last_dripper"
    private const val WATER = "water"
    private const val WATER_PPM = "water_ppm"
    private const val LAST_DOSE = "last_dose"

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

    /** The water usually brewed with. Null when not set. */
    fun water(context: Context): Water? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val ppm = prefs.getInt(WATER_PPM, -1).takeIf { it >= 0 }
        return Waters.byId(prefs.getString(WATER, null), ppm)
    }

    fun waterId(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(WATER, null)

    fun customPpm(context: Context): Int? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(WATER_PPM, -1).takeIf { it >= 0 }

    fun setWater(context: Context, id: String?, customPpm: Int? = null) {
        val editor = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(WATER, id)
        if (customPpm != null) editor.putInt(WATER_PPM, customPpm)
        editor.apply()
    }

    /** The dose Ez Brew used last, in g. */
    fun lastDose(context: Context): Double? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat(LAST_DOSE, -1f).takeIf { it > 0f }?.toDouble()

    fun setLastDose(context: Context, dose: Double) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat(LAST_DOSE, dose.toFloat()).apply()
    }

    fun setLastDripper(context: Context, id: String?) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(LAST_DRIPPER, id)
            .apply()
    }
}
