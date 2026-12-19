package app.grapheneos.apps.core

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class TrackedReleaseItem(
    val id: String,
    val title: String,
    val sourceUrl: String,
    val packageName: String?,
    val isDefault: Boolean,
    val latestVersion: String? = null,
    val downloadUrl: String? = null,
    val installedVersion: String? = null,
    val iconUrl: String? = null,
    val iconDrawable: Drawable? = null,
    val error: String? = null,
    val isBusy: Boolean = false,
)

class GitHubRepoTracker(private val context: Context) {
    private val prefs = context.getSharedPreferences("github_releases", Context.MODE_PRIVATE)

    companion object {
        private const val KEY_CUSTOM_REPOS = "custom_repos"
        private const val ID_AURORA = "builtin:aurora"
        private const val ID_FDROID = "builtin:fdroid"
    }

    fun getConfiguredItems(): List<TrackedReleaseItem> {
        val defaults = listOf(
            TrackedReleaseItem(
                id = ID_AURORA,
                title = "Aurora Store",
                sourceUrl = "https://f-droid.org/packages/com.aurora.store",
                packageName = "com.aurora.store",
                isDefault = true,
                installedVersion = installedVersionName("com.aurora.store"),
                iconDrawable = resolveAppIcon("com.aurora.store", "AuroraStore.apk"),
            ),
            TrackedReleaseItem(
                id = ID_FDROID,
                title = "F-Droid",
                sourceUrl = "https://f-droid.org/F-Droid.apk",
                packageName = "org.fdroid.fdroid",
                isDefault = true,
                installedVersion = installedVersionName("org.fdroid.fdroid"),
                iconDrawable = resolveAppIcon("org.fdroid.fdroid", "F-Droid.apk"),
            ),
        )
        val customRepos = prefs.getStringSet(KEY_CUSTOM_REPOS, emptySet()).orEmpty()
            .sorted()
            .map { entry ->
                if (entry.startsWith("gl:")) {
                    val path = entry.removePrefix("gl:")
                    TrackedReleaseItem(
                        id = entry,
                        title = path.substringAfterLast('/'),
                        sourceUrl = "https://gitlab.com/$path/-/releases",
                        packageName = null,
                        isDefault = false,
                        iconUrl = null,
                    )
                } else {
                    val slug = entry.removePrefix("gh:")
                    val owner = slug.substringBefore('/')
                    TrackedReleaseItem(
                        id = "gh:$slug",
                        title = slug.substringAfter('/'),
                        sourceUrl = "https://github.com/$slug/releases",
                        packageName = null,
                        isDefault = false,
                        iconUrl = "https://github.com/$owner.png?size=128",
                    )
                }
            }
        return defaults + customRepos
    }

    fun addGitHubLink(input: String): String? {
        val entry = parseRepoEntry(input) ?: return null
        val set = prefs.getStringSet(KEY_CUSTOM_REPOS, emptySet()).orEmpty().toMutableSet()
        set.add(entry)
        prefs.edit().putStringSet(KEY_CUSTOM_REPOS, set).apply()
        return entry
    }

    fun removeItem(item: TrackedReleaseItem) {
        if (item.isDefault) return
        val set = prefs.getStringSet(KEY_CUSTOM_REPOS, emptySet()).orEmpty().toMutableSet()
        set.remove(item.id)
        set.remove(item.id.removePrefix("gh:"))
        prefs.edit().putStringSet(KEY_CUSTOM_REPOS, set).apply()
    }

    suspend fun refreshAll(items: List<TrackedReleaseItem>): List<TrackedReleaseItem> =
        withContext(Dispatchers.IO) {
            items.map { item -> refreshSingle(item) }
        }

