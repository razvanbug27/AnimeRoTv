package ro.animero.tv

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal data class OfficialTvRelease(val version: String, val page: String, val notes: String, val published: String, val apkUrl: String, val apkSize: Long, val sha256: String)

internal fun isNewerTvVersion(candidate: String, installed: String): Boolean {
    fun parts(value: String): List<Int>? {
        val clean = value.removePrefix("v")
        if (!Regex("""\d+\.\d+\.\d+""").matches(clean)) return null
        return clean.split(".").map { it.toIntOrNull() ?: return null }
    }
    val left = parts(candidate) ?: return false
    val right = parts(installed) ?: return false
    for (i in 0..2) if (left[i] != right[i]) return left[i] > right[i]
    return false
}
internal fun fetchOfficialTvRelease(): OfficialTvRelease {
    val connection = URL("https://api.github.com/repos/razvanbug27/AnimeRoTv/releases/latest").openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 8000
        connection.readTimeout = 8000
        connection.instanceFollowRedirects = false
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "AnimeRoTV-AndroidTV")
        check(connection.responseCode == 200)
        val buffer = java.io.ByteArrayOutputStream()
        connection.inputStream.use { stream ->
            val bytes = ByteArray(4096)
            while (true) {
                val n = stream.read(bytes)
                if (n < 0) break
                check(buffer.size() + n <= 1024 * 1024)
                buffer.write(bytes, 0, n)
            }
        }
        val json = JSONObject(buffer.toString("UTF-8"))
        check(!json.optBoolean("draft") && !json.optBoolean("prerelease"))
        val tag = json.getString("tag_name")
        check(Regex("""v?\d+\.\d+\.\d+""").matches(tag))
        val assets = json.getJSONArray("assets")
        val prefix = "https://github.com/razvanbug27/AnimeRoTv/releases/download/" + tag + "/"
        val asset = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { a ->
            val name = a.optString("name")
            Regex("""[A-Za-z0-9._-]+\.apk""", RegexOption.IGNORE_CASE).matches(name) &&
                a.optString("browser_download_url") == prefix + name &&
                a.optString("state") == "uploaded" &&
                a.optLong("size") in 1L..MAX_UPDATE_BYTES &&
                Regex("""sha256:[0-9a-fA-F]{64}""").matches(a.optString("digest"))
        } ?: error("Versiunea oficială nu conține un APK verificabil.")
        return OfficialTvRelease(tag.removePrefix("v"), "https://github.com/razvanbug27/AnimeRoTv/releases/tag/" + tag,
            json.optString("body").take(2500), json.optString("published_at").take(30),
            asset.getString("browser_download_url"), asset.getLong("size"), asset.getString("digest").removePrefix("sha256:").lowercase(java.util.Locale.ROOT))
    } finally { connection.disconnect() }
}


private const val MAX_UPDATE_BYTES = 250L * 1024 * 1024

// Downloads only an official release asset into private application cache.
internal fun downloadOfficialTvApk(
    context: android.content.Context, release: OfficialTvRelease,
    cancelled: () -> Boolean, progress: (Int) -> Unit
): java.io.File {
    val directory = java.io.File(context.cacheDir, "tv-updates")
    check(directory.isDirectory || directory.mkdirs())
    val temporary = java.io.File(directory, "update-" + java.util.UUID.randomUUID() + ".part.apk")
    val output = java.io.File(directory, "update-" + release.version + ".apk")
    var url = URL(release.apkUrl)
    var connection: HttpURLConnection? = null
    try {
        for (hop in 0..5) {
            check(!cancelled()) { "Descărcare anulată." }
            check(url.protocol == "https" && url.userInfo == null && (url.port == -1 || url.port == 443))
            check(url.host == "github.com" || url.host == "release-assets.githubusercontent.com" || url.host == "objects.githubusercontent.com")
            val current = url.openConnection() as HttpURLConnection
            connection = current
            current.instanceFollowRedirects = false
            current.connectTimeout = 15000
            current.readTimeout = 20000
            current.setRequestProperty("User-Agent", "AnimeRoTV-AndroidTV")
            val code = current.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = current.getHeaderField("Location") ?: error("Răspuns de descărcare invalid.")
                url = URL(url, location)
                current.disconnect()
                connection = null
                continue
            }
            check(code == 200) { "Descărcarea nu este disponibilă." }
            val hash = java.security.MessageDigest.getInstance("SHA-256")
            var total = 0L
            var previous = -1
            current.inputStream.use { input ->
                temporary.outputStream().buffered().use { out ->
                    val buffer = ByteArray(65536)
                    while (true) {
                        check(!cancelled()) { "Descărcare anulată." }
                        val size = input.read(buffer)
                        if (size < 0) break
                        total += size
                        check(total <= release.apkSize && total <= MAX_UPDATE_BYTES) { "Dimensiune APK invalidă." }
                        hash.update(buffer, 0, size)
                        out.write(buffer, 0, size)
                        val percent = (total * 100 / release.apkSize).toInt()
                        if (percent != previous) { previous = percent; progress(percent) }
                    }
                }
            }
            check(total == release.apkSize) { "Descărcare incompletă." }
            val digest = hash.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
            check(digest == release.sha256) { "Integritatea APK-ului nu a putut fi confirmată." }
            validateTvUpdateApk(context, temporary, release.version)
            check(!cancelled()) { "Descărcare anulată." }
            check(!output.exists() || output.delete())
            check(temporary.renameTo(output)) { "APK-ul nu a putut fi salvat." }
            return output
        }
        error("Prea multe redirecționări de descărcare.")
    } finally {
        connection?.disconnect()
        temporary.delete()
    }
}

@Suppress("DEPRECATION")
internal fun validateTvUpdateApk(context: android.content.Context, file: java.io.File, version: String) {
    val pm = context.packageManager
    val flags = if (android.os.Build.VERSION.SDK_INT >= 28) android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
        else android.content.pm.PackageManager.GET_SIGNATURES
    val installed = pm.getPackageInfo(context.packageName, flags)
    val candidate = pm.getPackageArchiveInfo(file.absolutePath, flags) ?: error("Fișierul nu este un APK valid.")
    check(candidate.packageName == context.packageName && candidate.versionName == version) { "Identitatea sau versiunea APK nu corespunde." }
    val oldCode = if (android.os.Build.VERSION.SDK_INT >= 28) installed.longVersionCode else installed.versionCode.toLong()
    val newCode = if (android.os.Build.VERSION.SDK_INT >= 28) candidate.longVersionCode else candidate.versionCode.toLong()
    check(newCode > oldCode && isNewerTvVersion(version, installed.versionName.orEmpty())) { "APK-ul nu este mai nou." }
    fun certs(info: android.content.pm.PackageInfo): Set<String> {
        val signatures = if (android.os.Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
        return signatures.orEmpty().map { it.toCharsString() }.toSet()
    }
    val trusted = certs(installed)
    check(trusted.isNotEmpty() && trusted == certs(candidate)) { "APK-ul are altă semnătură decât aplicația instalată." }
}
