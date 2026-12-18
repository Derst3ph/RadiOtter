package com.ounben.amaradio

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import androidx.preference.PreferenceManager
import com.ounben.amaradio.database.AMARadioDatabase
import com.ounben.amaradio.database.user.AMARadioUserDatabase
import com.ounben.amaradio.logo.LogoFinder
import com.ounben.amaradio.opening.OpeningAnimation
import com.ounben.amaradio.opening.OpeningJingle
import com.ounben.amaradio.ui.AMARadioTheme
import com.ounben.amaradio.utils.LocaleUtils
import com.ounben.amaradio.utils.UiScaler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SplashActivity : ComponentActivity() {
    companion object {
        private const val TAG = "SplashActivity"
    }

    override fun attachBaseContext(newBase: Context) {
        val wrapped = try {
            val sharedPref = PreferenceManager.getDefaultSharedPreferences(newBase)
            val lang = sharedPref.getString("settings_language", "system") ?: "system"
            val localeContext = LocaleUtils.wrapContext(newBase, lang)
            UiScaler.wrapContext(localeContext)
        } catch (t: Throwable) {
            Log.w(TAG, "attachBaseContext wrapping failed, using base context", t)
            newBase
        }
        super.attachBaseContext(wrapped)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            enableEdgeToEdge()
        } catch (t: Throwable) {
            Log.w(TAG, "enableEdgeToEdge failed", t)
        }

        // Opening: only on a fresh start and never over a running station or other audio.
        val audio = getSystemService(AUDIO_SERVICE) as AudioManager
        val showOpening = savedInstanceState == null && !audio.isMusicActive
        val startedAt = SystemClock.elapsedRealtime()
        if (showOpening) OpeningJingle.start(applicationContext)

        // Asynchronous DB Unpacking & Initialization on Dispatchers.IO
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    LogoFinder.removeStoredPlaceholders(applicationContext)

                    // Pre-warm and unpack Asset SQLite databases off the Main Thread
                    try {
                        val catalogDb = AMARadioDatabase.getDatabase(applicationContext)
                        catalogDb.stationDao().getStationCount()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        Log.e(TAG, "Catalog database pre-warm on Dispatchers.IO failed", t)
                    }

                    try {
                        val userDb = AMARadioUserDatabase.getDatabase(applicationContext)
                        userDb.favoriteDao().getAllFavorites()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        Log.e(TAG, "User database pre-warm on Dispatchers.IO failed", t)
                    }
                }

                if (showOpening) {
                    delay(OpeningJingle.DURATION_MS - (SystemClock.elapsedRealtime() - startedAt))
                }

                // Navigate to ActivityMain once I/O is finished
                val intent = Intent(this@SplashActivity, ActivityMain::class.java)
                try {
                    getIntent()?.extras?.let { intent.putExtras(it) }
                } catch (t: Throwable) {
                    Log.w(TAG, "Failed to copy launch intent extras", t)
                }
                try {
                    startActivity(intent)
                } catch (t: Throwable) {
                    Log.e(TAG, "Failed to start ActivityMain from SplashActivity", t)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "SplashActivity launch coroutine failed", t)
            } finally {
                if (!isFinishing) {
                    finish()
                }
            }
        }

        setContent {
            AMARadioTheme {
                OpeningAnimation(animate = showOpening)
            }
        }
    }
}
