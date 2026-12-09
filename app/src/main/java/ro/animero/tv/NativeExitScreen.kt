package ro.animero.tv

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun NativeExitScreen(onStay: () -> Unit, onExit: () -> Unit) {
    val stay = remember { FocusRequester() }
    val exit = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { stay.requestFocus() }
    }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF100612))) {
        // Preserve the approved TV proportions while fitting 720p/1080p and safe margins.
        val scale = minOf(maxWidth.value / 960f, maxHeight.value / 540f).coerceAtLeast(.3f)
        ExitArtwork(Modifier.fillMaxSize())
        Image(painterResource(R.drawable.exit_brand), contentDescription = "AnimeRoTV",
            modifier = Modifier.offset(x = (70 * scale).dp, y = (25 * scale).dp)
                .width((350 * scale).dp).height((124 * scale).dp),
            contentScale = ContentScale.Fit)
        Column(
            Modifier.align(Alignment.TopStart).padding(start = (85 * scale).dp, top = (173 * scale).dp)
                .width((640 * scale).dp),
            verticalArrangement = Arrangement.spacedBy((14 * scale).dp)
        ) {
            Text("Ești sigur că vrei să\nieși din aplicație?", color = Color.White,
                fontSize = (50 * scale).sp, lineHeight = (57 * scale).sp,
                fontWeight = FontWeight.Black)
            Text("Poți continua oricând din AnimeRoTV.", color = Color(0xFFE7DDE6),
                fontSize = (22 * scale).sp, fontStyle = FontStyle.Italic)
            Spacer(Modifier.height((15 * scale).dp))
            Row(horizontalArrangement = Arrangement.spacedBy((20 * scale).dp)) {
                ExitButton("Rămâi", onStay, scale, Modifier.width((180 * scale).dp)
                    .focusRequester(stay).focusProperties { right = exit; left = stay; up = stay; down = stay })
                ExitButton("Ieși", onExit, scale, Modifier.width((150 * scale).dp)
                    .focusRequester(exit).focusProperties { left = stay; right = exit; up = exit; down = exit })
            }
        }
    }
}

@Composable
private fun ExitButton(label: String, onClick: () -> Unit, scale: Float, modifier: Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(percent = 50)
    Box(modifier.height((64 * scale).dp).onFocusChanged { focused = it.isFocused },
        contentAlignment = Alignment.Center) {
        if (focused) Canvas(Modifier.matchParentSize()) {
            drawRoundRect(brush = Brush.radialGradient(
                listOf(Color(0xFFFA0034).copy(alpha = .8f), Color.Transparent),
                center = center, radius = size.width * .65f),
                topLeft = Offset(-size.width * .09f, -size.height * .25f),
                size = androidx.compose.ui.geometry.Size(size.width * 1.18f, size.height * 1.5f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height))
        }
        Box(Modifier.fillMaxSize().clip(shape).background(
            if (focused) Brush.verticalGradient(listOf(Color(0xFFFF3148), Color(0xFFCE002A)))
            else Brush.verticalGradient(listOf(Color(0xFF3B2539), Color(0xFF231522))))
            .border((if (focused) 2.8f * scale else 1.5f * scale).dp,
                if (focused) Color.White else Color(0xFF745362), shape)
            .clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.Center) {
            Text(label, color = Color.White, fontSize = (27 * scale).sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ExitArtwork(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        fun p(x: Float, y: Float) = Offset(w * x, h * y)
        drawRect(Brush.linearGradient(listOf(Color(0xFF0B060E), Color(0xFF340719), Color(0xFF65051C)),
            start = p(0f, .35f), end = p(1f, .65f)))
        drawRect(Brush.radialGradient(listOf(Color(0xFFEF0035), Color.Transparent),
            center = p(.96f, .08f), radius = w * .63f))
        drawRect(Brush.radialGradient(listOf(Color(0xFF960C66), Color.Transparent),
            center = p(.76f, .98f), radius = w * .48f))
        val sweep = Path().apply {
            moveTo(w * .61f, h * .53f)
            cubicTo(w * .73f, h * .14f, w * .90f, -h * .02f, w * 1.10f, -h * .05f)
            lineTo(w * 1.10f, h * .58f)
            cubicTo(w * .96f, h * .65f, w * .83f, h * .76f, w * .66f, h * .83f)
            close()
        }
        drawPath(sweep, Brush.linearGradient(listOf(Color(0xFFFF103A), Color(0xFF9C0029)),
            start = p(.75f, .03f), end = p(1f, .65f)))
        val outer = Path().apply {
            moveTo(w * .74f, h * .24f)
            quadraticBezierTo(w * .76f, h * .16f, w * .81f, h * .22f)
            lineTo(w * .98f, h * .40f)
            quadraticBezierTo(w * 1.04f, h * .45f, w * .98f, h * .52f)
            lineTo(w * .68f, h * .74f)
            close()
        }
        drawPath(outer, Brush.linearGradient(listOf(Color(0xFF7F0020), Color(0xFFC10037)),
            start = p(.72f, .25f), end = p(1f, .65f)))
        val play = Path().apply {
            moveTo(w * .78f, h * .33f)
            quadraticBezierTo(w * .785f, h * .305f, w * .80f, h * .325f)
            lineTo(w * .90f, h * .43f)
            quadraticBezierTo(w * .935f, h * .46f, w * .90f, h * .49f)
            lineTo(w * .77f, h * .60f)
            quadraticBezierTo(w * .746f, h * .62f, w * .754f, h * .55f)
            close()
        }
        drawPath(play, Brush.linearGradient(listOf(Color(0xFFFF3C65), Color(0xFFE9002C), Color(0xFF970019)),
            start = p(.77f, .31f), end = p(.92f, .57f)))
        val ribbon = Path().apply {
            moveTo(w * .44f, h * 1.05f)
            cubicTo(w * .64f, h * .88f, w * .83f, h * .77f, w * 1.10f, h * .49f)
            lineTo(w * 1.10f, h * 1.10f)
            close()
        }
        drawPath(ribbon, Brush.linearGradient(listOf(Color(0xFF720A5D), Color(0xFFF00745), Color(0xFF87051C)),
            start = p(.49f, 1f), end = p(1f, .58f)))
        val clouds = Path().apply {
            moveTo(w * .61f, h * .99f)
            cubicTo(w * .68f, h * .83f, w * .73f, h * .82f, w * .76f, h * .88f)
            cubicTo(w * .78f, h * .73f, w * .85f, h * .72f, w * .89f, h * .79f)
            cubicTo(w * .91f, h * .61f, w * .99f, h * .58f, w * 1.07f, h * .69f)
            lineTo(w * 1.07f, h)
            cubicTo(w * .98f, h * .89f, w * .95f, h * .78f, w * .98f, h * .73f)
            cubicTo(w * .91f, h * .69f, w * .89f, h * .82f, w * .92f, h * .88f)
            cubicTo(w * .84f, h * .78f, w * .79f, h * .84f, w * .82f, h * .92f)
            cubicTo(w * .73f, h * .86f, w * .66f, h * .91f, w * .61f, h * .99f)
            close()
        }
        drawPath(clouds, Brush.linearGradient(listOf(Color(0xFFFF0D59), Color(0xFF96001F)),
            start = p(.79f, .70f), end = p(1f, 1f)))
        // Readability scrim across the left-side copy, leaving right artwork intact.
        drawRect(Brush.horizontalGradient(0f to Color(0xFF0C050E).copy(alpha = .36f),
            .50f to Color(0xFF1E0716).copy(alpha = .18f), .72f to Color.Transparent))
    }
}
