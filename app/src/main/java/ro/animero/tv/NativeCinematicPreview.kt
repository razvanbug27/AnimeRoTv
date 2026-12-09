package ro.animero.tv

import android.content.Context
import android.net.Uri
import android.view.TextureView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.delay
import org.json.JSONObject

internal data class CinematicAsset(val video: String, val logo: String)

// Only explicitly curated, licensed HTTPS clips and artwork are accepted.
// No scraping, automatic extraction, or playback of third-party embedded URLs.
internal fun loadCinematicPreviewAssets(context: Context): Map<Int, CinematicAsset> = runCatching {
    val json = JSONObject(context.assets.open("cinematic-previews.json").bufferedReader().use { it.readText() })
    fun safeUrl(raw: String): String {
        val uri = Uri.parse(raw)
        return raw.takeIf { uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null } ?: ""
    }
    buildMap<Int, CinematicAsset> {
        val keys = json.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val id = key.toIntOrNull() ?: continue
            val row = json.optJSONObject(key) ?: continue
            put(id, CinematicAsset(safeUrl(row.optString("video")), safeUrl(row.optString("logo"))))
        }
    }
}.getOrDefault(emptyMap())

@Composable
internal fun CinematicMotionLayer(url: String, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var player by remember(url) { mutableStateOf<ExoPlayer?>(null) }
    var ready by remember(url) { mutableStateOf(false) }
    var expired by remember(url) { mutableStateOf(false) }
    DisposableEffect(context, url) {
        val p = runCatching {
            ExoPlayer.Builder(context.applicationContext).build().apply {
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
            }
        }.getOrNull()
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() { ready = true }
            override fun onPlayerError(error: PlaybackException) { ready = false; expired = true }
        }
        if (p != null) {
            p.addListener(listener)
            player = p
            runCatching {
                p.setMediaItem(MediaItem.fromUri(url))
                p.prepare()
                p.playWhenReady = true
            }.onFailure { expired = true }
        }
        onDispose {
            p?.removeListener(listener)
            p?.release()
        }
    }
    LaunchedEffect(url) {
        delay(20000L)
        expired = true
    }
    LaunchedEffect(expired) {
        if (expired) { ready = false; player?.stop() }
    }
    val activePlayer = player
    if (activePlayer != null && !expired) {
        Box(modifier.graphicsLayer { alpha = if (ready) 1f else 0f }) {
            AndroidView(
                factory = { ctx -> TextureView(ctx).apply {
                    isFocusable = false
                    isFocusableInTouchMode = false
                    activePlayer.setVideoTextureView(this)
                } },
                modifier = Modifier.fillMaxSize(),
                onRelease = { activePlayer.clearVideoTextureView(it) }
            )
        }
    }
}
