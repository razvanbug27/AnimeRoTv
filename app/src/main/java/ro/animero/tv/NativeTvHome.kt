package ro.animero.tv

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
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
    val favorite: Boolean, val available: Int, val age: Int, val season: Int, val episode: Int, val progress: Float,
    val aliases: List<String> = emptyList(), val watchArt: String = ""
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
                    a.optDouble("progress", 0.0).coerceIn(0.0, 1.0).toFloat(),
                    a.optJSONArray("aliases")?.let { arr -> (0 until minOf(arr.length(), 30)).map { arr.optString(it).take(200) } }.orEmpty(), art("watchArt"))
            }
            val h = json.optJSONArray("history")
            val history = if (h == null) emptyList() else (0 until h.length()).map { h.optInt(it) }
            return NativeCatalogSnapshot(json.optString("profile"), json.optString("name", "Profil"),
                json.optBoolean("kids"), items, history)
        }
    }
}

private val TvRed = Color(0xFFFF153D)
private val TvBlack = Color(0xFF08080D)
private val TvPanel = Color(0xFF191820)
private val TvMuted = Color(0xFFA9A9B4)

@Composable
internal fun NativeTvHome(
    data: NativeCatalogSnapshot, page: String, query: String,
    onPage: (String) -> Unit, onQuery: (String) -> Unit,
    onOpen: (NativeTitle, Boolean, String) -> Unit, onProfile: () -> Unit,
    restoreFocus: TvFocusBookmark?, focusRevision: Int, fastScroll: Boolean, cinematicTransitions: Boolean,
    onRemove: (NativeTitle, Boolean) -> Unit,
    onSettings: () -> Unit, onClassic: () -> Unit, onVoice: () -> Unit,
    onFavorite: (NativeTitle) -> Unit, onExit: () -> Unit, onHelp: () -> Unit
) {
    val continueItems = remember(data) { data.history.mapNotNull { id -> data.items.firstOrNull { it.id == id } } }
    val favorites = remember(data) { data.items.filter { it.favorite } }
    val selected = remember(data, page, query) {
        when (page) {
            "Seriale" -> data.items.filter { !it.movie }
            "Filme" -> data.items.filter { it.movie }
            "Lista mea" -> favorites
            "Continuă" -> continueItems
            "Caută" -> smartSearch(data.items, query)
            "Anime noi" -> data.items.sortedByDescending { it.year }
            else -> data.items
        }
    }
    val recommended = remember(data, continueItems, favorites) {
        val seen = (continueItems + favorites).distinctBy { it.id }
        val weights = mutableMapOf<String, Int>()
        seen.forEach { item -> item.genres.lowercase().split(',', '·', '/', '|').map { it.trim() }
            .filter { it.isNotBlank() }.forEach { weights[it] = (weights[it] ?: 0) + 1 } }
        data.items.filterNot { item -> continueItems.any { it.id == item.id } }
            .sortedByDescending { item -> item.genres.lowercase().split(',', '·', '/', '|').sumOf { weights[it.trim()] ?: 0 } }
    }
    val spotlight = remember(data, recommended) {
        (recommended + data.items).distinctBy { it.id }.filter { it.banner.isNotBlank() }.take(5)
            .ifEmpty { data.items.take(5) }
    }
    var featured by remember(data.profile) { mutableStateOf<Int?>(null) }
    val hero = data.items.firstOrNull { it.id == featured } ?: spotlight.firstOrNull()
    val config = LocalConfiguration.current
    val scale = (config.screenHeightDp / 540f).coerceIn(.68f, 1.65f)
    val railWidth = (config.screenWidthDp * .185f).coerceIn(120f, 270f).dp
    val contentWidth = (config.screenWidthDp - railWidth.value - 34f * scale).coerceAtLeast(200f)
    val first = remember { FocusRequester() }
    val heroFocus = remember { FocusRequester() }
    val targetFocus = remember { FocusRequester() }
    val homeShelves = remember(data, continueItems, favorites) {
        listOf(
            Triple("Continuă vizionarea", continueItems, true),
            Triple(if (continueItems.isNotEmpty() || favorites.isNotEmpty()) "Recomandări pentru tine" else "Descoperă anime", recommended.take(24), false),
            Triple("Lista mea", favorites, false),
            Triple("Filme anime", data.items.filter { it.movie }, false),
            Triple("Seriale anime", data.items.filter { !it.movie }, false)
        ).filter { it.second.isNotEmpty() }
    }
    MaterialTheme(colorScheme = darkColorScheme(primary = TvRed, background = TvBlack, surface = TvPanel)) {
        Row(Modifier.fillMaxSize().background(TvBlack)) {
            Box(Modifier.width(railWidth).fillMaxHeight().background(Brush.verticalGradient(
                listOf(Color(0xFF07070C), Color(0xFF100B13), Color(0xFF240A18))))) {
                RailLandscape(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height((126 * scale).dp))
                Column(Modifier.fillMaxSize().padding(horizontal = (10 * scale).dp, vertical = (10 * scale).dp),
                    verticalArrangement = Arrangement.spacedBy((3 * scale).dp)) {
                    Image(painterResource(R.drawable.exit_brand), contentDescription = "AnimeRoTV",
                        modifier = Modifier.fillMaxWidth().height((62 * scale).dp), contentScale = ContentScale.Fit)
                    Spacer(Modifier.height((4 * scale).dp))
                    val pages = listOf("Acasă", "Catalog", "Seriale", "Filme", "Anime noi", "Continuă", "Lista mea")
                    pages.forEachIndexed { index, label ->
                        NativeRail(if (label == "Continuă") "Continuă vizionarea" else label, page == label,
                            { onPage(label) }, if (index == 0) Modifier.focusRequester(first) else Modifier, scale)
                    }
                    HorizontalDivider(Modifier.padding(vertical = (5 * scale).dp), color = Color(0xFF34212C))
                    NativeRail("Setări", false, onSettings, scale = scale)
                    NativeRail("Ajutor", false, onHelp, scale = scale)
                    NativeRail("Ieșire", false, onExit, scale = scale)
                    Spacer(Modifier.weight(1f))
                }
            }
            Box(Modifier.fillMaxHeight().width(1.dp).background(Color(0xFF30202B)))
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = (14 * scale).dp, end = (10 * scale).dp,
                top = (8 * scale).dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((10 * scale).dp)) {
                    HomeSearchBar({ onPage("Caută") }, Modifier.weight(1f), scale)
                    HomeRoundAction("Noutăți", "Anime noi", { onPage("Anime noi") }, scale)
                    HomeRoundAction("Profil " + data.name, "Profil", onProfile, scale)
                }
                Spacer(Modifier.height((6 * scale).dp))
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
                    if (restoreFocus == null) { withFrameNanos { }; runCatching { if (page == "Caută") searchFocus.requestFocus() else first.requestFocus() }; return@LaunchedEffect }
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
                LazyColumn(Modifier.weight(1f).fillMaxWidth().graphicsLayer { alpha = pageAlpha.value }.onPreviewKeyEvent { event ->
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
                                        val index = if (page == "Acasă") target + 1 else target + headerCount
                                        listState.scrollToItem(index)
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
                }, state = listState, verticalArrangement = Arrangement.spacedBy((9 * scale).dp),
                    contentPadding = PaddingValues(bottom = 20.dp)) {
                    if (page == "Acasă" && hero != null) {
                        item(key = "hero") {
                            NativeHero(hero, { onOpen(hero, true, "hero") }, { onOpen(hero, false, "hero") },
                                { onFavorite(hero) }, heroFocus, cinematicTransitions, scale, spotlight,
                                { featured = it }, { currentRow = -1; tileActionState = 0 })
                        }
                        itemsIndexed(homeShelves, key = { _, shelf -> shelf.first }) { row, shelf ->
                            NativeShelf(shelf.first, shelf.second, shelf.third, { _, action -> currentRow = row; tileActionState = action },
                                { title, resume -> onOpen(title, resume, shelf.first) },
                                restoreFocus?.takeIf { it.shelf == shelf.first }?.id, focusRevision,
                                homeFocus[row], homeStates[row], if (shelf.third || shelf.first == "Lista mea") { item -> onRemove(item, shelf.third) } else null,
                                contentWidth, scale)
                        }
                    } else {
                        item { Text(page, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 29.sp) }
                        if (page == "Caută") item {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                OutlinedTextField(value = query, onValueChange = onQuery, singleLine = true,
                                    label = { Text("Caută un anime, gen sau titlu alternativ") }, modifier = Modifier.weight(1f).focusRequester(searchFocus).onFocusChanged { if (it.hasFocus) { currentRow = -1; tileActionState = 0 } })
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
private fun NativeRail(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, scale: Float = 1f) {
    var focus by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape((9 * scale).dp)
    Box(modifier.fillMaxWidth().height((32 * scale).dp).clip(shape)
        .onFocusChanged { focus = it.isFocused }
        .background(if (focus || selected) Brush.horizontalGradient(listOf(Color(0xFF9A102B), Color(0xFF5C0D20)))
            else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent)))
        .border((if (focus) 2f else if (selected) 1f else 0f).dp,
            if (focus) Color.White else if (selected) TvRed else Color.Transparent, shape)
        .clickable(onClick = onClick).padding(horizontal = (10 * scale).dp), contentAlignment = Alignment.CenterStart) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((10 * scale).dp)) {
            RailIcon(label, Modifier.size((18 * scale).dp))
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = (12.5f * scale).sp,
                color = Color.White, fontWeight = if (selected || focus) FontWeight.Bold else FontWeight.Medium)
        }
    }
}

