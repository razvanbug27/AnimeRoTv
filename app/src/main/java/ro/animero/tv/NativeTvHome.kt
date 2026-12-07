package ro.animero.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import coil.request.ImageRequest
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import org.json.JSONObject

internal data class NativeTitle(
    val id: Int, val title: String, val year: Int, val movie: Boolean, val episodes: Int,
    val description: String, val genres: String, val poster: String, val banner: String,
    val favorite: Boolean, val available: Int, val age: Int, val season: Int, val episode: Int, val progress: Float
)
internal data class NativeCatalogSnapshot(
    val profile: String = "", val name: String = "", val kids: Boolean = false,
    val items: List<NativeTitle> = emptyList(), val history: List<Int> = emptyList()
) {
    companion object {
        fun parse(json: JSONObject): NativeCatalogSnapshot {
            val array = json.getJSONArray("items")
            val items = (0 until array.length()).mapNotNull { i ->
                val a = array.optJSONObject(i) ?: return@mapNotNull null
                val id = a.optInt("id")
                if (id <= 0) return@mapNotNull null
                fun art(key: String) = a.optString(key).takeIf { it.startsWith("https://") } ?: ""
                NativeTitle(id, a.optString("title", "Anime"), a.optInt("year"), a.optBoolean("movie"),
                    a.optInt("episodes"), a.optString("description"), a.optString("genres"),
                    art("poster"), art("banner"), a.optBoolean("favorite"), a.optInt("available", -1),
                    a.optInt("age"), a.optInt("season"), a.optInt("episode"),
                    a.optDouble("progress", 0.0).coerceIn(0.0, 1.0).toFloat())
            }
            val h = json.optJSONArray("history")
            val history = if (h == null) emptyList() else (0 until h.length()).map { h.optInt(it) }
            return NativeCatalogSnapshot(json.optString("profile"), json.optString("name", "Profil"),
                json.optBoolean("kids"), items, history)
        }
    }
}

private val TvRed = Color(0xFFFF4058)
private val TvBlack = Color(0xFF0B0B0F)
private val TvPanel = Color(0xFF202027)
private val TvMuted = Color(0xFFA9A9B4)

