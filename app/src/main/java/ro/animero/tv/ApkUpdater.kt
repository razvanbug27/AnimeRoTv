package ro.animero.tv

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale

internal class ApkUpdater(private val activity: Activity) {
    private data class Release(val tag: String, val url: String, val size: Long, val digest: String)
    private var busy = false
    private val repo = "https://github.com/razvanbug27/AnimeRoTv/releases/download/"
    private val maxBytes = 120L * 1024 * 1024

    private fun ui(action: () -> Unit) = activity.runOnUiThread {
        if (!activity.isFinishing && !activity.isDestroyed) action()
    }
    private fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()
    private fun parts(v: String): List<Int>? {
        val s = v.removePrefix("v")
        if (!s.matches(Regex("[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}"))) return null
        return s.split('.').map { it.toInt() }
    }
    private fun newer(a: String, b: String): Boolean {
        val x = parts(a) ?: return false
        val y = parts(b) ?: return false
        for (i in 0..2) if (x[i] != y[i]) return x[i] > y[i]
        return false
    }
    private fun connection(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10000
            readTimeout = 20000
            setRequestProperty("User-Agent", "AnimeRoTV-Android")
        }

    fun check(manual: Boolean) {
        if (busy) { if (manual) toast("Actualizarea este deja verificată."); return }
        busy = true
        if (manual) toast("Verific actualizările AnimeRoTV…")
        Thread {
            val result = runCatching {
                val current = activity.packageManager.getPackageInfo(activity.packageName, 0).versionName.orEmpty()
                val c = connection("https://api.github.com/repos/razvanbug27/AnimeRoTv/releases/latest")
                val json = try {
                    require(c.responseCode == 200)
                    JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                } finally { c.disconnect() }
                val tag = json.optString("tag_name")
                if (!newer(tag, current) || json.optBoolean("draft") || json.optBoolean("prerelease")) return@runCatching null
                val assets = json.getJSONArray("assets")
                val asset = (0 until assets.length()).map { assets.getJSONObject(it) }
                    .firstOrNull { it.optString("name") == "app-debug.apk" || it.optString("name") == "AnimeRoTV.apk" }
                    ?: error("APK absent")
                val url = asset.optString("browser_download_url")
                val size = asset.optLong("size")
                val digest = asset.optString("digest").lowercase(Locale.ROOT)
                require(url == repo + tag + "/" + asset.optString("name") && size in 1..maxBytes)
                require(digest.matches(Regex("sha256:[a-f0-9]{64}")))
                Release(tag, url, size, digest.removePrefix("sha256:"))
            }
            ui {
                busy = false
                result.fold(onSuccess = { release ->
                    if (release == null) { if (manual) toast("Ai deja ultima versiune disponibilă.") }
                    else if (manual) AlertDialog.Builder(activity).setTitle("AnimeRoTV " + release.tag)
                        .setMessage("Actualizare disponibilă (" + (release.size / 1000000) + " MB). Instalarea necesită confirmarea Android.")
                        .setNegativeButton("Mai târziu", null).setPositiveButton("Descarcă") { _, _ -> download(release) }.show()
                    else toast("AnimeRoTV " + release.tag + " disponibil. Setări → Actualizare APK.")
                }, onFailure = { if (manual) toast("Nu pot verifica actualizarea oficială momentan.") })
            }
        }.start()
    }

    @Suppress("DEPRECATION")
    private fun signatures(info: PackageInfo): Set<String> {
        val values = if (Build.VERSION.SDK_INT >= 28) info.signingInfo?.apkContentsSigners else info.signatures
        return values.orEmpty().map { it.toCharsString() }.toSet()
    }

    @Suppress("DEPRECATION")
    private fun download(release: Release) {
        if (busy) return
        busy = true
        toast("Descarc și verific APK-ul…")
        Thread {
            val dir = File(activity.cacheDir, "updates")
            val file = File(dir, "AnimeRoTV.apk")
            val result = runCatching {
                dir.mkdirs()
                val c = connection(release.url)
                val md = MessageDigest.getInstance("SHA-256")
                var count = 0L
                try {
                    require(c.responseCode == 200 && c.url.protocol == "https")
                    c.inputStream.use { input -> file.outputStream().use { out ->
                        val buffer = ByteArray(65536)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            count += n
                            require(count <= release.size && count <= maxBytes)
                            md.update(buffer, 0, n)
                            out.write(buffer, 0, n)
                        }
                    } }
                } finally { c.disconnect() }
                require(count == release.size && md.digest().joinToString("") { "%02x".format(it.toInt() and 255) } == release.digest) { "Integritatea APK-ului nu corespunde." }
                val pm = activity.packageManager
                val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
                val installed = pm.getPackageInfo(activity.packageName, flags)
                val archive = pm.getPackageArchiveInfo(file.absolutePath, flags) ?: error("APK invalid.")
                require(archive.packageName == activity.packageName &&
                    PackageInfoCompat.getLongVersionCode(archive) > PackageInfoCompat.getLongVersionCode(installed)) { "Pachet sau versiune incompatibilă." }
                val certs = signatures(installed)
                require(certs.isNotEmpty() && certs == signatures(archive)) { "Semnătura APK diferă. Actualizarea a fost blocată." }
                file
            }
            if (result.isFailure) file.delete()
            ui {
                busy = false
                result.fold(onSuccess = { apk ->
                    if (Build.VERSION.SDK_INT >= 26 && !activity.packageManager.canRequestPackageInstalls()) {
                        toast("Android nu permite instalarea din această aplicație. APK verificat; instalarea nu a fost pornită.")
                    } else {
                        val uri = FileProvider.getUriForFile(activity, "ro.animero.tv.updates", apk)
                        val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        intent.clipData = ClipData.newRawUri("APK", uri)
                        runCatching { activity.startActivity(intent) }.onFailure { toast("Instalatorul Android nu este disponibil.") }
                    }
                }, onFailure = { error -> toast(error.message?.takeIf { it.startsWith("Semnătura") || it.startsWith("Integritatea") || it.startsWith("Pachet") } ?: "Descărcarea nu a putut fi verificată.") })
            }
        }.start()
    }
}