@Composable
private fun RailIcon(label: String, modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width; val h = size.height; val stroke = w * .09f
        fun p(x: Float, y: Float) = Offset(w*x,h*y)
        fun line(x: Float,y: Float,xx: Float,yy: Float) = drawLine(Color.White,p(x,y),p(xx,yy),stroke)
        fun rect(x: Float,y: Float,ww: Float,hh: Float) = drawRoundRect(Color.White,p(x,y),Size(w*ww,h*hh),CornerRadius(w*.06f),style=Stroke(stroke))
        when (label) {
            "Acasă" -> { val roof = Path().apply { moveTo(w*.08f,h*.43f); lineTo(w*.5f,h*.08f); lineTo(w*.92f,h*.43f); lineTo(w*.78f,h*.43f); lineTo(w*.78f,h*.9f); lineTo(w*.56f,h*.9f); lineTo(w*.56f,h*.62f); lineTo(w*.43f,h*.62f); lineTo(w*.43f,h*.9f); lineTo(w*.22f,h*.9f); lineTo(w*.22f,h*.43f); close() }; drawPath(roof,Color.White) }
            "Catalog" -> for (x in listOf(.12f,.56f)) for(y in listOf(.12f,.56f)) rect(x,y,.32f,.32f)
            "Seriale" -> { rect(.10f,.26f,.80f,.58f); line(.32f,.05f,.5f,.26f); line(.68f,.05f,.5f,.26f) }
            "Filme" -> { rect(.08f,.13f,.84f,.74f); line(.27f,.13f,.27f,.87f); line(.73f,.13f,.73f,.87f); for(y in listOf(.34f,.65f)){line(.08f,y,.27f,y);line(.73f,y,.92f,y)} }
            "Continuă vizionarea" -> { drawCircle(Color.White,w*.39f,style=Stroke(stroke)); line(.5f,.5f,.5f,.23f);line(.5f,.5f,.7f,.63f) }
            "Lista mea" -> { val v=Path().apply { moveTo(w*.24f,h*.12f);lineTo(w*.76f,h*.12f);lineTo(w*.76f,h*.89f);lineTo(w*.5f,h*.70f);lineTo(w*.24f,h*.89f);close() };drawPath(v,Color.White,style=Stroke(stroke)) }
            "Ieșire" -> { rect(.1f,.12f,.53f,.76f); line(.45f,.5f,.92f,.5f);line(.72f,.32f,.92f,.5f);line(.72f,.68f,.92f,.5f) }
            "Caută" -> { drawCircle(Color.White,w*.28f,p(.39f,.39f),style=Stroke(stroke));line(.6f,.6f,.9f,.9f) }
            "Profil" -> { drawCircle(Color.White,w*.19f,p(.5f,.31f),style=Stroke(stroke)); drawArc(Color.White,180f,180f,false,p(.15f,.52f),Size(w*.7f,h*.6f),style=Stroke(stroke)) }
            "Anime noi" -> { val v=Path().apply { for(i in 0..9){val angle=(i*36-90)*Math.PI/180; val r=if(i%2==0) .45 else .20;val x=(.5+r*kotlin.math.cos(angle)).toFloat()*w;val y=(.5+r*kotlin.math.sin(angle)).toFloat()*h;if(i==0)moveTo(x,y)else lineTo(x,y)};close() };drawPath(v,Color.White,style=Stroke(stroke)) }
            "Setări" -> { drawCircle(Color.White,w*.33f,style=Stroke(stroke));drawCircle(Color.White,w*.12f,style=Stroke(stroke));for(i in 0..7){val rad=i*Math.PI/4;val x=kotlin.math.cos(rad).toFloat();val y=kotlin.math.sin(rad).toFloat();line(.5f+x*.33f,.5f+y*.33f,.5f+x*.46f,.5f+y*.46f)} }
            else -> { drawCircle(Color.White,w*.4f,style=Stroke(stroke)); line(.4f,.3f,.6f,.3f);line(.6f,.3f,.6f,.45f);line(.6f,.45f,.5f,.55f);line(.5f,.55f,.5f,.62f);drawCircle(Color.White,w*.045f,p(.5f,.76f)) }
        }
    }
}

