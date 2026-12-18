package com.ounben.amaradio.opening

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.SystemClock
import android.util.Log
import com.ounben.amaradio.R
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** The short RadiOtter melody, on the phone and in the car. */
object OpeningJingle {
    const val DURATION_MS = 2000L
    const val ANDROID_AUTO_PACKAGE = "com.google.android.projection.gearhead"

    private const val TAG = "OpeningJingle"
    // Android Auto reconnects its media browser often; one greeting per drive is enough.
    private const val CAR_COOLDOWN_MS = 10 * 60 * 1000L

    private var pendingForCar = false
    private var lastCarRequest: Long? = null

    @Synchronized
    fun onCarConnected() {
        val now = SystemClock.elapsedRealtime()
        val last = lastCarRequest
        if (last == null || now - last > CAR_COOLDOWN_MS) pendingForCar = true
        lastCarRequest = now
    }

    @Synchronized
    fun consumeForCar(): Boolean = pendingForCar.also { pendingForCar = false }

    /** Starts the melody unless other audio is already playing. */
    fun start(context: Context, onDone: () -> Unit = {}): MediaPlayer? {
        return try {
            val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (audio.isMusicActive) return null
            val attributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            MediaPlayer.create(context, R.raw.radiotter_opening, attributes, audio.generateAudioSessionId())
                ?.apply {
                    setOnCompletionListener {
                        it.release()
                        onDone()
                    }
                    start()
                }
        } catch (t: Throwable) {
            Log.w(TAG, "Opening melody could not be played", t)
            null
        }
    }

    /** Plays the melody and returns when it has ended. */
    suspend fun playAndWait(context: Context) {
        var player: MediaPlayer? = null
        val finished = withTimeoutOrNull(DURATION_MS + 1000) {
            suspendCancellableCoroutine { continuation ->
                player = start(context) { if (continuation.isActive) continuation.resume(Unit) }
                if (player == null) continuation.resume(Unit)
                continuation.invokeOnCancellation {
                    try { player?.release() } catch (_: Exception) {}
                }
            }
        }
        if (finished == null) {
            try { player?.release() } catch (_: Exception) {}
        }
    }
}
