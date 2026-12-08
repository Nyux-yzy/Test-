package com.example.ui.screens.space

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Base64
import android.os.Build
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import kotlinx.coroutines.delay
import java.io.File

@Composable
fun GameSpaceIntroScreen(
    onIntroFinished: () -> Unit,
    onBack: () -> Unit,
    allowSkip: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var finished by remember { mutableStateOf(false) }

    fun completeOnce() {
        if (!finished) {
            finished = true
            onIntroFinished()
        }
    }

    BackHandler {
        if (!finished) {
            finished = true
            onBack()
        }
    }

    // Safety fallback in case emulator media decoder stalls
    LaunchedEffect(allowSkip) {
        // Give the launch intro time to finish; keep a generous fallback only
        // for media playback stalls that do not report an error.
        delay(if (allowSkip) 5000L else 30_000L)
        completeOnce()
    }

    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { videoViewRef?.stopPlayback() }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                VideoView(ctx).apply {
                    videoViewRef = this
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        setAudioFocusRequest(android.media.AudioManager.AUDIOFOCUS_NONE)
                    }
                    setOnPreparedListener { mp: MediaPlayer ->
                        mp.isLooping = false
                        runCatching {
                            mp.setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setUsage(AudioAttributes.USAGE_GAME)
                                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                    .build()
                            )
                        }
                        start()
                    }
                    setOnCompletionListener {
                        completeOnce()
                    }
                    setOnErrorListener { _, _, _ ->
                        completeOnce()
                        true
                    }
                    runCatching {
                        val videoFile = File(ctx.cacheDir, "nexora_game_space_intro.mp4")
                        if (!videoFile.exists() || videoFile.length() == 0L) {
                            val encodedVideo = ctx.resources
                                .openRawResource(R.raw.nexora_game_space_intro)
                                .bufferedReader()
                                .use { it.readText() }
                            videoFile.writeBytes(Base64.decode(encodedVideo, Base64.DEFAULT))
                        }
                        setVideoPath(videoFile.absolutePath)
                    }.onFailure {
                        completeOnce()
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        if (allowSkip) Surface(
            onClick = { completeOnce() },
            shape = RoundedCornerShape(18.dp),
            color = Color(0xAA0A101A),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 18.dp, end = 20.dp)
                .border(1.dp, Color(0x66B49AFF), RoundedCornerShape(18.dp))
                .testTag("intro_skip_button")
        ) {
            Text(
                text = "Pular ›",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
            )
        }
    }
}
