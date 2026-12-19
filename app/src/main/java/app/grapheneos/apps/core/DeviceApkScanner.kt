package app.grapheneos.apps.core

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipInputStream

data class DeviceApkItem(
    val id: String,
    val title: String,
    val packageName: String,
    val versionName: String,
    val sizeBytes: Long,
    val apkFiles: List<File>,
    val icon: Drawable?,
    val sourceLabel: String,
    val isInstalling: Boolean = false,
)

object DeviceApkScanner {
    suspend fun scan(context: Context): List<DeviceApkItem> = withContext(Dispatchers.IO) {
        val bundledDir = ensureBundledExtracted(context)
        val roots = buildList {
            if (bundledDir != null) add(bundledDir)
            val ext = Environment.getExternalStorageDirectory()
            if (ext != null) {
                add(File(ext, Environment.DIRECTORY_DOWNLOADS))
                add(File(ext, "Downloads"))
            }
        }.filter { it.isDirectory }

        val pm = context.packageManager
        val results = mutableListOf<DeviceApkItem>()
        val seenPaths = HashSet<String>()

        for (root in roots) {
            val sourceLabel = if (bundledDir != null && root.absolutePath == bundledDir.absolutePath) {
                "Bundled"
            } else {
                "Downloads"
            }
            val children = root.listFiles() ?: continue
            for (child in children) {
                if (child.isFile && child.name.endsWith(".apk", ignoreCase = true)) {
                    if (!seenPaths.add(child.canonicalPath)) continue
                    parseApkGroup(pm, listOf(child), child.nameWithoutExtension, sourceLabel)
                        ?.let { results.add(it) }
                } else if (child.isDirectory) {
                    val splitApks = child.listFiles()
                        ?.filter { it.isFile && it.name.endsWith(".apk", ignoreCase = true) }
                        ?.sortedBy { if (it.name == "base.apk") "" else it.name }
                        .orEmpty()
                    if (splitApks.isNotEmpty()) {
                        val baseApk = splitApks.firstOrNull { it.name == "base.apk" }
                        if (baseApk != null) {
                            if (!seenPaths.add(child.canonicalPath)) continue
                            parseApkGroup(pm, splitApks, child.name, sourceLabel)
                                ?.let { results.add(it) }
                        } else {
                            for (apk in splitApks) {
                                if (!seenPaths.add(apk.canonicalPath)) continue
                                parseApkGroup(pm, listOf(apk), apk.nameWithoutExtension, sourceLabel)
                                    ?.let { results.add(it) }
                            }
                        }
                    }
                }
            }
        }
        results.sortedBy { it.title.lowercase() }
    }

    private fun parseApkGroup(
        pm: PackageManager,
        apks: List<File>,
        fallbackTitle: String,
        sourceLabel: String,
    ): DeviceApkItem? {
        val primary = apks.firstOrNull { it.name == "base.apk" } ?: apks.first()
        val info = pm.getPackageArchiveInfo(
            primary.absolutePath,
            PackageManager.PackageInfoFlags.of(0)
        )
        val appInfo = info?.applicationInfo?.apply {
            sourceDir = primary.absolutePath
            publicSourceDir = primary.absolutePath
        }
        val label = appInfo?.let { runCatching { pm.getApplicationLabel(it).toString() }.getOrNull() }
            ?: fallbackTitle
        val icon = appInfo?.let { runCatching { pm.getApplicationIcon(it) }.getOrNull() }
        val pkgName = info?.packageName ?: fallbackTitle
        val version = info?.versionName ?: info?.longVersionCode?.toString() ?: "APK"
        val totalSize = apks.sumOf { it.length() }

        return DeviceApkItem(
            id = primary.absolutePath,
            title = label,
            packageName = pkgName,
            versionName = version,
            sizeBytes = totalSize,
            apkFiles = apks,
            icon = icon,
            sourceLabel = sourceLabel,
        )
    }

    private fun ensureBundledExtracted(context: Context): File? {
        val zipFile = File("/product/etc/graphium_apps.zip")
        if (!zipFile.isFile) return null
        val outDir = File(context.cacheDir, "bundled_graphium_apps")
        val marker = File(outDir, ".extracted")
        if (marker.isFile) return outDir
        outDir.deleteRecursively()
        outDir.mkdirs()
        return try {
            ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.endsWith(".apk")) {
                        val dest = File(outDir, entry.name)
                        if (dest.canonicalPath.startsWith(outDir.canonicalPath + File.separator)) {
                            dest.parentFile?.mkdirs()
                            dest.outputStream().use { out -> zis.copyTo(out) }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            marker.outputStream().use { it.write(ByteArray(0)) }
            outDir
        } catch (_: Exception) {
            null
        }
    }
}
