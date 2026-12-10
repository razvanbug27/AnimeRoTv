package ro.animero.tv

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal data class NativeProfile(val id: String, val name: String, val avatar: Int, val kids: Boolean)
internal data class NativeAvatar(val index: Int, val label: String, val emoji: String, val color: String, val url: String, val row: Int, val col: Int)
internal data class NativeProfilesSnapshot(
    val required: Boolean, val active: String, val profiles: List<NativeProfile>, val avatars: List<NativeAvatar>
) {
    companion object {
        fun parse(json: JSONObject): NativeProfilesSnapshot {
            val p = json.getJSONArray("profiles")
            val a = json.getJSONArray("avatars")
            return NativeProfilesSnapshot(json.optBoolean("required"), json.optString("active"),
                (0 until p.length()).mapNotNull { i -> p.optJSONObject(i)?.let { NativeProfile(it.optString("id"), it.optString("name"), it.optInt("avatar"), it.optBoolean("kids")) } }.take(5),
                (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let {
                    NativeAvatar(it.optInt("index"), it.optString("label"), it.optString("emoji"), it.optString("color"), it.optString("url").takeIf { u -> u.startsWith("https://") } ?: "", it.optInt("row", -1), it.optInt("col", -1))
                } }.take(120))
        }
    }
}

private val ProfileRed = Color(0xFFFF3F79)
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
    var edit by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<NativeProfile?>(null) }
    var name by remember { mutableStateOf("") }
    var avatar by remember { mutableIntStateOf(8) }
    var kids by remember { mutableStateOf(false) }
    var delete by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    val avatars = remember(data.avatars) { data.avatars.associateBy { it.index } }
    fun begin(p: NativeProfile?) { editing = p; name = p?.name ?: ""; avatar = p?.avatar ?: 8; kids = p?.kids ?: false; edit = true }
    fun back() { if (delete) delete = false else if (edit) edit = false else if (manage) manage = false else onClose() }
    BackHandler { back() }
    MaterialTheme(colorScheme = darkColorScheme(primary = ProfileRed, background = Color(0xFF100B13), surface = Color(0xFF21131C))) {
        Box(Modifier.fillMaxSize().background(Color(0xFF100B13))) {
            Image(painterResource(R.drawable.native_profile_night), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x20000000), Color(0x26000000), Color(0x62000000)))))
            Column(Modifier.align(Alignment.Center).fillMaxWidth().fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
                if (!edit) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("AnimeRo", color = Color.White, fontSize = 31.sp, fontWeight = FontWeight.Black, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                    Text("TV", color = ProfileRed, fontSize = 31.sp, fontWeight = FontWeight.Black, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                }
                if (!edit) {
                    Text(if (manage) "Gestionează profilurile" else "Cine vizionează?", fontSize = 33.sp, fontWeight = FontWeight.Black, color = Color.White)
                    Box(Modifier.width(180.dp).height(2.dp).background(ProfileRed))
                    Text(if (manage) "Selectează un profil pentru editare" else "Alege un profil pentru a intra în universul anime.", fontSize = 15.sp, color = Color(0xFFD8CBD2))
                    Spacer(Modifier.height(7.dp))
                    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        val count = (data.profiles.size + if (data.profiles.size < 5) 1 else 0).coerceAtLeast(1)
                        val card = ((maxWidth - 16.dp * (count - 1)) / count).coerceAtMost(142.dp)
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
                            data.profiles.forEachIndexed { i, p ->
                                ProfileCard(p.name + if (p.kids) " · Kids" else "", avatars[p.avatar], card, if (i == 0) Modifier.focusRequester(first) else Modifier) { if (manage) begin(p) else onSelect(p.id) }
                            }
                            if (data.profiles.size < 5) ProfileCard("Adaugă profil", null, card, if (data.profiles.isEmpty()) Modifier.focusRequester(first) else Modifier) { begin(null) }
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (!manage && data.profiles.isNotEmpty()) ProfileButton("▶  Pornire rapidă") {
                            val active = data.profiles.firstOrNull { it.id == data.active } ?: data.profiles.first()
                            onSelect(active.id)
                        }
                        if (data.profiles.isNotEmpty()) ProfileButton(if (manage) "Gata" else "⚙  Gestionează profilurile") { manage = !manage }
                        if (!data.required) ProfileButton("Înapoi", onClick = onClose)
                    }
                    Text("Fără cont • Datele rămân pe acest dispozitiv.", color = Color(0xFFDED2E5), fontSize = 12.sp)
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
            LaunchedEffect(edit, manage) { if (!edit) runCatching { first.requestFocus() } }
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
private fun ProfileCard(label: String, avatar: NativeAvatar?, width: androidx.compose.ui.unit.Dp, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = CircleShape
    Column(modifier.width(width).onFocusChanged { focused = it.isFocused }.clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(width).shadow(if (focused) 12.dp else 0.dp, shape, clip = false, ambientColor = ProfileRed, spotColor = ProfileRed)
            .border(if (focused) 4.dp else 2.dp, if (focused) ProfileRed else Color(0xAAFF72A1), shape).padding(5.dp)
            .border(if (focused) 2.dp else 0.dp, Color.White, shape).padding(if (focused) 2.dp else 0.dp).clip(shape)) {
            if (avatar == null) Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFAD1453), Color(0xFF421136)))), contentAlignment = Alignment.Center) {
                Text("+", fontSize = 49.sp, fontWeight = FontWeight.Light, color = Color.White)
            } else ProfileArt(avatar, Modifier.fillMaxSize())
        }
        Text(label, color = if (focused) Color.White else Color(0xFFD9CCD3), fontWeight = FontWeight.Bold, fontSize = 14.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
@Composable
private fun ProfileButton(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(50)
    Box(Modifier.clip(shape).onFocusChanged { focused = it.isFocused }
        .background(if (focused) Color(0xFFEA296B) else Color(0xCC56183C))
        .border(1.dp, if (focused) Color.White else ProfileRed.copy(alpha = .65f), shape)
        .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 16.dp, vertical = 9.dp)) {
        Text(label, color = if (!enabled) Color.Gray else Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}
