package ro.animero.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal data class TvFocusBookmark(val id: Int, val shelf: String)
internal data class TvSetting(val section: String, val title: String, val value: String, val detail: String, val action: String)

@Composable
internal fun NativeSettingsScreen(rows: List<TvSetting>, revision: Int, onClose: () -> Unit, onAction: (String) -> Unit) {
    BackHandler { onClose() }
    val sections = rows.map { it.section }.distinct()
    var selected by remember { mutableStateOf(sections.firstOrNull().orEmpty()) }
    val selectedSection = selected.takeIf { it in sections } ?: sections.firstOrNull().orEmpty()
    val visibleRows = rows.filter { it.section == selectedSection }
    val railFocus = remember(sections) { sections.associateWith { FocusRequester() } }
    val first = remember(selectedSection) { FocusRequester() }
    val red = Color(0xFFFF4058)
    val muted = Color(0xFFB7B4C0)
    val compact = LocalConfiguration.current.screenHeightDp < 420
    var openRows by remember { mutableIntStateOf(0) }
    MaterialTheme(colorScheme = darkColorScheme(primary = red, background = Color(0xFF0B0B10))) {
        Column(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF201016), Color(0xFF0B0B10), Color(0xFF101016)))).padding(if (compact) 14.dp else 24.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                androidx.compose.foundation.Image(painter = androidx.compose.ui.res.painterResource(R.drawable.animerotv_icon), contentDescription = null, modifier = Modifier.size(if (compact) 36.dp else 48.dp).clip(RoundedCornerShape(10.dp)))
                Column(Modifier.weight(1f)) {
                    Text("ANIMEROTV  /  NATIVE EXPERIENCE", color = red, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text("Setări 2.0", color = Color.White, fontSize = if (compact) 24.sp else 32.sp, fontWeight = FontWeight.Black)
                }
                Text("Android TV", color = muted, fontSize = 12.sp)
                Button(onClick = onClose) { Text("Închide") }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                LazyColumn(Modifier.width((LocalConfiguration.current.screenWidthDp * .28f).coerceIn(145f, 260f).dp).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    itemsIndexed(sections, key = { _, section -> section }) { index, section ->
                        var focused by remember(section) { mutableStateOf(false) }
                        val active = section == selectedSection
                        val shape = RoundedCornerShape(9.dp)
                        Row(Modifier.fillMaxWidth().focusRequester(railFocus.getValue(section))
                            .onPreviewKeyEvent { ev ->
                                val e = ev.nativeKeyEvent
                                if (e.action == android.view.KeyEvent.ACTION_DOWN && e.keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) {
                                    if (active) runCatching { first.requestFocus() }
                                    else { selected = section; openRows++ }
                                    true
                                } else false
                            }.clip(shape).onFocusChanged { focused = it.isFocused }
                            .background(if (focused) Color.White else if (active) Color(0xFF39202A) else Color(0xFF19191F))
                            .clickable { selected = section; openRows++ }.padding(horizontal = 10.dp, vertical = if (compact) 8.dp else 12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.width(3.dp).height(18.dp).background(if (active || focused) red else Color.Transparent, RoundedCornerShape(2.dp)))
                            Text(section, modifier = Modifier.weight(1f), color = if (focused) Color.Black else Color.White, fontSize = 13.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                            Text("›", color = if (focused) Color.Black else muted)
                        }
                    }
                }
                Column(Modifier.weight(1f).fillMaxHeight().background(Color(0xFF15151C), RoundedCornerShape(14.dp)).padding(if (compact) 10.dp else 16.dp)) {
                    Text(selectedSection, color = Color.White, fontSize = if (compact) 20.sp else 25.sp, fontWeight = FontWeight.Bold)
                    Text("Alege o opțiune pentru a modifica experiența aplicației.", color = muted, fontSize = 11.sp)
                    Spacer(Modifier.height(10.dp))
                    key(selectedSection) {
                        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 8.dp)) {
                            itemsIndexed(visibleRows, key = { _, row -> row.action }) { index, row ->
                                var focused by remember(row.action) { mutableStateOf(false) }
                                val shape = RoundedCornerShape(9.dp)
                                Row((if (index == 0) Modifier.focusRequester(first) else Modifier).fillMaxWidth()
                                    .onPreviewKeyEvent { ev ->
                                        val e = ev.nativeKeyEvent
                                        if (e.action == android.view.KeyEvent.ACTION_DOWN && e.keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT) {
                                            runCatching { railFocus[selectedSection]?.requestFocus() }; true
                                        } else false
                                    }.clip(shape).onFocusChanged { focused = it.isFocused }
                                    .background(if (focused) Color(0xFF462532) else Color(0xFF22222C))
                                    .border(if (focused) 2.dp else 1.dp, if (focused) Color.White else Color(0xFF30303A), shape)
                                    .clickable { onAction(row.action) }.padding(horizontal = 12.dp, vertical = if (compact) 8.dp else 11.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Column(Modifier.weight(1f)) {
                                        Text(row.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                        Text(row.detail, color = muted, fontSize = 11.sp)
                                    }
                                    Text(row.value, color = if (focused) Color.White else red, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text("›", color = muted, fontSize = 19.sp)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("▲ ▼  Navighează     OK / ►  Selectează categoria     ◄  Categorii     BACK  Închide", color = muted, fontSize = 11.sp)
        }
        LaunchedEffect(Unit) { withFrameNanos { }; runCatching { railFocus[selectedSection]?.requestFocus() } }
        LaunchedEffect(openRows) { if (openRows > 0) { withFrameNanos { }; runCatching { first.requestFocus() } } }
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun NativeQuickSettingsScreen(rows: List<TvSetting>, onClose: () -> Unit, onAction: (String) -> Unit) {
    BackHandler { onClose() }
    val first = remember { FocusRequester() }
    val red = Color(0xFFFF4058)
    MaterialTheme(colorScheme = darkColorScheme(primary = red, background = Color(0xFF121218))) {
        Box(Modifier.fillMaxSize().background(Color(0x77000000)).onPreviewKeyEvent {
            val e = it.nativeKeyEvent
            e.keyCode == android.view.KeyEvent.KEYCODE_DPAD_LEFT || e.keyCode == android.view.KeyEvent.KEYCODE_DPAD_RIGHT
        }) {
            Column(Modifier.align(Alignment.CenterEnd).width((LocalConfiguration.current.screenWidthDp * .43f).coerceIn(260f, 430f).dp)
                .fillMaxHeight().background(Brush.horizontalGradient(listOf(Color(0xEE15151D), Color(0xFA101017)))).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("ANIMEROTV  •  TV", color = red, fontSize = 11.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
                Text("Setări rapide 2.0", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Black)
                Text("BACK • Închide  |  OK • Modifică", color = Color(0xFFB4B2C0), fontSize = 11.sp)
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    itemsIndexed(rows, key = { _, row -> row.action }) { index, row ->
                        var focused by remember(row.action) { mutableStateOf(false) }
                        val shape = RoundedCornerShape(10.dp)
                        Row((if (index == 0) Modifier.focusRequester(first) else Modifier).fillMaxWidth()
                            .focusProperties { if (index == 0) up = FocusRequester.Cancel; if (index == rows.lastIndex) down = FocusRequester.Cancel }
                            .clip(shape).onFocusChanged { focused = it.isFocused }
                            .background(if (focused) Color(0xFF452632) else Color(0xFF22222C))
                            .border(if (focused) 2.dp else 1.dp, if (focused) Color.White else Color(0xFF363643), shape)
                            .clickable { onAction(row.action) }.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(row.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(row.detail, color = Color(0xFFB4B2C0), fontSize = 10.sp)
                            }
                            Text(row.value, color = if (focused) Color.White else red, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
    }
}
