package ro.animero.tv

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal data class NativeProfile(val id: String, val name: String, val avatar: Int, val kids: Boolean)
internal data class NativeAvatar(val index: Int, val label: String, val emoji: String, val color: String, val url: String, val row: Int, val col: Int)
internal data class NativeAchievement(val icon: String, val title: String, val description: String, val earned: Boolean, val progress: Int, val target: Int)
internal data class NativeProfilesSnapshot(
    val required: Boolean, val active: String, val profiles: List<NativeProfile>, val avatars: List<NativeAvatar>, val achievements: List<NativeAchievement> = emptyList()
) {
    companion object {
        fun parse(json: JSONObject): NativeProfilesSnapshot {
            val p = json.getJSONArray("profiles")
            val a = json.getJSONArray("avatars")
            val badges = json.optJSONArray("achievements")
            return NativeProfilesSnapshot(json.optBoolean("required"), json.optString("active"),
                (0 until p.length()).mapNotNull { i -> p.optJSONObject(i)?.let { NativeProfile(it.optString("id"), it.optString("name"), it.optInt("avatar"), it.optBoolean("kids")) } }.take(5),
                (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let {
                    NativeAvatar(it.optInt("index"), it.optString("label"), it.optString("emoji"), it.optString("color"), it.optString("url").takeIf { u -> u.startsWith("https://") } ?: "", it.optInt("row", -1), it.optInt("col", -1))
                } }.take(120),
                (0 until (badges?.length() ?: 0)).mapNotNull { i -> badges?.optJSONObject(i)?.let { b ->
                    val target = b.optInt("target", 1).coerceIn(1, 1000)
                    NativeAchievement(b.optString("icon").take(8), b.optString("title").take(80), b.optString("description").take(200), b.optBoolean("earned"), b.optInt("progress").coerceIn(0, target), target)
                } }.take(100))
        }
    }
}

private val ProfileRed = Color(0xFFFF3656)
private val avatarCache = LruCache<Int, Bitmap>(20)

