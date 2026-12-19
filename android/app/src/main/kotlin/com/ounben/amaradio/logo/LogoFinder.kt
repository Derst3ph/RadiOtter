package com.ounben.amaradio.logo

import android.content.Context
import android.util.Log
import androidx.preference.PreferenceManager
import com.ounben.amaradio.database.AMARadioDatabase
import kotlinx.coroutines.runBlocking
import java.io.File

/** Looks up replacement logos in the station catalog. All functions block. */
object LogoFinder {
    private const val TAG = "LogoFinder"
    private const val PREF_CLEANED = "logo_placeholders_removed"

    @Volatile
    private var index: LogoIndex? = null

    fun find(context: Context, stationUuid: String, name: String): String? {
        return try {
            val dao = AMARadioDatabase.getDatabase(context).stationDao()
            val homepage = runBlocking { dao.getStationByUuid(stationUuid) }?.homepage
            index(context).find(name, homepage)
        } catch (t: Throwable) {
            Log.w(TAG, "Logo lookup failed for $stationUuid", t)
            null
        }
    }

    /** The icon of the station's own website. */
    fun fromWebsite(context: Context, stationUuid: String, name: String): String? {
        return try {
            val dao = AMARadioDatabase.getDatabase(context).stationDao()
            val own = runBlocking { dao.getStationByUuid(stationUuid) }?.homepage
            SiteIcon.find(own?.takeIf { it.isNotBlank() } ?: index(context).homepageFor(name))
        } catch (t: Throwable) {
            Log.w(TAG, "Website icon lookup failed for $stationUuid", t)
            null
        }
    }

    @Synchronized
    private fun index(context: Context): LogoIndex = index ?: LogoIndex().also { built ->
        AMARadioDatabase.getDatabase(context).stationDao().getStationsWithLogo().forEach {
            built.add(it.name, it.homepage, it.favicon, it.clickCount)
        }
        index = built
    }

    /**
     * Earlier versions stored letter placeholders as if they were logos. Removes the stored icons
     * of catalog stations once; icons of the user's own stations stay.
     */
    fun removeStoredPlaceholders(context: Context) {
        try {
            val prefs = PreferenceManager.getDefaultSharedPreferences(context)
            if (prefs.getBoolean(PREF_CLEANED, false)) return
            val dao = AMARadioDatabase.getDatabase(context).stationDao()
            File(context.filesDir, "station_icons").listFiles()?.forEach { file ->
                if (runBlocking { dao.getStationByUuid(file.nameWithoutExtension) } != null) file.delete()
            }
            prefs.edit().putBoolean(PREF_CLEANED, true).apply()
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to remove stored placeholders", t)
        }
    }
}