@Composable
private fun RailLandscape(modifier: Modifier) {
    Canvas(modifier) {
        val w=size.width; val h=size.height
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFF3357),Color(0xFF9E092A)),Offset(w*.75f,h*.52f),w*.42f),w*.40f,Offset(w*.75f,h*.55f))
        val mountain=Path().apply { moveTo(0f,h);lineTo(w*.43f,h*.45f);lineTo(w*.62f,h*.72f);lineTo(w*.79f,h*.60f);lineTo(w,h*.84f);lineTo(w,h);close() }
        drawPath(mountain,Color(0xFF210815))
        drawRect(Color(0xFF10070F),Offset(w*.15f,h*.50f),Size(w*.035f,h*.5f))
        drawRect(Color(0xFF10070F),Offset(w*.43f,h*.50f),Size(w*.035f,h*.5f))
        drawRect(Color(0xFF10070F),Offset(w*.07f,h*.43f),Size(w*.49f,h*.055f))
        drawRect(Color(0xFF10070F),Offset(w*.12f,h*.57f),Size(w*.39f,h*.04f))
        val roof=Path().apply {moveTo(w*.04f,h*.37f);quadraticBezierTo(w*.31f,h*.48f,w*.59f,h*.37f);lineTo(w*.55f,h*.45f);lineTo(w*.08f,h*.45f);close()}
        drawPath(roof,Color(0xFF10070F))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent,Color(0xFF08070C)),startY=h*.80f,endY=h))
    }
}

