package com.ounben.amaradio.opening

import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.viewinterop.AndroidView
import com.ounben.amaradio.R
import com.ounben.amaradio.Utils

/** The intro video in the colours of the chosen theme. Its sound comes from [OpeningJingle]. */
@Composable
fun OpeningAnimation(animate: Boolean) {
    val context = LocalContext.current
    val dark = remember { Utils.isDarkTheme(context) }
    val background = if (dark) Color(0xFF1D1B38) else Color(0xFFDEDCF9)
    Box(Modifier.fillMaxSize().background(background), contentAlignment = Alignment.Center) {
        if (!animate) {
            Image(
                painterResource(if (dark) R.drawable.radiotter_logo_dark else R.drawable.radiotter_logo_light),
                contentDescription = null,
                modifier = Modifier.fillMaxWidth(0.7f)
            )
            return@Box
        }
        // A video view is black until its first frame, so it stays covered until then.
        var started by remember { mutableStateOf(false) }
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            AndroidView(
                factory = { viewContext ->
                    VideoView(viewContext).apply {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            setAudioFocusRequest(AudioManager.AUDIOFOCUS_NONE)
                        }
                        val video = if (dark) R.raw.radiotter_intro_dark else R.raw.radiotter_intro_light
                        setVideoURI(Uri.parse("android.resource://${viewContext.packageName}/$video"))
                        setOnPreparedListener { it.setVolume(0f, 0f) }
                        setOnInfoListener { _, what, _ ->
                            if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) started = true
                            false
                        }
                        setOnErrorListener { _, _, _ -> true }
                        start()
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            // Soft edges hide the border of the video's gradient.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to background, 0.25f to Color.Transparent,
                        0.75f to Color.Transparent, 1f to background
                    )
                )
            )
            if (!started) Box(Modifier.fillMaxSize().background(background))
        }
    }
}
