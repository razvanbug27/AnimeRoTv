package ro.animero.tv

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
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
import androidx.compose.ui.graphics.graphicsLayer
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
private val TvBlack = Color(0xFF101012)
private val TvPanel = Color(0xFF19191C)
private val TvMuted = Color(0xFFA9A9B4)

@Composable
internal fun NativeTvHome(
    data: NativeCatalogSnapshot, page: String, query: String,
    onPage: (String) -> Unit, onQuery: (String) -> Unit,
    onOpen: (NativeTitle, Boolean, String) -> Unit, onProfile: () -> Unit,
    restoreFocus: TvFocusBookmark?, focusRevision: Int, fastScroll: Boolean, cinematicTransitions: Boolean,
    onRemove: (NativeTitle, Boolean) -> Unit,
    onSettings: () -> Unit, onClassic: () -> Unit, onVoice: () -> Unit,
    previewEnabled: Boolean = true, previewActive: Boolean = true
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
    var pendingFeature by remember(data.profile, page) { mutableStateOf<Pair<Int, Int>?>(null) }
    var heroFocused by remember(data.profile, page) { mutableStateOf(false) }
    val previewCandidate = pendingFeature
    var previewReady by remember(data.profile, page, previewCandidate, heroFocused, previewActive, previewEnabled) { mutableStateOf(false) }
    LaunchedEffect(previewCandidate, heroFocused, previewActive, previewEnabled) {
        previewReady = false
        if (page == "Acasă" && previewActive && (previewCandidate != null || heroFocused)) {
            delay(if (previewEnabled) 1000L else 300L)
            if (previewCandidate != null) featured = previewCandidate.second
            previewReady = previewEnabled
        }
    }
    val hero = data.items.firstOrNull { it.id == featured } ?: data.items.firstOrNull()
    val previewSession = previewActive && previewEnabled && previewReady &&
        (heroFocused || (previewCandidate != null && previewCandidate.second == hero?.id))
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
        Row(Modifier.fillMaxSize().background(TvBlack).padding(horizontal = 20.dp, vertical = 12.dp)) {
            Column(Modifier.width(146.dp).fillMaxHeight().padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Image(painterResource(R.drawable.animerotv_icon), contentDescription = null, modifier = Modifier.size(29.dp).clip(RoundedCornerShape(6.dp)))
                    Text("AnimeRoTV", color = TvRed, fontSize = 18.sp, fontWeight = FontWeight.Black, maxLines = 1)
                }
                Text("TV EXPERIENCE", color = TvMuted, fontSize = 10.sp, letterSpacing = 1.sp)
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
                val pageAlpha = remember { Animatable(if (cinematicTransitions) 0.78f else 1f) }
                LaunchedEffect(cinematicTransitions) {
                    if (cinematicTransitions) pageAlpha.animateTo(1f, tween(150))
                    else pageAlpha.snapTo(1f)
                }
                val scope = rememberCoroutineScope()
                val groups = remember(selected) { selected.chunked(4) }
                val homeFocus = remember(homeShelves.map { it.first }) { List(homeShelves.size) { FocusRequester() } }
                val homeStates = remember(homeShelves.map { it.first }) { List(homeShelves.size) { LazyListState() } }
                val searchFocus = remember { FocusRequester() }
                val rowFocus = remember(groups.size) { List(groups.size) { FocusRequester() } }
                var currentRow by remember { mutableIntStateOf(-1) }
                var tileActionState by remember { mutableIntStateOf(0) }
                var jumping by remember { mutableStateOf(false) }
                val headerCount = if (page == "Caută") 3 else 2
                LaunchedEffect(focusRevision, page, data.profile) {
                    if (restoreFocus == null) { runCatching { first.requestFocus() }; return@LaunchedEffect }
                    if (page == "Acasă") {
                        if (restoreFocus.shelf == "hero") {
                            featured = restoreFocus.id
                            withFrameNanos { }
                            runCatching { heroFocus.requestFocus() }
                        } else {
                            val row = homeShelves.indexOfFirst { it.first == restoreFocus.shelf && it.second.any { a -> a.id == restoreFocus.id } }
                            if (row >= 0) { featured = restoreFocus.id; listState.scrollToItem(row) }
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
                Column(Modifier.weight(1f).fillMaxHeight().graphicsLayer { alpha = pageAlpha.value }.onPreviewKeyEvent { event ->
                    val e = event.nativeKeyEvent
                    if (e.action != android.view.KeyEvent.ACTION_DOWN || currentRow < 0 && page != "Acasă" ||
                        (page == "Acasă" && currentRow < -1) ||
                        (tileActionState == 1 && e.keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN && e.repeatCount == 0) ||
                        (tileActionState == 2 && e.keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP && e.repeatCount == 0)) false
                    else {
                        val direction = when (e.keyCode) {
                            android.view.KeyEvent.KEYCODE_PAGE_DOWN -> 1
                            android.view.KeyEvent.KEYCODE_PAGE_UP -> -1
                            android.view.KeyEvent.KEYCODE_DPAD_DOWN -> 1
                            android.view.KeyEvent.KEYCODE_DPAD_UP -> -1
                            else -> 0
                        }
                        val step = if (fastScroll && (e.repeatCount >= 5 || e.keyCode == android.view.KeyEvent.KEYCODE_PAGE_UP || e.keyCode == android.view.KeyEvent.KEYCODE_PAGE_DOWN)) 3 else 1
                        val maxRow = if (page == "Acasă") homeShelves.lastIndex else groups.lastIndex
                        val minRow = if (page == "Acasă") -1 else 0
                        if (direction == 0 || maxRow < minRow) false else {
                            val target = (currentRow + direction * step).coerceIn(minRow, maxRow)
                            if (target == currentRow) {
                                if (direction < 0) { runCatching { if (page == "Caută") searchFocus.requestFocus() else first.requestFocus() }; true } else true
                            } else {
                                if (!jumping) scope.launch {
                                    jumping = true
                                    try {
                                        if (target >= 0) {
                                            val index = if (page == "Acasă") target else target + headerCount
                                            listState.scrollToItem(index)
                                        }
                                        repeat(3) { withFrameNanos { } }
                                        val requester = if (page == "Acasă") {
                                            if (target == -1) heroFocus else homeFocus[target]
                                        } else rowFocus[target]
                                        runCatching { requester.requestFocus() }
                                    } finally { jumping = false }
                                }
                                true
                            }
                        }
                    }
                }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (page == "Acasă" && hero != null) {
                        NativeHero(hero, { onOpen(hero, hero.progress > 0f, "hero") }, heroFocus, cinematicTransitions,
                            previewSession, !data.kids, onFocused = { focused ->
                                heroFocused = focused
                                if (focused) { pendingFeature = null; currentRow = -1; tileActionState = 0 }
                            })
                    }
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState,
                        verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 16.dp)) {
                    if (page == "Acasă" && hero != null) {
                        itemsIndexed(homeShelves, key = { _, shelf -> shelf.first }) { row, shelf ->
                            NativeShelf(shelf.first, shelf.second, shelf.third, { _, action -> currentRow = row; tileActionState = action },
                                { title, resume -> onOpen(title, resume, shelf.first) },
                                restoreFocus?.takeIf { it.shelf == shelf.first }?.id, focusRevision,
                                homeFocus[row], homeStates[row], if (shelf.third || shelf.first == "Lista mea") { item -> onRemove(item, shelf.third) } else null,
                                onPreviewFocus = { title, focused ->
                                    val candidate = row to title.id
                                    if (focused) { heroFocused = false; pendingFeature = candidate }
                                    else if (pendingFeature == candidate) pendingFeature = null
                                })
                        }
                    } else {
                        item { Text(page, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 29.sp) }
                        if (page == "Caută") item {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(value = query, onValueChange = onQuery, singleLine = true,
                                    label = { Text("Titlu sau gen") }, modifier = Modifier.weight(1f).focusRequester(searchFocus).onFocusChanged { if (it.hasFocus) { currentRow = -1; tileActionState = 0 } })
                                Button(onClick = onVoice, modifier = Modifier.onFocusChanged { if (it.hasFocus) { currentRow = -1; tileActionState = 0 } }) { Text("Caută vocal") }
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
                                    NativeTile(a, page == "Continuă", { action -> currentRow = row; tileActionState = action }, { onOpen(a, page == "Continuă", "grid") }, mod,
                                        if (page == "Continuă" || page == "Lista mea") { { onRemove(a, page == "Continuă") } } else null)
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
}

@Composable
private fun NativeRail(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focus by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Box(modifier.fillMaxWidth().height(34.dp).clip(shape)
        .onFocusChanged { focus = it.isFocused }
        .background(if (focus) Color.White else if (selected) Color(0xFF392027) else Color.Transparent)
        .clickable(onClick = onClick).padding(horizontal = 10.dp), contentAlignment = Alignment.CenterStart) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.width(3.dp).height(18.dp).background(if (selected) TvRed else Color.Transparent, RoundedCornerShape(2.dp)))
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp,
                color = if (focus) Color.Black else if (selected) TvRed else Color.White, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun NativeHero(a: NativeTitle, open: () -> Unit, focus: FocusRequester, transitions: Boolean,
    previewSession: Boolean, allowMotion: Boolean, onFocused: (Boolean) -> Unit) {
    val context = LocalContext.current
    val screenHeight = LocalConfiguration.current.screenHeightDp
    val height = (screenHeight * .52f).coerceIn(170f, 330f).dp
    val compact = screenHeight < 620
    val art = a.banner.ifBlank { a.poster }
    val previewAssets = remember(context) { loadCinematicPreviewAssets(context) }
    val asset = previewAssets[a.id]
    val zoom = remember(a.id) { Animatable(1f) }
    LaunchedEffect(a.id, previewSession, transitions) {
        if (previewSession && transitions) zoom.animateTo(1.045f, tween(6500))
        else zoom.snapTo(1f)
    }
    val request = remember(art, context, transitions) {
        ImageRequest.Builder(context).data(art).size(1280, 720).crossfade(if (transitions) 220 else 0).build()
    }
    val copyAlpha = remember { Animatable(1f) }
    LaunchedEffect(a.id, transitions) {
        if (transitions) { copyAlpha.snapTo(.76f); copyAlpha.animateTo(1f, tween(160)) }
        else copyAlpha.snapTo(1f)
    }
    Box(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(14.dp)).background(TvPanel)) {
        if (art.isNotBlank()) AsyncImage(model = request, contentDescription = null,
            modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = zoom.value; scaleY = zoom.value },
            contentScale = ContentScale.Crop, alignment = Alignment.CenterEnd)
        if (previewSession && allowMotion && !asset?.video.isNullOrBlank()) {
            CinematicMotionLayer(asset!!.video, Modifier.fillMaxSize())
        }
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
            0f to TvBlack, .24f to Color(0xF0101012), .55f to Color(0x80101012), 1f to Color(0x00101012)
        )))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color(0x00101012), .62f to Color.Transparent, 1f to TvBlack
        )))
        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(.65f).padding(horizontal = 24.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.width(3.dp).height(15.dp).background(TvRed, RoundedCornerShape(2.dp)))
                Text(if (previewSession) "CINEMATIC PREVIEW" else "ANIMEROTV  •  DESCOPERĂ", color = TvRed, fontSize = 11.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
            Column(Modifier.graphicsLayer { alpha = copyAlpha.value }, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                var logoLoaded by remember(a.id, asset?.logo) { mutableStateOf(false) }
                if (!asset?.logo.isNullOrBlank()) {
                    AsyncImage(model = asset!!.logo, contentDescription = a.title,
                        modifier = Modifier.height(if (compact) 34.dp else 48.dp).fillMaxWidth(.65f),
                        contentScale = ContentScale.Fit, alignment = Alignment.CenterStart,
                        onSuccess = { logoLoaded = true }, onError = { logoLoaded = false })
                }
                if (!logoLoaded) Text(a.title, color = Color.White, fontSize = if (compact) 22.sp else 34.sp,
                    fontWeight = FontWeight.Black, maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (a.age > 0) Text(a.age.toString() + "+", color = Color.White, fontSize = 11.sp,
                        modifier = Modifier.border(1.dp, TvMuted, RoundedCornerShape(3.dp)).padding(horizontal = 5.dp, vertical = 2.dp))
                    val meta = listOfNotNull(a.year.takeIf { it > 0 }?.toString(),
                        if (a.movie) "Film" else if (a.episodes > 0) a.episodes.toString() + " episoade" else "Serial")
                    Text(meta.joinToString("  •  "), color = Color.White, fontSize = 12.sp)
                }
                if (!compact && a.genres.isNotBlank()) Text(a.genres, color = TvMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(a.description, color = Color(0xFFDDDDDF), fontSize = if (compact) 12.sp else 14.sp,
                    maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
            }
            NativeAction(if (a.progress > 0f) "▶  Continuă  •  Detalii" else "▶  Vezi detalii", open,
                Modifier.focusRequester(focus).onFocusChanged { onFocused(it.isFocused) })
            if (a.progress > 0f) {
                Box(Modifier.fillMaxWidth(.7f).height(3.dp).background(Color(0xFF46464D), RoundedCornerShape(3.dp))) {
                    Box(Modifier.fillMaxWidth(a.progress).fillMaxHeight().background(TvRed, RoundedCornerShape(3.dp)))
                }
            }
        }
        if (!compact) Text(if (a.favorite) "♥  În lista mea" else "ANIME  /  TV", color = Color(0xFFD8D8DE),
            fontSize = 11.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(18.dp))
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
private fun NativeShelf(label: String, titles: List<NativeTitle>, resume: Boolean, onFocus: (NativeTitle, Int) -> Unit,
    onOpen: (NativeTitle, Boolean) -> Unit, restoreId: Int?, revision: Int, rowFocus: FocusRequester,
    state: LazyListState, onRemove: ((NativeTitle) -> Unit)?, onPreviewFocus: (NativeTitle, Boolean) -> Unit) {
    if (titles.isEmpty()) return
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
        Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 19.sp)
        LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(3.dp)) {
            itemsIndexed(titles, key = { _, a -> a.id }) { index, a ->
                var tile = Modifier.width(184.dp)
                if (index == state.firstVisibleItemIndex.coerceIn(0, titles.lastIndex)) tile = tile.focusRequester(rowFocus)
                if (a.id == restoreId) tile = tile.focusRequester(focus)
                NativeTile(a, resume, { action -> onFocus(a, action) }, { onOpen(a, resume) }, tile,
                    onRemove?.let { remove -> { remove(a) } }, onPreviewFocus = { onPreviewFocus(a, it) })
            }
        }
    }
}