@Composable
private fun HomeSearchBar(onClick: () -> Unit, modifier: Modifier, scale: Float) {
    var focus by remember { mutableStateOf(false) }
    val shape=RoundedCornerShape(50)
    Row(modifier.height((34 * scale).dp).clip(shape).onFocusChanged { focus=it.isFocused }
        .background(Color(0xFF191820)).border(if(focus) 2.dp else 1.dp,if(focus) Color.White else Color(0xFF423A49),shape)
        .clickable(onClick=onClick).padding(horizontal=(14*scale).dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy((12*scale).dp)) {
        RailIcon("Caută",Modifier.size((18*scale).dp))
        Text("Caută un anime, gen sau titlu…",color=Color(0xFFD8D5DF),fontSize=(12*scale).sp,maxLines=1)
    }
}

@Composable
private fun HomeRoundAction(label: String, icon: String, onClick: () -> Unit, scale: Float) {
    var focus by remember { mutableStateOf(false) }
    val shape=RoundedCornerShape(50)
    Box(Modifier.size((35*scale).dp).clip(shape).onFocusChanged { focus=it.isFocused }
        .background(Color(0xFF191820)).border(if(focus) 2.dp else 1.dp,if(focus) Color.White else Color(0xFF423A49),shape)
        .clickable(onClick=onClick, onClickLabel=label),contentAlignment=Alignment.Center) {
        if(icon=="Profil") Image(painterResource(R.drawable.animerotv_icon),contentDescription=label,modifier=Modifier.fillMaxSize().padding(3.dp).clip(shape))
        else RailIcon(icon,Modifier.size((19*scale).dp))
    }
}

@Composable
private fun NativeHero(a: NativeTitle, open: () -> Unit, details: () -> Unit, favorite: () -> Unit,
    focus: FocusRequester, transitions: Boolean, scale: Float, spotlight: List<NativeTitle>,
    onSpotlight: (Int) -> Unit, onFocused: () -> Unit) {
    val context=LocalContext.current
    val art=a.banner.ifBlank { a.poster }
    val request=remember(art,context,transitions) { ImageRequest.Builder(context).data(art).size(1280,720).crossfade(if(transitions)180 else 0).build() }
    val copyAlpha=remember { Animatable(1f) }
    LaunchedEffect(a.id,transitions) { if(transitions){copyAlpha.snapTo(.76f);copyAlpha.animateTo(1f,tween(160))}else copyAlpha.snapTo(1f) }
    Box(Modifier.fillMaxWidth().height((216*scale).dp).clip(RoundedCornerShape((9*scale).dp)).background(TvBlack)) {
        if(art.isNotBlank()) AsyncImage(model=request,contentDescription=null,modifier=Modifier.align(Alignment.CenterEnd).fillMaxHeight().fillMaxWidth(.77f),
            contentScale=ContentScale.Crop,alignment=Alignment.CenterEnd)
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to TvBlack,.27f to TvBlack,.50f to Color(0xCE08080D),.74f to Color(0x2808080D),1f to Color.Transparent)))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent,.72f to Color.Transparent,1f to TvBlack)))
        Column(Modifier.align(Alignment.TopStart).fillMaxWidth(.68f).padding(start=(3*scale).dp,top=(7*scale).dp).graphicsLayer { alpha=copyAlpha.value },
            verticalArrangement=Arrangement.spacedBy((5*scale).dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy((7*scale).dp)) {
                Text(if(a.movie)"FILM" else "SERIAL",color=Color.White,fontWeight=FontWeight.Bold,fontSize=(10*scale).sp,
                    modifier=Modifier.background(TvRed,RoundedCornerShape(5.dp)).padding(horizontal=7.dp,vertical=2.dp))
                if(a.age>0) Text(a.age.toString()+"+",color=Color.White,fontSize=(10*scale).sp,modifier=Modifier.border(1.dp,Color(0xFF66636D),RoundedCornerShape(4.dp)).padding(horizontal=5.dp,vertical=2.dp))
            }
            Text(a.title,color=Color.White,fontWeight=FontWeight.Black,fontSize=(37*scale).sp,lineHeight=(39*scale).sp,maxLines=2,overflow=TextOverflow.Ellipsis)
            val meta=listOfNotNull(a.year.takeIf { it>0 }?.toString(), if(a.movie)"Film" else a.episodes.takeIf { it>0 }?.let { it.toString()+" episoade" },a.genres.takeIf { it.isNotBlank() })
            Text(meta.joinToString("  |  "),color=Color(0xFFDDDCE4),fontSize=(11*scale).sp,maxLines=1,overflow=TextOverflow.Ellipsis)
            Text(a.description,color=Color(0xFFE1E0E7),fontSize=(11*scale).sp,lineHeight=(13*scale).sp,maxLines=3,overflow=TextOverflow.Ellipsis)
            Row(horizontalArrangement=Arrangement.spacedBy((8*scale).dp)) {
                NativeAction(if(a.progress>0f)"▶  Continuă" else "▶  Vizionează acum",open,Modifier.focusRequester(focus).onFocusChanged { if(it.isFocused)onFocused() },true,scale)
                NativeAction(if(a.favorite)"✓  Lista mea" else "+  Lista mea",favorite,Modifier.onFocusChanged { if(it.isFocused)onFocused() },false,scale)
                NativeAction("ⓘ  Detalii",details,Modifier.onFocusChanged { if(it.isFocused)onFocused() },false,scale)
            }
        }
        if(spotlight.size>1) Row(Modifier.align(Alignment.BottomCenter).padding(bottom=(4*scale).dp),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            spotlight.forEachIndexed { i,item ->
                var focused by remember(item.id) { mutableStateOf(false) }
                Box(Modifier.size((13*scale).dp).onFocusChanged { focused=it.isFocused;if(focused)onFocused() }
                    .clickable(onClickLabel="Recomandarea "+(i+1),onClick={onSpotlight(item.id)}),contentAlignment=Alignment.Center) {
                    Box(Modifier.size((if(item.id==a.id)9f else 5f).times(scale).dp).background(if(item.id==a.id)TvRed else Color(0xFFB8B8C2),RoundedCornerShape(50))
                        .border(if(focused)1.dp else 0.dp,if(focused)Color.White else Color.Transparent,RoundedCornerShape(50)))
                }
            }
        }
    }
}

