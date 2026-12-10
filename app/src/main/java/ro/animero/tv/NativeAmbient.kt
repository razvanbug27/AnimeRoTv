package ro.animero.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.sin

private data class AmbientPalette(val name: String, val sky: Color, val horizon: Color, val moon: Color, val far: Color, val near: Color, val petal: Color)
internal val ambientThemes = listOf("Automat", "Sakura", "Vară", "Toamnă", "Iarnă", "Noapte", "Fuji", "Amurg")
private fun paletteFor(theme: String): AmbientPalette {
    val selected = if (theme == "Automat") when (Calendar.getInstance().get(Calendar.MONTH)) {
        2, 3, 4 -> "Sakura"; 5, 6, 7 -> "Vară"; 8, 9, 10 -> "Toamnă"; else -> "Iarnă"
    } else theme
    return when (selected) {
        "Sakura" -> AmbientPalette("SAKURA", Color(0xFF21142F), Color(0xFFB26986), Color(0xFFF9C2BB), Color(0xFF49334D), Color(0xFF261C32), Color(0xFFF8A6C8))
        "Vară" -> AmbientPalette("VARĂ", Color(0xFF122C40), Color(0xFF5C9683), Color(0xFFFFD6A0), Color(0xFF284E52), Color(0xFF102F32), Color(0xFFDFD69C))
        "Toamnă" -> AmbientPalette("TOAMNĂ", Color(0xFF291B32), Color(0xFFB66D49), Color(0xFFFFD099), Color(0xFF654039), Color(0xFF30202C), Color(0xFFF59C57))
        "Iarnă" -> AmbientPalette("IARNĂ", Color(0xFF101D35), Color(0xFF526D91), Color(0xFFDFEBFF), Color(0xFF344A6A), Color(0xFF192B44), Color(0xFFEAF4FF))
        "Fuji" -> AmbientPalette("FUJI", Color(0xFF152A47), Color(0xFF8A96B5), Color(0xFFE9E5F4), Color(0xFF3D4F6F), Color(0xFF17283E), Color(0xFFB7C7E4))
        "Amurg" -> AmbientPalette("AMURG", Color(0xFF281831), Color(0xFFB86A56), Color(0xFFFFC58B), Color(0xFF5E3B53), Color(0xFF241C36), Color(0xFFE9A482))
        else -> AmbientPalette("NOAPTE", Color(0xFF10101E), Color(0xFF44344F), Color(0xFFE0BBD0), Color(0xFF362C45), Color(0xFF1B1A2B), Color(0xFFC9BCD9))
    }
}
@Composable
internal fun NativeAmbientScreen(theme: String, sound: Boolean, showClock: Boolean = true, motion: Boolean = true, onExit: () -> Unit) {
    BackHandler { onExit() }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var position by remember { mutableIntStateOf((now / 60000L % 4).toInt()) }
    val phase = remember { mutableStateOf(0f) }
    val palette = remember(theme, now / 3600000L) { paletteFor(theme) }
    val clock = remember { SimpleDateFormat("HH:mm", Locale("ro", "RO")) }
    val date = remember { SimpleDateFormat("EEEE, d MMMM", Locale("ro", "RO")) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            val previous = now
            now = System.currentTimeMillis()
            if (previous / 60000L != now / 60000L) position = (position + 1) % 4
        }
    }
    LaunchedEffect(motion) {
        if (!motion) { phase.value = 0f; return@LaunchedEffect }
        val start = android.os.SystemClock.elapsedRealtime()
        while (true) {
            phase.value = ((android.os.SystemClock.elapsedRealtime() - start) % 600000L) / 1000f
            delay(100L)
        }
    }
    AmbientAudio(sound)
    val alignments = listOf(Alignment.Center, Alignment.TopStart, Alignment.BottomEnd, Alignment.CenterEnd)
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onExit)) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val h = size.height; val t = phase.value
            drawRect(Brush.verticalGradient(listOf(palette.sky, palette.horizon, palette.near)))
            val sun = Offset(w * .77f, h * .26f)
            drawCircle(Brush.radialGradient(listOf(palette.moon.copy(alpha = .32f), Color.Transparent), sun, h * .31f), h * .31f, sun)
            drawCircle(palette.moon.copy(alpha = .85f), h * .079f, sun)
            for (layer in 0..2) {
                val y = h * (.52f + layer * .13f)
                val p = Path().apply {
                    moveTo(0f, h); lineTo(0f, y)
                    for (i in 0..18) {
                        val x = i / 18f * w
                        val bump = sin(i * 1.39f + layer * 2.3f) * .10f + sin(i * .49f + layer) * .09f
                        lineTo(x, y + h * bump)
                    }
                    lineTo(w, h); close()
                }
                drawPath(p, if (layer == 0) palette.far else if (layer == 1) palette.near else Color(0xFF101623))
            }
            if (theme == "Fuji" || theme == "Amurg") {
                val mountain = Path().apply {
                    moveTo(w * .25f, h * .75f); lineTo(w * .59f, h * .24f); lineTo(w * .94f, h * .75f); close()
                }
                drawPath(mountain, palette.far)
                val snow = Path().apply {
                    moveTo(w * .59f, h * .24f); lineTo(w * .70f, h * .41f); lineTo(w * .64f, h * .39f)
                    lineTo(w * .59f, h * .43f); lineTo(w * .55f, h * .38f); lineTo(w * .49f, h * .40f); close()
                }
                drawPath(snow, palette.moon.copy(alpha = .8f))
            }
            // Distant Japanese pagoda silhouette, layered roofs and lantern glow.
            val px = w * .18f; val py = h * .81f; val unit = h * .072f
            for (i in 0..3) {
                val baseY = py - i * unit * .78f
                val half = unit * (1.18f - .17f * i)
                drawRect(Color(0xFF15131B), Offset(px - half * .49f, baseY - unit * .64f), androidx.compose.ui.geometry.Size(half * .98f, unit * .68f))
                val roof = Path().apply { moveTo(px-half*1.35f,baseY-unit*.55f); quadraticBezierTo(px-half*.50f,baseY-unit*.51f,px,baseY-unit*.93f); quadraticBezierTo(px+half*.5f,baseY-unit*.51f,px+half*1.35f,baseY-unit*.55f); lineTo(px+half,baseY-unit*.38f); lineTo(px-half,baseY-unit*.38f); close() }
                drawPath(roof, Color(0xFF100F19))
                drawCircle(palette.moon.copy(alpha=.45f), unit*.065f, Offset(px,baseY-unit*.17f))
            }
            for (i in 0..40) {
                val x = (((i * .618034f + t * (.009f + (i % 5) * .0014f)) % 1f + 1f) % 1f) * w
                val y = ((i * .413f + t * (.013f + (i % 4) * .002f)) % 1f) * h
                val r = h * (.0015f + (i % 4) * .0013f)
                val drift = sin(t * .6f + i) * h * .014f
                drawCircle(palette.petal.copy(alpha = .19f + (i % 5) * .09f), r, Offset(x + drift, y))
            }
            drawRect(Brush.verticalGradient(listOf(Color(0x56000000), Color(0x36000000), Color(0x85000000))))
        }
        if (showClock) Column(Modifier.align(alignments[position]).padding(horizontal = 52.dp, vertical = 34.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text("ANIMEROTV  •  AMBIENT 2.0  /  " + palette.name, color = palette.petal.copy(alpha=.85f), fontSize = 12.sp, letterSpacing = 1.6.sp)
            Text(clock.format(Date(now)), color = Color(0xFFD8CCD3), fontSize = 70.sp, fontWeight = FontWeight.Light)
            Text(date.format(Date(now)).replaceFirstChar { it.uppercase() }, color = Color(0xFFB6AAB1), fontSize = 17.sp)
            Text("Apasă orice tastă pentru a reveni", color = Color(0xFFA8A2AE), fontSize = 10.sp)
        }
    }
}
@Suppress("DEPRECATION")
@Composable
private fun AmbientAudio(enabled: Boolean) {
    val context = LocalContext.current
    DisposableEffect(enabled, context) {
        val manager = context.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
        var track: android.media.AudioTrack? = null
        val listener = android.media.AudioManager.OnAudioFocusChangeListener { change ->
            if (change < 0) runCatching { track?.pause() }
            else if (change == android.media.AudioManager.AUDIOFOCUS_GAIN && enabled) runCatching { track?.play() }
        }
        var focus = false
        if (enabled) runCatching {
            focus = manager.requestAudioFocus(listener, android.media.AudioManager.STREAM_MUSIC, android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK) == android.media.AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            if (focus) {
                val rate = 22050; val count = rate * 8
                val random = java.util.Random(37L); var noise = 0.0
                val pcm = ShortArray(count) { i ->
                    val t = i.toDouble() / rate
                    noise = .985 * noise + .015 * (random.nextDouble() * 2 - 1)
                    val edge = minOf(1.0, t * 2.0, (8.0 - t) * 2.0)
                    val breeze = noise * 2400.0 * (.6 + .4 * sin(t * Math.PI / 4))
                    val tone = (sin(t * Math.PI * 2 * 110) * 65 + sin(t * Math.PI * 2 * 164.875) * 35) * (.5 + .5 * sin(t * Math.PI / 4))
                    ((breeze + tone) * edge).toInt().coerceIn(-32768,32767).toShort()
                }
                val audio = android.media.AudioTrack.Builder().setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(android.media.AudioFormat.Builder().setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT).setSampleRate(rate).setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(android.media.AudioTrack.MODE_STATIC).setBufferSizeInBytes(count * 2).build()
                track = audio
                if (audio.state != android.media.AudioTrack.STATE_UNINITIALIZED && audio.write(pcm,0,count) == count && audio.state == android.media.AudioTrack.STATE_INITIALIZED) {
                    audio.setLoopPoints(0,count,-1); audio.setVolume(.35f); audio.play()
                }
            }
        }
        onDispose {
            runCatching { track?.stop() }; runCatching { track?.release() }
            if (focus) runCatching { manager.abandonAudioFocus(listener) }
        }
    }
}
