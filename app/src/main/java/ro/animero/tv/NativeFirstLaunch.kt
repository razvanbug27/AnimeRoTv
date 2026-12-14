package ro.animero.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun NativeFirstLaunchScreen(initialMode: String, onFinish: (String?) -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var mode by rememberSaveable { mutableStateOf(initialMode) }
    val nextFocus = remember { FocusRequester() }
    var nextFocused by remember { mutableStateOf(false) }
    val red = Color(0xFFFF4058)
    val muted = Color(0xFFB7B4C0)
    val titles = listOf("Bun venit în AnimeRoTV", "Telecomanda ta, controlul tău", "Alege cum rulează aplicația", "Totul este pregătit")
    val compact = LocalConfiguration.current.screenHeightDp < 420
    BackHandler { if (page > 0) page-- else onFinish(null) }
    MaterialTheme(colorScheme = darkColorScheme(primary = red, background = Color(0xFF0B0B10))) {
        Column(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xFF0B0B10), Color(0xFF291019), Color(0xFF100D14))))
            .padding(horizontal = if (compact) 22.dp else 38.dp, vertical = if (compact) 15.dp else 24.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Image(painterResource(R.drawable.animerotv_icon), null, Modifier.size(if (compact) 38.dp else 48.dp).clip(RoundedCornerShape(10.dp)))
                Column(Modifier.weight(1f)) {
                    Text("AnimeRoTV", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Black)
                    Text("NATIVE EXPERIENCE  /  ANDROID TV", color = red, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                }
                Text("${page + 1} / 4", color = muted, fontSize = 15.sp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                repeat(4) { i -> Box(Modifier.weight(1f).height(4.dp).background(if (i <= page) red else Color(0xFF42313A), RoundedCornerShape(4.dp))) }
            }
            Row(Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Column(Modifier.weight(1.05f), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text(listOf("01  /  DESCOPERĂ", "02  /  NAVIGHEAZĂ", "03  /  PROJECT FLUID", "04  /  GATA DE VIZIONARE")[page], color = red, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(titles[page], color = Color.White, fontSize = if (compact) 26.sp else 38.sp, fontWeight = FontWeight.Black, lineHeight = if (compact) 30.sp else 43.sp)
                    Text(listOf("O experiență creată pentru ecranul mare. Descoperă catalogul și continuă anime-urile preferate.", "Folosește săgețile pentru navigare, OK pentru selectare și BACK pentru revenire. MENU deschide setările rapide, dacă telecomanda trimite această comandă.", "Alege un echilibru între animații și performanță. Poți schimba oricând modul din Setări 2.0.", "Profilurile, istoricul și preferințele existente rămân intacte. Găsești acest ghid din nou în Setări 2.0.")[page], color = muted, fontSize = if (compact) 13.sp else 16.sp, lineHeight = if (compact) 18.sp else 22.sp)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    when (page) {
                        0 -> { GuideTile("01", "Catalog", "Anime, filme și seriale"); GuideTile("02", "Profiluri", "Experiență personală"); GuideTile("03", "Setări 2.0", "Controlul aplicației") }
                        1 -> { GuideTile("▲ ▼ ◄ ►", "Navigare", "Mută selecția"); GuideTile("OK", "Selectare", "Deschide opțiunea evidențiată"); GuideTile("BACK", "Înapoi", "Revino la ecranul anterior") }
                        2 -> {
                            listOf("Adaptiv" to "Recomandat • adaptare automată", "Performanță" to "Mai puține efecte vizuale", "Ultra Smooth" to "Tranziții discrete").forEach { (name, detail) ->
                                GuideChoice(name, detail, name == mode) { mode = name }
                            }
                        }
                        3 -> { GuideTile("✓", "Mod selectat", mode); GuideTile("✓", "Setări", "Disponibile din meniul aplicației"); GuideTile("✓", "Profiluri", "Datele tale rămân pe dispozitiv") }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TextButton(onClick = { onFinish(null) }) { Text("Sari peste ghid", color = muted) }
                Spacer(Modifier.weight(1f))
                if (page > 0) OutlinedButton(onClick = { page-- }) { Text("Înapoi", color = Color.White) }
                Button(onClick = { if (page < 3) page++ else onFinish(mode) }, modifier = Modifier.focusRequester(nextFocus).onFocusChanged { nextFocused = it.isFocused }.border(if (nextFocused) 2.dp else 0.dp, if (nextFocused) Color.White else Color.Transparent, RoundedCornerShape(24.dp)), colors = ButtonDefaults.buttonColors(containerColor = if (nextFocused) Color.White else red, contentColor = if (nextFocused) Color(0xFF201016) else Color.White)) {
                    Text(if (page == 3) "Intră în AnimeRoTV" else "Continuă  ›", fontWeight = FontWeight.Bold)
                }
            }
        }
        LaunchedEffect(page) { withFrameNanos { }; runCatching { nextFocus.requestFocus() } }
    }
}

@Composable
private fun GuideTile(mark: String, title: String, detail: String) {
    Row(Modifier.fillMaxWidth().background(Color(0xFF211C25), RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(mark, color = Color(0xFFFF4058), fontSize = 13.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(70.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = Color(0xFFB7B4C0), fontSize = 11.sp)
        }
    }
}

@Composable
private fun GuideChoice(name: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    Row(Modifier.fillMaxWidth().clip(shape).onFocusChanged { focused = it.isFocused }
        .background(if (focused) Color(0xFF4A2532) else Color(0xFF211C25))
        .border(if (focused || selected) 2.dp else 1.dp, if (focused) Color.White else if (selected) Color(0xFFFF4058) else Color(0xFF39313D), shape)
        .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(detail, color = Color(0xFFB7B4C0), fontSize = 11.sp)
        }
        Text(if (selected) "●" else "○", color = Color(0xFFFF4058))
    }
}
