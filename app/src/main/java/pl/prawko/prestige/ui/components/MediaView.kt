package pl.prawko.prestige.ui.components

import android.view.TextureView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import pl.prawko.prestige.R
import pl.prawko.prestige.data.media.MediaCache
import pl.prawko.prestige.domain.model.MediaType
import pl.prawko.prestige.ui.theme.Background
import pl.prawko.prestige.ui.theme.Gold
import pl.prawko.prestige.ui.theme.MediaShape
import pl.prawko.prestige.ui.theme.Surface
import pl.prawko.prestige.ui.theme.SurfaceHigh
import pl.prawko.prestige.ui.theme.TextSecondary

/** Dostarczane w MainActivity, żeby komponenty mogły używać wspólnej pamięci podręcznej mediów. */
val LocalMediaCache = staticCompositionLocalOf<MediaCache?> { null }

/**
 * Media pytania: 16:9, zaokrąglenie 20 dp.
 * Film nie startuje sam: odtwarza się, gdy [play] = true; [showStart] pokazuje złoty przycisk Start (tylko przy filmie).
 * Po 2 nieudanych próbach pojawia się „Pomiń media”, które wywołuje [onSkip].
 */
@Composable
fun MediaView(
    url: String,
    type: MediaType,
    play: Boolean,
    showStart: Boolean,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
    onReady: () -> Unit = {},
    onEnded: () -> Unit = {},
    onSkip: () -> Unit = {},
) {
    var attempt by remember(url) { mutableIntStateOf(0) }
    var failures by remember(url) { mutableIntStateOf(0) }
    var failed by remember(url) { mutableStateOf(false) }
    var loaded by remember(url) { mutableStateOf(false) }
    var skipped by remember(url) { mutableStateOf(false) }
    val ready by rememberUpdatedState(onReady)
    val ended by rememberUpdatedState(onEnded)
    val skip by rememberUpdatedState(onSkip)

    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(MediaShape)
            .background(Surface),
        contentAlignment = Alignment.Center,
    ) {
        when {
            skipped -> Unit
            failed -> MediaError(
                showSkip = failures >= 2,
                onRetry = { failed = false; attempt++ },
                onSkip = { skipped = true; skip() },
            )
            else -> {
                val onLoaded = { if (!loaded) { loaded = true; ready() } }
                val onError = { failures++; failed = true; loaded = false }
                key(attempt) {
                    if (type == MediaType.VIDEO) {
                        VideoPlayer(url, play, onLoaded, { ended() }, onError)
                    } else {
                        AsyncImage(
                            model = url,
                            contentDescription = stringResource(R.string.media_description),
                            contentScale = ContentScale.Fit,
                            onSuccess = { onLoaded() },
                            onError = { onError() },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                if (!loaded) Shimmer()
                // Start tylko przy filmie: zdjęcia nie mają czego odtwarzać.
                if (loaded && showStart && type == MediaType.VIDEO) StartButton(onStart)
            }
        }
    }
}

@Composable
private fun VideoPlayer(url: String, play: Boolean, onLoaded: () -> Unit, onEnded: () -> Unit, onError: () -> Unit) {
    val cache = LocalMediaCache.current ?: return
    val player = remember(url) {
        cache.newPlayer().apply {
            setMediaItem(MediaItem.fromUri(url))
            prepare()
        }
    }
    val loaded by rememberUpdatedState(onLoaded)
    val ended by rememberUpdatedState(onEnded)
    val error by rememberUpdatedState(onError)
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) loaded()
                if (state == Player.STATE_ENDED) ended()
            }

            override fun onPlayerError(e: PlaybackException) = error()
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }
    // Bez kontrolek: odtwarzanie steruje wyłącznie parametr play.
    LaunchedEffect(player, play) {
        if (play) {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.play()
        } else {
            player.pause()
            player.seekTo(0)
        }
    }
    AndroidView(
        factory = { TextureView(it).also(player::setVideoTextureView) },
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun StartButton(onClick: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Background.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
        TextButton(
            onClick = onClick,
            modifier = Modifier.clip(CircleShape).background(Gold).padding(horizontal = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(painterResource(R.drawable.ic_play), null, tint = Background, modifier = Modifier.size(22.dp))
                Text(stringResource(R.string.media_start), color = Background, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun MediaError(showSkip: Boolean, onRetry: () -> Unit, onSkip: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(16.dp)) {
        Text(
            stringResource(R.string.media_error),
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
            TextButton(onClick = onRetry) {
                Icon(painterResource(R.drawable.ic_refresh), null, tint = Gold, modifier = Modifier.size(18.dp))
                Text(stringResource(R.string.retry), color = Gold, modifier = Modifier.padding(start = 6.dp))
            }
            if (showSkip) {
                TextButton(onClick = onSkip) { Text(stringResource(R.string.media_skip), color = TextSecondary) }
            }
        }
    }
}

/** Złoty połysk w miejscu ładowanego medium (stała przestrzeń 16:9, bez skoków układu). */
@Composable
private fun Shimmer() {
    val x by rememberInfiniteTransition(label = "shimmer").animateFloat(
        initialValue = -1f,
        targetValue = 2f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmerX",
    )
    Box(
        Modifier.fillMaxSize().background(
            Brush.linearGradient(
                colors = listOf(SurfaceHigh, Gold.copy(alpha = 0.12f), SurfaceHigh),
                start = androidx.compose.ui.geometry.Offset(x * 800f, 0f),
                end = androidx.compose.ui.geometry.Offset(x * 800f + 400f, 400f),
            ),
        ),
    )
}