@Composable
private fun ProfileArt(a: NativeAvatar?, modifier: Modifier) {
    val context = LocalContext.current
    val fallback = remember(a?.color) { runCatching { Color(android.graphics.Color.parseColor(a?.color ?: "#511D2C")) }.getOrDefault(Color(0xFF511D2C)) }
    val local by produceState<Bitmap?>(initialValue = null, a?.index, a?.row, a?.col) {
        value = null
        if (a != null && a.row in 0..3 && a.col in 0..4) {
            value = withContext(Dispatchers.IO) {
                avatarCache.get(a.index) ?: runCatching {
                    val row = context.assets.open("avatars/row-" + a.row + ".webp").use { BitmapFactory.decodeStream(it) }
                    val side = row.width / 5
                    val crop = Bitmap.createBitmap(row, side * a.col, 0, side, row.height)
                    avatarCache.put(a.index, crop)
                    crop
                }.getOrNull()
            }
        }
    }
    Box(modifier.background(fallback), contentAlignment = Alignment.Center) {
        Text(a?.let { av -> av.emoji.ifBlank { av.label.split(" ").take(2).joinToString("") { it.take(1) } } } ?: "＋",
            fontSize = 34.sp, color = Color.White, fontWeight = FontWeight.Black)
        if (local != null) Image(local!!.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (!a?.url.isNullOrBlank()) {
            val request = remember(a?.url, context) { ImageRequest.Builder(context).data(a?.url).size(512, 512).crossfade(160).build() }
            AsyncImage(request, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
internal fun NativeProfilesScreen(
    data: NativeProfilesSnapshot, message: String,
    onSelect: (String) -> Unit, onSave: (String?, String, Int, Boolean) -> Unit,
    onDelete: (String) -> Unit, onClose: () -> Unit
) {
    var manage by remember { mutableStateOf(false) }
    var showAchievements by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<NativeProfile?>(null) }
    var name by remember { mutableStateOf("") }
    var avatar by remember { mutableIntStateOf(8) }
    var kids by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    val achievementsBack = remember { FocusRequester() }
    val screenScroll = rememberScrollState()
    val avatars = remember(data.avatars) { data.avatars.associateBy { it.index } }
    fun begin(p: NativeProfile?) { editing = p; name = p?.name ?: ""; avatar = p?.avatar ?: 8; kids = p?.kids ?: false; edit = true }
    fun back() { if (delete) delete = false else if (showAchievements) showAchievements = false else if (edit) edit = false else if (manage) manage = false else onClose() }
    BackHandler { back() }
    MaterialTheme(colorScheme = darkColorScheme(primary = ProfileRed, background = Color(0xFF121829), surface = Color(0xFF23263A))) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF10182B))) {
            val portrait = maxHeight > maxWidth
            val compact = maxHeight < 420.dp && !portrait
            val logoHeight = if (portrait) 96.dp else if (compact) 54.dp else 82.dp
            val avatarLimit = if (portrait) 102.dp else if (compact) 82.dp else 124.dp
            Image(painterResource(if (portrait) R.drawable.profile_winter_portrait else R.drawable.profile_winter_landscape), null,
                Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x14090817), Color.Transparent))))
            Column(Modifier.align(Alignment.Center).fillMaxWidth().fillMaxHeight().verticalScroll(screenScroll)
                .padding(horizontal = if (portrait) 18.dp else 30.dp, vertical = if (compact) 8.dp else 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 10.dp, Alignment.CenterVertically)) {
                if (!edit && !showAchievements) {
                    Image(painterResource(R.drawable.profile_brand_logo), "AnimeRoTV – Filme și Seriale",
                        Modifier.height(logoHeight).widthIn(max = 360.dp).fillMaxWidth(.8f), contentScale = ContentScale.Fit)
                    Text(if (manage) "Gestionează profilurile" else "Cine vizionează?",
                        fontSize = if (compact) 26.sp else 34.sp, fontWeight = FontWeight.Black, color = Color.White, textAlign = TextAlign.Center)
                    Text(if (manage) "Selectează un profil pentru editare" else "Alege profilul cu care vrei să continui.",
                        fontSize = if (compact) 13.sp else 16.sp, color = Color(0xFFE0E4EF), textAlign = TextAlign.Center)
                    Spacer(Modifier.height(if (compact) 2.dp else 8.dp))
                    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val count = (data.profiles.size + if (data.profiles.size < 5) 1 else 0).coerceAtLeast(1)
                        val cardGap = if (portrait) 9.dp else 20.dp
                        val card = ((maxWidth - cardGap * (count - 1)) / count).coerceAtMost(avatarLimit).coerceAtLeast(45.dp)
                        Row(horizontalArrangement = Arrangement.spacedBy(cardGap), verticalAlignment = Alignment.Top) {
                            data.profiles.forEachIndexed { i, p ->
                                ProfileCard(p.name + if (p.kids) " · Kids" else "", avatars[p.avatar], card,
                                    if (i == 0) Modifier.focusRequester(first) else Modifier, active = p.id == data.active) { if (manage) begin(p) else onSelect(p.id) }
                            }
                            if (data.profiles.size < 5) ProfileCard("Adaugă profil", null, card,
                                if (data.profiles.isEmpty()) Modifier.focusRequester(first) else Modifier) { begin(null) }
                        }
                    }
                    Spacer(Modifier.height(if (compact) 2.dp else 6.dp))
                    if (portrait) {
                        Column(Modifier.widthIn(max = 340.dp).fillMaxWidth(.92f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            if (data.profiles.isNotEmpty()) ProfileButton(if (manage) "Gata" else "⚙  Gestionează profilurile", modifier = Modifier.fillMaxWidth()) { manage = !manage }
                            if (!manage && !data.required && data.achievements.isNotEmpty()) ProfileButton("🏆  Realizările mele", modifier = Modifier.fillMaxWidth()) { showAchievements = true }
                            if (!manage && data.profiles.isNotEmpty()) ProfileButton("▶  Pornire rapidă", modifier = Modifier.fillMaxWidth()) {
                                val active = data.profiles.firstOrNull { it.id == data.active } ?: data.profiles.first()
                                onSelect(active.id)
                            }
                            if (!data.required) ProfileButton("Înapoi la site  →", onClick = onClose)
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (data.profiles.isNotEmpty()) ProfileButton(if (manage) "Gata" else "⚙  Gestionează profilurile") { manage = !manage }
                            if (!manage && !data.required && data.achievements.isNotEmpty()) ProfileButton("🏆  Realizările mele") { showAchievements = true }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (!manage && data.profiles.isNotEmpty()) ProfileButton("▶  Pornire rapidă") {
                                val active = data.profiles.firstOrNull { it.id == data.active } ?: data.profiles.first()
                                onSelect(active.id)
                            }
                            if (!data.required) ProfileButton("Înapoi la site  →", onClick = onClose)
                        }
                    }
                    Text("Fără cont • Sincronizare opțională", color = Color(0xFFDCE1EE), fontSize = 12.sp)
                } else if (showAchievements) {
                    Text("Realizările mele", fontSize = 29.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("${data.achievements.count { it.earned }} / ${data.achievements.size} insigne deblocate", color = Color(0xFFE0E4EF), fontSize = 14.sp)
                    ProfileButton("←  Înapoi la profiluri", modifier = Modifier.focusRequester(achievementsBack)) { showAchievements = false }
                    data.achievements.chunked(if (portrait) 1 else 3).forEach { group ->
                        Row(Modifier.fillMaxWidth().widthIn(max = 760.dp), horizontalArrangement = Arrangement.Center) {
                            group.forEach { badge ->
                                AchievementCard(badge, Modifier.weight(1f).padding(5.dp))
                            }
                            if (!portrait) repeat(3 - group.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                } else {
                    Text(if (editing == null) "Adaugă profil" else "Editează profilul", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 27.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        ProfileArt(avatars[avatar], Modifier.size(74.dp).clip(CircleShape))
                        OutlinedTextField(name, { name = it.take(24) }, label = { Text("Nume profil") }, singleLine = true, modifier = Modifier.width(235.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = kids, onCheckedChange = { kids = it })
                            Text("Kids (0–13)", color = Color.White)
                        }
                    }
                    Text("Alege avatarul", fontSize = 14.sp, color = Color.White)
                    LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(4.dp)) {
                        items(data.avatars, key = { it.index }) { a ->
                            var focused by remember { mutableStateOf(false) }
                            Column(Modifier.width(66.dp).onFocusChanged { focused = it.isFocused }
                                .border(if (focused || avatar == a.index) 2.dp else 1.dp, if (focused) Color.White else if (avatar == a.index) ProfileRed else Color.Transparent, RoundedCornerShape(8.dp))
                                .clickable { avatar = a.index }.padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                ProfileArt(a, Modifier.size(54.dp).clip(CircleShape))
                                Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 9.sp, color = Color.White)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ProfileButton("Salvează", enabled = name.isNotBlank()) { onSave(editing?.id, name, avatar, kids); edit = false; manage = false }
                        ProfileButton("Anulează") { edit = false }
                        if (editing != null && data.profiles.size > 1) ProfileButton("Șterge profil") { delete = true }
                    }
                }
                if (message.isNotBlank()) Text(message, color = Color(0xFFFF9DA9), fontSize = 13.sp)
            }
            LaunchedEffect(edit, manage, showAchievements) {
                screenScroll.scrollTo(0)
                if (showAchievements) runCatching { achievementsBack.requestFocus() }
                else if (!edit) runCatching { first.requestFocus() }
            }
        }
        if (delete && editing != null) AlertDialog(
            onDismissRequest = { delete = false },
            title = { Text("Ștergi profilul?") },
            text = { Text("Istoricul și favoritele acestui profil vor fi șterse de pe dispozitiv.") },
            confirmButton = { TextButton(onClick = { editing?.id?.let(onDelete); delete = false; edit = false; manage = false }) { Text("Șterge") } },
            dismissButton = { TextButton(onClick = { delete = false }) { Text("Anulează") } }
        )
    }
}

@Composable
private fun ProfileCard(label: String, avatar: NativeAvatar?, width: androidx.compose.ui.unit.Dp, modifier: Modifier, active: Boolean = false, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = CircleShape
    val ring = if (focused) Color.White else if (active) ProfileRed else Color(0xBBDDE3F3)
    Column(modifier.width(width).onFocusChanged { focused = it.isFocused }.clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(width).shadow(if (focused || active) 10.dp else 0.dp, shape, clip = false, ambientColor = ProfileRed, spotColor = ProfileRed)
            .drawBehind {
                val stroke = (if (focused || active) 3.dp else 2.dp).toPx()
                drawCircle(color = ring, radius = (size.minDimension - stroke) / 2f,
                    style = Stroke(width = stroke, pathEffect = if (avatar == null && !focused) PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx()), 0f) else null))
            }.padding(if (focused || active) 4.dp else 3.dp).clip(shape)) {
            if (avatar == null) Box(Modifier.fillMaxSize().background(Color(0xB21B2036)), contentAlignment = Alignment.Center) {
                Text("+", fontSize = if (width < 85.dp) 34.sp else 48.sp, fontWeight = FontWeight.Light, color = Color.White)
            } else ProfileArt(avatar, Modifier.fillMaxSize())
        }
        Text(label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
@Composable
private fun ProfileButton(label: String, enabled: Boolean = true, modifier: Modifier = Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(13.dp)
    Box(modifier.clip(shape).onFocusChanged { focused = it.isFocused }
        .background(if (focused) Brush.horizontalGradient(listOf(Color(0xE66B2643), Color(0xEB392442))) else Brush.horizontalGradient(listOf(Color(0xB4404058), Color(0xD2181E32), Color(0xA83D2B48))))
        .border(if (focused) 2.dp else 1.dp, if (focused) Color.White else Color(0x99E1E9FF), shape)
        .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = if (!enabled) Color.Gray else Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, textAlign = TextAlign.Center)
    }
}
@Composable
private fun AchievementCard(badge: NativeAchievement, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(13.dp)
    Column(modifier.onFocusChanged { focused = it.isFocused }.focusable().clip(shape)
        .background(if (badge.earned) Color(0xD6442039) else Color(0xDE141B2D))
        .border(if (focused) 2.dp else 1.dp, if (focused) Color.White else if (badge.earned) ProfileRed else Color(0x66D2D9EF), shape)
        .padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(badge.icon + "  " + badge.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
        Text(badge.description, fontSize = 11.sp, color = Color(0xFFCCD3E3))
        LinearProgressIndicator(progress = badge.progress.toFloat() / badge.target.toFloat(), modifier = Modifier.fillMaxWidth(),
            color = ProfileRed, trackColor = Color(0xFF33384A))
        Text(if (badge.earned) "✓ Deblocată" else "${badge.progress} / ${badge.target}", fontSize = 11.sp, color = Color(0xFFFFA4B5))
    }
}