    private fun refreshSingle(item: TrackedReleaseItem): TrackedReleaseItem {
        return try {
            when (item.id) {
                ID_AURORA -> {
                    val json = JSONObject(fetchText("https://f-droid.org/api/v1/packages/com.aurora.store"))
                    val vc = json.getInt("suggestedVersionCode")
                    item.copy(
                        latestVersion = "v$vc",
                        downloadUrl = "https://f-droid.org/repo/com.aurora.store_$vc.apk",
                        installedVersion = installedVersionName("com.aurora.store"),
                        error = null,
                    )
                }
                ID_FDROID -> {
                    val json = JSONObject(fetchText("https://f-droid.org/api/v1/packages/org.fdroid.fdroid"))
                    val vc = json.getInt("suggestedVersionCode")
                    item.copy(
                        latestVersion = "v$vc",
                        downloadUrl = "https://f-droid.org/F-Droid.apk",
                        installedVersion = installedVersionName("org.fdroid.fdroid"),
                        error = null,
                    )
                }
                else -> {
                    if (item.id.startsWith("gl:")) {
                        val path = item.id.removePrefix("gl:")
                        val encoded = URLEncoder.encode(path, "UTF-8")
                        val releases = JSONArray(fetchText("https://gitlab.com/api/v4/projects/$encoded/releases"))
                        if (releases.length() == 0) {
                            return item.copy(error = "No releases found")
                        }
                        val latest = releases.getJSONObject(0)
                        val tag = latest.optString("tag_name", "latest")
                        val links = latest.optJSONObject("assets")?.optJSONArray("links")
                        var apkUrl: String? = null
                        if (links != null) {
                            for (i in 0 until links.length()) {
                                val link = links.getJSONObject(i)
                                val url = link.optString("direct_asset_url")
                                    .ifEmpty { link.optString("url") }
                                val name = link.optString("name")
                                if (url.endsWith(".apk", ignoreCase = true) ||
                                    name.endsWith(".apk", ignoreCase = true)
                                ) {
                                    apkUrl = url
                                    break
                                }
                            }
                        }
                        item.copy(
                            latestVersion = tag,
                            downloadUrl = apkUrl,
                            error = if (apkUrl == null) "No .apk asset in latest release" else null,
                        )
                    } else {
                        val slug = item.id.removePrefix("gh:")
                        val json = JSONObject(fetchText("https://api.github.com/repos/$slug/releases/latest"))
                        val tag = json.optString("tag_name", "latest")
                        val assets = json.optJSONArray("assets")
                        var apkUrl: String? = null
                        if (assets != null) {
                            for (i in 0 until assets.length()) {
                                val asset = assets.getJSONObject(i)
                                val name = asset.optString("name")
                                if (name.endsWith(".apk", ignoreCase = true)) {
                                    apkUrl = asset.optString("browser_download_url")
                                    break
                                }
                            }
                        }
                        item.copy(
                            latestVersion = tag,
                            downloadUrl = apkUrl,
                            error = if (apkUrl == null) "No .apk asset in latest release" else null,
                        )
                    }
                }
            }
        } catch (e: Exception) {
            item.copy(error = e.message ?: "Failed to check release")
        }
    }

    suspend fun downloadApk(item: TrackedReleaseItem): File = withContext(Dispatchers.IO) {
        val url = item.downloadUrl ?: throw IllegalStateException("No download URL")
        val dir = File(context.cacheDir, "external_apks").apply { mkdirs() }
        val file = File(dir, "${item.id.replace(':', '_').replace('/', '_')}.apk")
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 60_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "GraphiumAppStore/1.0")
        }
        conn.inputStream.use { input ->
            file.outputStream().use { out -> input.copyTo(out) }
        }
        file
    }

    private fun resolveAppIcon(pkg: String, apkName: String): Drawable? {
        val pm = context.packageManager
        runCatching { return pm.getApplicationIcon(pkg) }
        val file = File(context.cacheDir, "bundled_graphium_apps/$apkName")
        if (file.isFile) {
            runCatching {
                val info = pm.getPackageArchiveInfo(
                    file.absolutePath,
                    PackageManager.PackageInfoFlags.of(0)
                )
                info?.applicationInfo?.apply {
                    sourceDir = file.absolutePath
                    publicSourceDir = file.absolutePath
                }?.loadIcon(pm)
            }.getOrNull()?.let { return it }
        }
        return null
    }

    private fun installedVersionName(pkg: String): String? {
        return try {
            val info = context.packageManager.getPackageInfo(
                pkg,
                PackageManager.PackageInfoFlags.of(0)
            )
            info.versionName ?: info.longVersionCode.toString()
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    private fun fetchText(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "GraphiumAppStore/1.0")
            setRequestProperty("Accept", "application/json")
        }
        return conn.inputStream.bufferedReader().use { it.readText() }
    }

    private fun parseRepoEntry(raw: String): String? {
        val trimmed = raw.trim().removeSuffix("/")
        val glRegex = Regex("""^(?:https?://)?(?:www\.)?gitlab\.com/(.+?)(?:/-/.*)?$""")
        glRegex.matchEntire(trimmed)?.let { match ->
            val path = match.groupValues[1].removeSuffix(".git").trim('/')
            if (path.contains('/')) return "gl:$path"
        }
        val ghRegex = Regex("""^(?:https?://)?(?:www\.)?github\.com/([^/\s]+)/([^/\s]+)(?:/.*)?$""")
        ghRegex.matchEntire(trimmed)?.let { match ->
            return "gh:${match.groupValues[1]}/${match.groupValues[2].removeSuffix(".git")}"
        }
        val simple = Regex("""^([^/\s]+)/([^/\s]+)$""").matchEntire(trimmed)
        return simple?.let { "gh:${it.groupValues[1]}/${it.groupValues[2]}" }
    }
}