@Composable
private fun NativeTile(a: NativeTitle, resume: Boolean, onFocus: (Int) -> Unit, onOpen: () -> Unit, modifier: Modifier = Modifier, onRemove: (() -> Unit)? = null, onPreviewFocus: (Boolean) -> Unit = {}) {
    var focused by remember(a.id) { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    val context = LocalContext.current
    val image = remember(a.banner, a.poster, context) { ImageRequest.Builder(context).data(a.banner.ifBlank { a.poster }).size(640, 360).crossfade(false).build() }
    val openFocus = remember { FocusRequester() }
    val removeFocusRequester = remember { FocusRequester() }
    Column(modifier) {
    Column(Modifier.fillMaxWidth().focusRequester(openFocus).onPreviewKeyEvent { event ->
        val e = event.nativeKeyEvent
        if (onRemove != null && e.action == android.view.KeyEvent.ACTION_DOWN && e.keyCode == android.view.KeyEvent.KEYCODE_DPAD_DOWN && e.repeatCount == 0) {
            runCatching { removeFocusRequester.requestFocus() }; true
        } else false
    }.clip(shape).onFocusChanged { focused = it.isFocused; onPreviewFocus(focused); if (focused) onFocus(if (onRemove == null) 0 else 1) }
        .border(if (focused) 3.dp else 1.dp, if (focused) Color.White else Color(0xFF29292D), shape)
        .background(if (focused) Color(0xFF28282C) else TvBlack).clickable(onClick = onOpen).padding(3.dp)) {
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
    if (onRemove != null) {
        var removeFocus by remember(a.id) { mutableStateOf(false) }
        Box(Modifier.fillMaxWidth().padding(top = 3.dp).focusRequester(removeFocusRequester).onPreviewKeyEvent { event ->
            val e = event.nativeKeyEvent
            if (e.action == android.view.KeyEvent.ACTION_DOWN && e.keyCode == android.view.KeyEvent.KEYCODE_DPAD_UP && e.repeatCount == 0) {
                runCatching { openFocus.requestFocus() }; true
            } else false
        }.clip(RoundedCornerShape(5.dp))
            .onFocusChanged { removeFocus = it.isFocused; if (removeFocus) onFocus(2) }
            .background(if (removeFocus) Color.White else Color(0xFF262629))
            .clickable(onClick = onRemove).padding(vertical = 5.dp), contentAlignment = Alignment.Center) {
            Text("×  Elimină", color = if (removeFocus) Color.Black else TvMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    }
}
