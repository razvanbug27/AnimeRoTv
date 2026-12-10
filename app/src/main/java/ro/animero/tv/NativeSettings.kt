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
    val first = remember { FocusRequester() }
    val red = Color(0xFFFF4058)
    MaterialTheme(colorScheme = darkColorScheme(primary = red, background = Color(0xFF0B0B10))) {
        Row(Modifier.fillMaxSize().background(Color(0xFF0B0B10)).padding(24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.width(190.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("AnimeRoTV", color = red, fontSize = 24.sp, fontWeight = FontWeight.Black)
                Text("Setări", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text("Personalizează experiența Android TV", color = Color(0xFFB4B2C0), fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                Text("OK • Modifică\nBACK • Înapoi", color = Color(0xFFB4B2C0), fontSize = 12.sp)
                Button(onClick = onClose) { Text("Înapoi") }
            }
            LazyColumn(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(7.dp),
                contentPadding = PaddingValues(bottom = 16.dp)) {
                itemsIndexed(rows, key = { _, row -> row.action }) { index, row ->
                    if (index == 0 || rows[index - 1].section != row.section) {
                        Text(row.section.uppercase(), color = red, fontSize = 11.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 8.dp, bottom = 5.dp))
                    }
                    var focused by remember(row.action) { mutableStateOf(false) }
                    val shape = RoundedCornerShape(9.dp)
                    Row((if (index == 0) Modifier.focusRequester(first) else Modifier).fillMaxWidth().clip(shape)
                        .onFocusChanged { focused = it.isFocused }
                        .background(if (focused) Color(0xFF38222C) else Color(0xFF1B1B23))
                        .border(if (focused) 2.dp else 1.dp, if (focused) Color.White else Color(0xFF30303A), shape)
                        .clickable { onAction(row.action) }.padding(horizontal = 14.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(row.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(row.detail, color = Color(0xFFB4B2C0), fontSize = 11.sp)
                        }
                        Text(row.value, color = if (focused) Color.White else red, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("›", color = Color.White, fontSize = 20.sp)
                    }
                }
            }
        }
        LaunchedEffect(Unit) { runCatching { first.requestFocus() } }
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
                Text("Setări rapide", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Black)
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
