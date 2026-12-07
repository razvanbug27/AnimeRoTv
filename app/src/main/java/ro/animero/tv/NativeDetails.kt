package ro.animero.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import org.json.JSONObject

internal data class TvDetailServer(val label: String, val kind: String)
internal data class TvDetailEpisode(val season: Int, val number: Int, val title: String, val thumb: String, val watched: Boolean, val servers: List<TvDetailServer>)
internal data class TvDetailData(val episodes: List<TvDetailEpisode>, val season: Int, val episode: Int) {
    companion object {
        fun parse(json: JSONObject): TvDetailData {
            val a = json.getJSONArray("episodes")
            val episodes = (0 until a.length()).mapNotNull { i ->
                val e = a.optJSONObject(i) ?: return@mapNotNull null
                val season = e.optInt("season"); val number = e.optInt("number")
                if (season <= 0 || number <= 0) return@mapNotNull null
                val list = e.optJSONArray("servers")
                val servers = if (list == null) emptyList() else (0 until list.length()).mapNotNull { j ->
                    list.optJSONObject(j)?.let { TvDetailServer(it.optString("label", "Server video"), it.optString("kind")) }
                }
                TvDetailEpisode(season, number, e.optString("title"), e.optString("thumb").takeIf { it.startsWith("https://") } ?: "",
                    e.optBoolean("watched"), servers)
            }
            return TvDetailData(episodes, json.optInt("season"), json.optInt("episode"))
        }
    }
}

private val DetailRed = Color(0xFFFF4058)
private val DetailMuted = Color(0xFFB7B7C2)
private val DetailBlack = Color(0xFF0B0B10)