@Composable
private fun NativeAction(label: String, onClick: () -> Unit, modifier: Modifier=Modifier, primary: Boolean=true, scale: Float=1f) {
    var focused by remember { mutableStateOf(false) }
    val shape=RoundedCornerShape((9*scale).dp)
    Box(modifier.clip(shape).onFocusChanged { focused=it.isFocused }
        .background(if(primary)Brush.verticalGradient(listOf(Color(0xFFFF2041),Color(0xFFB90026))) else Brush.verticalGradient(listOf(Color(0xFF25232F),Color(0xFF17151F))))
        .border(if(focused)2.dp else 1.dp,if(focused)Color.White else if(primary)TvRed else Color(0xFF47414E),shape)
        .clickable(onClick=onClick).padding(horizontal=(10*scale).dp,vertical=(8*scale).dp)) {
        Text(label,color=Color.White,fontWeight=FontWeight.Bold,fontSize=(11*scale).sp,maxLines=1)
    }
}

@Composable
private fun NativeShelf(label: String, titles: List<NativeTitle>, resume: Boolean, onFocus: (NativeTitle, Int) -> Unit,
    onOpen: (NativeTitle, Boolean) -> Unit, restoreId: Int?, revision: Int, rowFocus: FocusRequester,
    state: LazyListState, onRemove: ((NativeTitle) -> Unit)?, contentWidth: Float, scale: Float) {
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
    Column(verticalArrangement = Arrangement.spacedBy((5 * scale).dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.width((4*scale).dp).height((16*scale).dp).background(TvRed,RoundedCornerShape(2.dp)))
            Text(label, color = Color.White, fontWeight = FontWeight.Bold, fontSize = (17*scale).sp)
        }
        LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy((8*scale).dp), contentPadding = PaddingValues(2.dp)) {
            itemsIndexed(titles, key = { _, a -> a.id }) { index, a ->
                var tile = Modifier.width(if (resume) ((contentWidth - 20*scale)/3f).coerceAtLeast(110f).dp else ((contentWidth - 52*scale)/7f).coerceAtLeast(70f).dp)
                if (index == state.firstVisibleItemIndex.coerceIn(0, titles.lastIndex)) tile = tile.focusRequester(rowFocus)
                if (a.id == restoreId) tile = tile.focusRequester(focus)
                NativeTile(a, resume, { action -> onFocus(a, action) }, { onOpen(a, resume) }, tile,
                    onRemove?.let { remove -> { remove(a) } }, portrait = !resume, homeCard = true, scale = scale)
            }
        }
    }
}