@Composable
internal fun NativeTvHome(
    data: NativeCatalogSnapshot, page: String, query: String,
    onPage: (String) -> Unit, onQuery: (String) -> Unit,
    onOpen: (NativeTitle, Boolean, String) -> Unit, onProfile: () -> Unit,
    restoreFocus: TvFocusBookmark?, focusRevision: Int, fastScroll: Boolean,
    onSettings: () -> Unit, onClassic: () -> Unit, onVoice: () -> Unit
) {
    val continueItems = remember(data) { data.history.mapNotNull { id -> data.items.firstOrNull { it.id == id } } }
    val favorites = remember(data) { data.items.filter { it.favorite } }
    val selected = remember(data, page, query) {
        when (page) {
            "Seriale" -> data.items.filter { !it.movie }
            "Filme" -> data.items.filter { it.movie }
            "Lista mea" -> favorites
            "Continuă" -> continueItems
            "Caută" -> data.items.filter { query.isBlank() || (it.title + " " + it.genres).contains(query.trim(), ignoreCase = true) }
            else -> data.items
        }
    }
    var featured by remember(data.profile) { mutableStateOf<Int?>(null) }
    var pendingFeature by remember(data.profile) { mutableStateOf<Int?>(null) }
    LaunchedEffect(pendingFeature) { if (pendingFeature != null) { delay(300); featured = pendingFeature } }
    val hero = data.items.firstOrNull { it.id == featured } ?: data.items.firstOrNull()
    val first = remember { FocusRequester() }
    val heroFocus = remember { FocusRequester() }
    val targetFocus = remember { FocusRequester() }
    val homeShelves = remember(data, continueItems, favorites) {
        listOf(
            Triple("Continuă vizionarea", continueItems, true),
            Triple("Descoperă anime", data.items.take(18), false),
            Triple("Lista mea", favorites, false),
            Triple("Filme anime", data.items.filter { it.movie }, false),
            Triple("Seriale anime", data.items.filter { !it.movie }, false)
        ).filter { it.second.isNotEmpty() }
    }
    MaterialTheme(colorScheme = darkColorScheme(primary = TvRed, background = TvBlack, surface = TvPanel)) {
        Row(Modifier.fillMaxSize().background(TvBlack).padding(horizontal = 24.dp, vertical = 16.dp)) {
            Column(Modifier.width(150.dp).fillMaxHeight().padding(end = 14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("AnimeRoTV", color = TvRed, fontSize = 23.sp, fontWeight = FontWeight.Black)
                Text("NATIVE  ·  BETA", color = TvMuted, fontSize = 10.sp, letterSpacing = 1.sp)
                Spacer(Modifier.height(12.dp))
                NativeRail("Profil: " + data.name + if (data.kids) " • Kids" else "", false, onProfile)
                val pages = listOf("Acasă", "Caută", "Catalog", "Seriale", "Filme", "Continuă", "Lista mea")
                pages.forEachIndexed { index, label ->
                    NativeRail(label, page == label, { onPage(label) }, if (index == 0) Modifier.focusRequester(first) else Modifier)
                }
                Spacer(Modifier.weight(1f))
                NativeRail("Setări", false, onSettings)
                NativeRail("Interfață clasică", false, onClassic)
            }
            Spacer(Modifier.width(12.dp))
            key(page, data.profile) {
                val listState = rememberLazyListState()
                val scope = rememberCoroutineScope()
                val groups = remember(selected) { selected.chunked(4) }
                val rowFocus = remember(groups.size) { List(groups.size) { FocusRequester() } }
                var currentRow by remember { mutableIntStateOf(-1) }
                var jumping by remember { mutableStateOf(false) }
                val headerCount = if (page == "Caută") 3 else 2
                LaunchedEffect(focusRevision, page, data.profile) {
                    if (restoreFocus == null) { runCatching { first.requestFocus() }; return@LaunchedEffect }
                    if (page == "Acasă") {
                        if (restoreFocus.shelf == "hero") {
                            featured = restoreFocus.id
                            listState.scrollToItem(0)
                            withFrameNanos { }
                            runCatching { heroFocus.requestFocus() }
                        } else {
                            val row = homeShelves.indexOfFirst { it.first == restoreFocus.shelf && it.second.any { a -> a.id == restoreFocus.id } }
                            if (row >= 0) listState.scrollToItem(row + 1)
                            else runCatching { first.requestFocus() }
                        }
                    } else {
                        val index = selected.indexOfFirst { it.id == restoreFocus.id }
                        if (index >= 0) {
                            listState.scrollToItem(index / 4 + headerCount)
                            repeat(3) { withFrameNanos { } }
                            runCatching { targetFocus.requestFocus() }
                        } else runCatching { first.requestFocus() }
                    }
                }
                LazyColumn(Modifier.weight(1f).fillMaxHeight().onPreviewKeyEvent { event ->
                    val e = event.nativeKeyEvent
                    if (!fastScroll || page == "Acasă" || groups.isEmpty() || e.action != android.view.KeyEvent.ACTION_DOWN) false
                    else {
                        val direction = when (e.keyCode) {
                            android.view.KeyEvent.KEYCODE_PAGE_DOWN -> 1
                            android.view.KeyEvent.KEYCODE_PAGE_UP -> -1
                            android.view.KeyEvent.KEYCODE_DPAD_DOWN -> if (currentRow >= 0 && e.repeatCount >= 5) 1 else 0
                            android.view.KeyEvent.KEYCODE_DPAD_UP -> if (currentRow >= 0 && e.repeatCount >= 5) -1 else 0
                            else -> 0
                        }
                        if (direction == 0) false else {
                            if (!jumping && (e.repeatCount < 5 || e.repeatCount % 3 == 2)) {
                                val target = (currentRow.coerceAtLeast(0) + direction * 3).coerceIn(0, groups.lastIndex)
                                if (target != currentRow) scope.launch {
                                    jumping = true
                                    try { listState.scrollToItem(target + headerCount); withFrameNanos { }; runCatching { rowFocus[target].requestFocus() } }
                                    finally { jumping = false }
                                }
                            }
                            true
                        }
                    }
                }, state = listState, verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 20.dp)) {
                    if (page == "Acasă" && hero != null) {
                        item(key = "hero") { NativeHero(hero, { onOpen(hero, false, "hero") }, heroFocus) }
                        items(homeShelves, key = { it.first }) { shelf ->
                            NativeShelf(shelf.first, shelf.second, shelf.third, { pendingFeature = it.id },
                                { title, resume -> onOpen(title, resume, shelf.first) },
                                restoreFocus?.takeIf { it.shelf == shelf.first }?.id, focusRevision)
                        }
                    } else {
                        item { Text(page, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 29.sp) }
                        if (page == "Caută") item {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(value = query, onValueChange = onQuery, singleLine = true,
                                    label = { Text("Titlu sau gen") }, modifier = Modifier.weight(1f))
                                Button(onClick = onVoice) { Text("Caută vocal") }
                            }
                        }
                        item { Text(selected.size.toString() + " titluri", color = TvMuted, fontSize = 13.sp) }
                        if (selected.isEmpty()) item { Text("Nu sunt titluri în această secțiune.", color = TvMuted) }
                        itemsIndexed(groups, key = { _, group -> group.first().id }) { row, group ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                group.forEachIndexed { column, a ->
                                    var mod = Modifier.weight(1f)
                                    if (column == 0) mod = mod.focusRequester(rowFocus[row])
                                    if (restoreFocus?.id == a.id) mod = mod.focusRequester(targetFocus)
                                    NativeTile(a, page == "Continuă", { currentRow = row }, { onOpen(a, page == "Continuă", "grid") }, mod)
                                }
                                repeat(4 - group.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NativeRail(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focus by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Box(modifier.fillMaxWidth().height(34.dp).clip(shape)
        .onFocusChanged { focus = it.isFocused }
        .background(if (focus) Color.White else if (selected) Color(0xFF392027) else Color.Transparent)
        .clickable(onClick = onClick).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp,
            color = if (focus) Color.Black else if (selected) TvRed else Color.White, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun NativeHero(a: NativeTitle, open: () -> Unit, focus: FocusRequester) {
    Box(Modifier.fillMaxWidth().height(184.dp).clip(RoundedCornerShape(14.dp)).background(TvPanel)) {
        if (a.banner.isNotBlank()) AsyncImage(model = a.banner, contentDescription = null,
            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xF20B0B0F), Color(0xC70B0B0F), Color.Transparent))))
        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(.65f).padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("ANIMEROTV  •  RECOMANDAT", color = TvRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text(a.title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(listOf(a.year.takeIf { it > 0 }?.toString() ?: "", if (a.movie) "Film" else "Serial", a.genres).filter { it.isNotBlank() }.joinToString("  •  "),
                color = TvMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(a.description, color = Color(0xFFDDDDDF), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            NativeAction("▶  Deschide anime", open, Modifier.focusRequester(focus))
        }
    }
}

@Composable
private fun NativeAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    Box(modifier.clip(RoundedCornerShape(7.dp)).onFocusChanged { focused = it.isFocused }
        .background(if (focused) Color.White else TvRed).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(label, color = if (focused) Color.Black else Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
    }
}

@Composable
private fun NativeShelf(label: String, titles: List<NativeTitle>, resume: Boolean, onFocus: (NativeTitle) -> Unit,
    onOpen: (NativeTitle, Boolean) -> Unit, restoreId: Int?, revision: Int) {
    if (titles.isEmpty()) return
    val state = rememberLazyListState()
    val focus = remember { FocusRequester() }
    LaunchedEffect(revision, restoreId) {
        val index = titles.indexOfFirst { it.id == restoreId }
        if (index >= 0) {
            state.scrollToItem(index)
            repeat(3) { withFrameNanos { } }
            runCatching { focus.requestFocus() }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(3.dp)) {
            items(titles, key = { it.id }) { a ->
                NativeTile(a, resume, { onFocus(a) }, { onOpen(a, resume) },
                    if (a.id == restoreId) Modifier.width(166.dp).focusRequester(focus) else Modifier.width(166.dp))
            }
        }
    }
}

@Composable
private fun NativeTile(a: NativeTitle, resume: Boolean, onFocus: () -> Unit, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember(a.id) { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    val context = LocalContext.current
    val image = remember(a.banner, a.poster, context) { ImageRequest.Builder(context).data(a.banner.ifBlank { a.poster }).size(480, 270).crossfade(false).build() }
    Column(modifier.clip(shape).onFocusChanged { focused = it.isFocused; if (focused) onFocus() }
        .border(if (focused) 2.dp else 1.dp, if (focused) Color.White else Color(0xFF33333B), shape)
        .background(if (focused) Color(0xFF35353D) else TvPanel).clickable(onClick = onOpen).padding(4.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(5.dp)).background(Color(0xFF35202B))) {
            Text(a.title.take(2).uppercase(), modifier = Modifier.align(Alignment.Center), fontWeight = FontWeight.Black, fontSize = 28.sp, color = TvMuted)
            if (a.banner.isNotBlank() || a.poster.isNotBlank()) AsyncImage(model = image, contentDescription = null,
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            if (a.favorite) Text("♥", color = TvRed, modifier = Modifier.align(Alignment.TopEnd).background(TvBlack).padding(4.dp))
            if (resume && a.progress > 0f) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp).background(Color.DarkGray)) {
                Box(Modifier.fillMaxWidth(a.progress).fillMaxHeight().background(TvRed))
            }
        }
        Text(a.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 5.dp, start = 3.dp, end = 3.dp))
        Text(if (resume) "S" + a.season + " • Ep. " + a.episode else if (a.movie) "Film" else if (a.available >= 0) a.available.toString() + " ep. cu sursă" else "Serial anime",
            color = TvMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 3.dp, bottom = 3.dp))
    }
}