@Composable
internal fun NativeDetailsScreen(
    title: NativeTitle, data: TvDetailData?, message: String, working: Boolean, focusRevision: Int,
    onPlay: (Int, Int, Int) -> Unit, onRetry: () -> Unit, onFavorite: () -> Unit,
    onBack: () -> Unit, onClassic: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val art = title.banner.ifBlank { title.poster }
    val image = remember(art, context) { ImageRequest.Builder(context).data(art).size(1280,720).crossfade(false).build() }
    val seasons = remember(data) { data?.episodes?.map { it.season }?.distinct().orEmpty() }
    var season by remember(title.id) { mutableIntStateOf(1) }
    var number by remember(title.id) { mutableIntStateOf(1) }
    var server by remember(title.id) { mutableIntStateOf(0) }
    val seasonEpisodes = remember(data, season) { data?.episodes?.filter { it.season == season }.orEmpty() }
    val selected = seasonEpisodes.firstOrNull { it.number == number }
    val listState = rememberLazyListState()
    val playFocus = remember { FocusRequester() }
    val episodeFocus = remember { FocusRequester() }
    val backFocus = remember { FocusRequester() }
    LaunchedEffect(data) {
        if (data != null) {
            val first = data.episodes.firstOrNull { it.season == data.season && it.number == data.episode }
                ?: data.episodes.firstOrNull { it.servers.isNotEmpty() } ?: data.episodes.firstOrNull()
            if (first != null) { season = first.season; number = first.number; server = 0 }
        }
    }
    LaunchedEffect(focusRevision, data, season) {
        val index = seasonEpisodes.indexOfFirst { it.number == number }
        if (index >= 0) {
            listState.scrollToItem(index)
            repeat(3) { withFrameNanos { } }
            runCatching { episodeFocus.requestFocus() }
        } else runCatching { backFocus.requestFocus() }
    }
    MaterialTheme(colorScheme = darkColorScheme(primary = DetailRed, background = DetailBlack)) {
        Box(Modifier.fillMaxSize().background(DetailBlack)) {
            if (art.isNotBlank()) AsyncImage(image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0xF40B0B10), Color(0xD90B0B10), Color(0xF60B0B10)))))
            Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    DetailButton("‹ Înapoi", onClick = onBack, modifier = Modifier.focusRequester(backFocus))
                    Text("AnimeRoTV", color = DetailRed, fontWeight = FontWeight.Black, fontSize = 21.sp)
                    Spacer(Modifier.weight(1f))
                    Text("PURE TV  ·  3.0", color = DetailMuted, fontSize = 11.sp, letterSpacing = 1.sp)
                }
                Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                    Column(Modifier.weight(0.42f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        Text(if (title.movie) "FILM ANIME" else "SERIAL ANIME", color = DetailRed, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Text(title.title, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Black,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(title.year.takeIf { it > 0 }?.toString(), title.age.takeIf { it > 0 }?.let { it.toString() + "+" },
                            if (title.movie) "Film" else title.episodes.takeIf { it > 0 }?.let { it.toString() + " episoade" }).joinToString("  •  "),
                            color = Color.White, fontSize = 13.sp)
                        Text(title.genres, color = DetailMuted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(title.description, color = Color(0xFFDBDBE1), fontSize = 13.sp, maxLines = 5, overflow = TextOverflow.Ellipsis)
                        DetailButton(if (title.favorite) "✓ În lista mea" else "+ Lista mea", onClick = onFavorite, enabled = !working)
                        Spacer(Modifier.weight(1f))
                        DetailButton("Player / detalii clasice", onClick = onClassic, enabled = !working)
                    }
                    Column(Modifier.weight(0.58f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (title.movie) "Vizionare" else "Sezoane și episoade", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        if (working && data == null) {
                            Text("Se încarcă episoadele…", color = DetailMuted)
                            LinearProgressIndicator(Modifier.fillMaxWidth(), color = DetailRed)
                        } else if (data == null || seasons.isEmpty()) {
                            Text("Nu sunt episoade configurate momentan.", color = DetailMuted)
                            DetailButton("Reîncearcă", onClick = onRetry, enabled = !working)
                        } else {
                            if (!title.movie) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(2.dp)) {
                                items(seasons, key = { it }) { s ->
                                    DetailButton("Sezonul " + s, selected = season == s, enabled = !working, onClick = {
                                        season = s
                                        number = data.episodes.firstOrNull { it.season == s && it.servers.isNotEmpty() }?.number
                                            ?: data.episodes.firstOrNull { it.season == s }?.number ?: 1
                                        server = 0
                                    })
                                }
                            }
                            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState,
                                verticalArrangement = Arrangement.spacedBy(5.dp), contentPadding = PaddingValues(2.dp)) {
                                items(seasonEpisodes, key = { it.number }) { ep ->
                                    val isSelected = ep.number == number
                                    val label = (if (title.movie) "Filmul complet" else "Episodul " + ep.number) + (if (ep.watched) "  ✓" else "")
                                    val subtitle = ep.title.takeIf { it.isNotBlank() && it != label } ?: ""
                                    DetailEpisodeRow(label, subtitle, ep, isSelected, working,
                                        if (isSelected) Modifier.focusRequester(episodeFocus) else Modifier) {
                                        number = ep.number; server = 0
                                    }
                                }
                            }
                            Text(if (selected?.servers.isNullOrEmpty()) "Nicio sursă disponibilă" else "Alege serverul", color = DetailMuted, fontSize = 12.sp)
                            if (selected != null && selected.servers.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(2.dp)) {
                                items(selected.servers.size) { i ->
                                    DetailButton(selected.servers[i].label, selected = server == i, enabled = !working, onClick = { server = i })
                                }
                            }
                            DetailButton(if (working) "Se deschide playerul…" else "▶  Redă episodul",
                                enabled = !working && selected?.servers?.getOrNull(server) != null, primary = true,
                                modifier = Modifier.fillMaxWidth().focusRequester(playFocus),
                                onClick = { onPlay(season, number, server) })
                        }
                        if (message.isNotBlank()) Text(message, color = Color(0xFFFF9DA9), fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailEpisodeRow(label: String, subtitle: String, episode: TvDetailEpisode, selected: Boolean, working: Boolean,
                             modifier: Modifier, onClick: () -> Unit) {
    var focus by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Row(modifier.fillMaxWidth().clip(shape).onFocusChanged { focus = it.isFocused }
        .background(if (focus) Color(0xFF3B3039) else if (selected) Color(0xFF362129) else Color(0xFF202029))
        .border(if (focus) 2.dp else 1.dp, if (focus) Color.White else if (selected) DetailRed else Color.Transparent, shape)
        .clickable(enabled = !working, onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(episode.number.toString().padStart(2, '0'), color = DetailMuted, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Column(Modifier.weight(1f)) {
            Text(label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            if (subtitle.isNotBlank()) Text(subtitle, color = DetailMuted, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp)
        }
        Text(if (episode.servers.isEmpty()) "Indisponibil" else episode.servers.size.toString() + " surse", color = if (episode.servers.isEmpty()) DetailMuted else DetailRed, fontSize = 11.sp)
    }
}

@Composable
private fun DetailButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
                         enabled: Boolean = true, selected: Boolean = false, primary: Boolean = false) {
    var focus by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)
    Box(modifier.clip(shape).onFocusChanged { focus = it.isFocused }
        .background(if (focus) Color.White else if (primary && enabled) DetailRed else if (selected) Color(0xFF48252F) else Color(0xFF272731))
        .border(1.dp, if (focus) Color.White else if (selected) DetailRed else Color.Transparent, shape)
        .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 13.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (focus) Color.Black else if (enabled) Color.White else DetailMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