@Composable
private fun NativeTile(a: NativeTitle, resume: Boolean, onFocus: (Int) -> Unit, onOpen: () -> Unit,
    modifier: Modifier = Modifier, onRemove: (() -> Unit)? = null, portrait: Boolean = false,
    homeCard: Boolean = false, scale: Float = 1f) {
    var focused by remember(a.id) { mutableStateOf(false) }
    var removeFocus by remember(a.id) { mutableStateOf(false) }
    val shape = RoundedCornerShape((9*scale).dp)
    val context = LocalContext.current
    val art = if(portrait) a.poster.ifBlank { a.banner } else if(resume) a.watchArt.ifBlank { a.banner.ifBlank { a.poster } } else a.banner.ifBlank { a.poster }
    val image = remember(art,context,portrait) { ImageRequest.Builder(context).data(art).size(if(portrait)320 else 640,if(portrait)480 else 360).crossfade(false).build() }
    val openFocus = remember { FocusRequester() }
    val removeFocusRequester = remember { FocusRequester() }
    Column(modifier) {
        Box(Modifier.fillMaxWidth().aspectRatio(if(portrait) .91f else if(homeCard) 2.45f else 16f/9f)
            .focusRequester(openFocus).onPreviewKeyEvent { event ->
                val e=event.nativeKeyEvent
                if(onRemove!=null && e.action==android.view.KeyEvent.ACTION_DOWN && e.keyCode==android.view.KeyEvent.KEYCODE_DPAD_DOWN && e.repeatCount==0){
                    runCatching { removeFocusRequester.requestFocus() };true
                }else false
            }.clip(shape).onFocusChanged { focused=it.isFocused;if(focused)onFocus(if(onRemove==null)0 else 1) }
            .background(Color(0xFF2C1A29)).border(if(focused) 2.5.dp else 1.dp,if(focused)Color.White else Color(0xFF342C38),shape)
            .clickable(onClick=onOpen)) {
            Text(a.title.take(2).uppercase(),modifier=Modifier.align(Alignment.Center),fontWeight=FontWeight.Black,fontSize=28.sp,color=TvMuted)
            if(art.isNotBlank()) AsyncImage(model=image,contentDescription=null,modifier=Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent,.43f to Color.Transparent,1f to Color(0xF008080D))))
            if(a.favorite) Text("♥",color=TvRed,modifier=Modifier.align(Alignment.TopEnd).padding(5.dp))
            if(resume) Box(Modifier.align(Alignment.CenterEnd).padding(end=(9*scale).dp).size((24*scale).dp).background(Color(0xB0000000),RoundedCornerShape(50))
                .border(1.dp,Color(0xFFB8B6C0),RoundedCornerShape(50)),contentAlignment=Alignment.Center) {
                Text("▶",color=Color.White,fontSize=(12*scale).sp)
            }
            Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding((7*scale).dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Text(a.title,color=Color.White,fontWeight=FontWeight.Bold,fontSize=(if(portrait)11f else 13f).times(scale).sp,
                    maxLines=if(portrait)2 else 1,overflow=TextOverflow.Ellipsis)
                if(!portrait) Text(if(resume)"S"+a.season+" · Ep. "+a.episode else if(a.movie)"Film" else if(a.available>=0)a.available.toString()+" ep. cu sursă" else "Serial anime",
                    color=Color(0xFFD4D1D9),fontSize=(10*scale).sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                if(resume && a.progress>0f) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.weight(1f).height((4*scale).dp).background(Color(0xFF46414C),RoundedCornerShape(4.dp))) {
                        Box(Modifier.fillMaxWidth(a.progress).fillMaxHeight().background(TvRed,RoundedCornerShape(4.dp)))
                    }
                    Text((a.progress*100).toInt().toString()+"%",color=Color.White,fontSize=(9*scale).sp)
                }
            }
        }
        if(onRemove!=null) {
            Box(Modifier.fillMaxWidth().padding(top=2.dp).focusRequester(removeFocusRequester).onPreviewKeyEvent { event ->
                val e=event.nativeKeyEvent
                if(e.action==android.view.KeyEvent.ACTION_DOWN&&e.keyCode==android.view.KeyEvent.KEYCODE_DPAD_UP&&e.repeatCount==0){
                    runCatching { openFocus.requestFocus() };true
                }else false
            }.clip(RoundedCornerShape(5.dp)).onFocusChanged { removeFocus=it.isFocused;if(removeFocus)onFocus(2) }
                .background(if(removeFocus)Color.White else Color(0xFF1E1A25)).clickable(onClick=onRemove).padding(vertical=2.dp),contentAlignment=Alignment.Center) {
                Text("× Elimină",color=if(removeFocus)Color.Black else TvMuted,fontSize=(9*scale).sp)
            }
        }
    }
}
