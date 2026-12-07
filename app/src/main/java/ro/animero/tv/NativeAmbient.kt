package ro.animero.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun NativeAmbientScreen(onExit: () -> Unit) {
    BackHandler { onExit() }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var position by remember { mutableIntStateOf(0) }
    val clock = remember { SimpleDateFormat("HH:mm", Locale("ro", "RO")) }
    val date = remember { SimpleDateFormat("EEEE, d MMMM", Locale("ro", "RO")) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15000L)
            val previous = now
            now = System.currentTimeMillis()
            if (previous / 60000L != now / 60000L) position = (position + 1) % 4
        }
    }
    val alignments = listOf(Alignment.Center, Alignment.TopStart, Alignment.BottomEnd, Alignment.CenterEnd)
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(onClick = onExit)) {
        Image(painterResource(R.drawable.native_profile_night), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xC8000000), Color(0x9E000000), Color(0xD0000000)))))
        Column(Modifier.align(alignments[position]).padding(horizontal = 60.dp, vertical = 42.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text("ANIMEROTV  •  AMBIENT", color = Color(0xFFC87386), fontSize = 12.sp, letterSpacing = 2.sp)
            Text(clock.format(Date(now)), color = Color(0xFFD8CCD3), fontSize = 76.sp, fontWeight = FontWeight.Light)
            Text(date.format(Date(now)).replaceFirstChar { it.uppercase() }, color = Color(0xFFB6AAB1), fontSize = 17.sp)
        }
    }
}
