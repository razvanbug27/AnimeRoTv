package ro.animero.tv

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal data class OfficialTvRelease(val version: String, val page: String, val notes: String, val published: String)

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
        check((0 until assets.length()).any { i ->
            val a = assets.getJSONObject(i)
            val name = a.optString("name")
            name.endsWith(".apk", ignoreCase = true) && a.optString("browser_download_url") == prefix + name
        })
        return OfficialTvRelease(tag.removePrefix("v"), "https://github.com/razvanbug27/AnimeRoTv/releases/tag/" + tag,
            json.optString("body").take(2500), json.optString("published_at").take(30))
    } finally { connection.disconnect() }
}
