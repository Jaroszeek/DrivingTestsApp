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
import androidx.compose.material3.Text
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import pl.prawko.prestige.R
import pl.prawko.prestige.data.media.MediaCache
import pl.prawko.prestige.domain.model.MediaType
import pl.prawko.prestige.ui.theme.AppType
import pl.prawko.prestige.ui.theme.Palette
import pl.prawko.prestige.ui.theme.Shapes
import pl.prawko.prestige.ui.theme.Spacing

/** Dostarczane w MainActivity, żeby komponenty mogły używać wspólnej pamięci podręcznej mediów. */
val LocalMediaCache = staticCompositionLocalOf<MediaCache?> { null }

/**
 * Media pytania: 16:9, zaokrąglenie 20 dp.
 * Film nie startuje sam: odtwarza się, gdy [play] = true; [showStart] pokazuje limonkowy przycisk Start (tylko przy filmie).
 * Przed pierwszym odtworzeniem film jest zasłonięty, a po końcu zostaje na ostatniej klatce.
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
    var played by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url, play) { if (play) played = true }
    val ready by rememberUpdatedState(onReady)
    val ended by rememberUpdatedState(onEnded)
    val skip by rememberUpdatedState(onSkip)

    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f)
            .clip(Shapes.Medium)
            .background(Palette.Surface)
            .specularEdge(Shapes.Medium),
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
                if (loaded && type == MediaType.VIDEO) {
                    // Zasłona, żeby przed Start nie dało się podejrzeć sytuacji z filmu.
                    if (!played) Box(Modifier.fillMaxSize().background(Palette.Surface))
                    if (showStart) {
                        GlassButton(
                            stringResource(R.string.media_start),
                            onStart,
                            // Ponowny Start stoi w rogu, żeby nie zasłaniać ostatniej klatki.
                            if (played) Modifier.align(Alignment.BottomEnd).padding(Spacing.s) else Modifier,
                            icon = R.drawable.ic_play_arrow,
                        )
                    }
                }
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
    // Po końcu filmu zostaje ostatnia klatka; od początku dopiero przy ponownym Start (trasa bez licznika).
    LaunchedEffect(player, play) {
        if (play) {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.play()
        } else {
            player.pause()
        }
    }
    AndroidView(
        factory = { TextureView(it).also(player::setVideoTextureView) },
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun MediaError(showSkip: Boolean, onRetry: () -> Unit, onSkip: () -> Unit) {
    Column(
        Modifier.padding(Spacing.l),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Text(stringResource(R.string.media_error), style = AppType.bodySmall, color = Palette.TextSecondary, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            GlassButton(stringResource(R.string.retry), onRetry, style = GlassButtonStyle.Secondary, icon = R.drawable.ic_sync)
            if (showSkip) GlassButton(stringResource(R.string.media_skip), onSkip, style = GlassButtonStyle.Ghost)
        }
    }
}

/** Połysk w miejscu ładowanego medium (stała przestrzeń 16:9, bez skoków układu). */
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
                colors = listOf(Palette.Surface, Palette.SurfaceRaised, Palette.Surface),
                start = Offset(x * 800f, 0f),
                end = Offset(x * 800f + 400f, 400f),
            ),
        ),
    )
}
