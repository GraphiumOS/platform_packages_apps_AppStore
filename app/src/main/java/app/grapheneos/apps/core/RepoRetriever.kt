package app.grapheneos.apps.core

import android.util.Log
import app.grapheneos.apps.BuildConfig
import app.grapheneos.apps.R
import app.grapheneos.apps.util.AtomicFile2
import app.grapheneos.apps.util.getSharedPreferences
import app.grapheneos.apps.util.openConnection
import app.grapheneos.apps.util.readByteArray
import app.grapheneos.apps.util.readString
import app.grapheneos.apps.util.throwResponseCodeException
import app.grapheneos.apps.util.writeByteArray
import app.grapheneos.apps.util.writeString
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.HttpURLConnection
import java.net.HttpURLConnection.HTTP_NOT_MODIFIED
import java.net.HttpURLConnection.HTTP_OK
import java.nio.charset.StandardCharsets.UTF_8
import java.security.GeneralSecurityException

private const val TAG = "RepoRetriever"
private const val METADATA_VERSION = 1
private const val CACHE_FILE_VERSION = 2
private const val GRAPHIUM_CACHE_FILE_VERSION = 3

private const val MIN_TIMESTAMP = 1_792_550_000L
private const val GRAPHIUM_MIN_TIMESTAMP = 1_790_000_000L
private const val PUBLIC_KEY = BuildConfig.REPO_PUBLIC_KEY
private const val KEY_VERSION = BuildConfig.REPO_KEY_VERSION

private val grapheneCacheFile = AtomicFile2("repo")
private val graphiumCacheFile = AtomicFile2("repo_graphium")

private fun graphiumPublicKey(): String =
    appResources.getString(R.string.graphium_repo_public_key).trim()

private fun resolveGraphiumBaseUrl(): String? {
    val prefs = getSharedPreferences(R.string.pref_file_settings)
    val lanKey = appResources.getString(R.string.pref_key_graphium_lan_discovery)
    val lanDefault = appResources.getBoolean(R.bool.pref_def_graphium_lan_discovery)
    if (prefs.getBoolean(lanKey, lanDefault)) {
        val discovered = GraphiumLanDiscovery.discoverBaseUrl()
        if (!discovered.isNullOrBlank()) {
            return discovered.trimEnd('/')
        }
    }
    val urlKey = appResources.getString(R.string.pref_key_graphium_repo_url)
    val defaultUrl = appResources.getString(R.string.graphium_repo_default_url).trim()
    val configured = prefs.getString(urlKey, defaultUrl)?.trim().orEmpty().trimEnd('/')
    return configured.ifEmpty { null }
}

fun fetchRepo(currentRepo: Repo): Repo {
    val currentGraphene = currentRepo.grapheneSource ?: currentRepo
    val currentGraphium = currentRepo.graphiumSource

    var grapheneErr: Throwable? = null
    val updatedGraphene: Repo = try {
        fetchSingleRepo(
            baseUrl = REPO_BASE_URL,
            publicKey = PUBLIC_KEY,
            minTimestampFloor = MIN_TIMESTAMP,
            currentRepo = currentGraphene,
            cacheFile = grapheneCacheFile,
            cacheVersion = CACHE_FILE_VERSION,
            storeBaseUrl = false,
        )
    } catch (t: Throwable) {
        Log.w(TAG, "Failed to fetch GrapheneOS repo", t)
        grapheneErr = t
        currentGraphene
    }

    var graphiumErr: Throwable? = null
    var graphiumAttempted = false
    val updatedGraphium: Repo? = run {
        val pubKey = graphiumPublicKey()
        val graphiumBaseUrl = resolveGraphiumBaseUrl()
        if (pubKey.isEmpty() || graphiumBaseUrl == null) {
            currentGraphium
        } else {
            graphiumAttempted = true
            try {
                // Reset ETag if base URL switched (e.g. LAN server vs HTTPS)
                val baseChanged = currentGraphium != null && currentGraphium.baseUrl != graphiumBaseUrl
                val effectiveCurrent = if (baseChanged) {
                    createDummy(GRAPHIUM_MIN_TIMESTAMP, graphiumBaseUrl)
                } else {
                    currentGraphium ?: createDummy(GRAPHIUM_MIN_TIMESTAMP, graphiumBaseUrl)
                }
                fetchSingleRepo(
                    baseUrl = graphiumBaseUrl,
                    publicKey = pubKey,
                    minTimestampFloor = GRAPHIUM_MIN_TIMESTAMP,
                    currentRepo = effectiveCurrent,
                    cacheFile = graphiumCacheFile,
                    cacheVersion = GRAPHIUM_CACHE_FILE_VERSION,
                    storeBaseUrl = true,
                )
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to fetch GraphiumOS repo from $graphiumBaseUrl", t)
                graphiumErr = t
                currentGraphium
            }
        }
    }

    // Only fail the overall refresh if every attempted repository failed
    if (grapheneErr != null && (!graphiumAttempted || graphiumErr != null)) {
        throw grapheneErr
    }

    if (updatedGraphene === currentGraphene && updatedGraphium === currentGraphium) {
        return currentRepo
    }

    return Repo.merge(updatedGraphene, updatedGraphium)
}

private fun fetchSingleRepo(
    baseUrl: String,
    publicKey: String,
    minTimestampFloor: Long,
    currentRepo: Repo,
    cacheFile: AtomicFile2,
    cacheVersion: Int,
    storeBaseUrl: Boolean,
): Repo {
    val cleanBase = baseUrl.trimEnd('/')
    val url = "$cleanBase/metadata.$METADATA_VERSION.$KEY_VERSION.sjson"

    return if (!currentRepo.isDummy && currentRepo.eTag.isNotEmpty()) {
        openConnection(null, url) {
            setRequestProperty("If-None-Match", currentRepo.eTag)
        }.use { conn ->
            when (conn.v.responseCode) {
                HTTP_OK -> fetchInner(
                    conn = conn.v,
                    baseUrl = cleanBase,
                    publicKey = publicKey,
                    minTimestamp = maxOf(currentRepo.timestamp, minTimestampFloor),
                    cacheFile = cacheFile,
                    cacheVersion = cacheVersion,
                    storeBaseUrl = storeBaseUrl,
                )
                HTTP_NOT_MODIFIED -> currentRepo
                else -> throwResponseCodeException(conn.v)
            }
        }
    } else {
        openConnection(null, url, {}).use { conn ->
            if (conn.v.responseCode != HTTP_OK) {
                throwResponseCodeException(conn.v)
            }
            fetchInner(
                conn = conn.v,
                baseUrl = cleanBase,
                publicKey = publicKey,
                minTimestamp = maxOf(currentRepo.timestamp, minTimestampFloor),
                cacheFile = cacheFile,
                cacheVersion = cacheVersion,
                storeBaseUrl = storeBaseUrl,
            )
        }
    }
}

private fun fetchInner(
    conn: HttpURLConnection,
    baseUrl: String,
    publicKey: String,
    minTimestamp: Long,
    cacheFile: AtomicFile2,
    cacheVersion: Int,
    storeBaseUrl: Boolean,
): Repo {
    val eTag = conn.getHeaderField("ETag") ?: ""

    val unverifiedBytes = conn.inputStream.use {
        it.readBytes()
    }

    if (unverifiedBytes.size < 103) {
        throw GeneralSecurityException("truncated repo metadata")
    }

    // format:
    // JSON as UTF-8 string
    // 1 byte of newline
    // 100 bytes of base64 encoded signature (its real size is 74 bytes)
    // 1 byte of newline
    val unverifiedJson: ByteArray = unverifiedBytes.copyOfRange(0, unverifiedBytes.size - 102)
    val signature: String =
        unverifiedBytes.copyOfRange(unverifiedBytes.size - 101, unverifiedBytes.size - 1)
            .toString(UTF_8)

    FileVerifier(publicKey).verifySignature(unverifiedJson, signature)

    val verifiedJson = unverifiedJson
    val repo = Repo(JSONObject(verifiedJson.toString(UTF_8)), eTag, isDummy = false, baseUrl = baseUrl)

    if (repo.timestamp < minTimestamp) {
        throw GeneralSecurityException("repo downgrade ($baseUrl: ${repo.timestamp} < $minTimestamp)")
    }

    val baos = ByteArrayOutputStream(verifiedJson.size + 160)
    DataOutputStream(baos).let {
        it.writeInt(cacheVersion)
        if (storeBaseUrl) {
            it.writeString(baseUrl)
        }
        it.writeString(eTag)
        it.writeByteArray(verifiedJson)
    }

    cacheFile.write(baos.toByteArray())

    return repo
}

fun getCachedRepo(): Repo {
    val graphene = readCachedSingle(
        cacheFile = grapheneCacheFile,
        expectedVersion = CACHE_FILE_VERSION,
        defaultBaseUrl = REPO_BASE_URL,
        minTimestampFloor = MIN_TIMESTAMP,
        hasBaseUrl = false,
    )
    val graphium = readCachedSingleOrNull(
        cacheFile = graphiumCacheFile,
        expectedVersion = GRAPHIUM_CACHE_FILE_VERSION,
        minTimestampFloor = GRAPHIUM_MIN_TIMESTAMP,
    )
    return Repo.merge(graphene, graphium)
}

private fun readCachedSingle(
    cacheFile: AtomicFile2,
    expectedVersion: Int,
    defaultBaseUrl: String,
    minTimestampFloor: Long,
    hasBaseUrl: Boolean,
): Repo {
    val bytes = cacheFile.read() ?: return createDummy(minTimestampFloor, defaultBaseUrl)
    return runCatching {
        val dis = DataInputStream(ByteArrayInputStream(bytes))
        val fileVersion = dis.readInt()
        check(fileVersion <= expectedVersion)
        val baseUrl = if (hasBaseUrl) dis.readString() else defaultBaseUrl
        val eTag = dis.readString()
        val json = dis.readByteArray().toString(UTF_8)
        check(dis.available() == 0)
        if (fileVersion != expectedVersion) {
            createDummy(JSONObject(json).getLong("time"), baseUrl)
        } else {
            Repo(JSONObject(json), eTag, isDummy = false, baseUrl = baseUrl)
        }
    }.getOrElse { createDummy(minTimestampFloor, defaultBaseUrl) }
}

private fun readCachedSingleOrNull(
    cacheFile: AtomicFile2,
    expectedVersion: Int,
    minTimestampFloor: Long,
): Repo? {
    val bytes = cacheFile.read() ?: return null
    return runCatching {
        val dis = DataInputStream(ByteArrayInputStream(bytes))
        val fileVersion = dis.readInt()
        if (fileVersion != expectedVersion) return null
        val baseUrl = dis.readString()
        val eTag = dis.readString()
        val json = dis.readByteArray().toString(UTF_8)
        if (dis.available() != 0) return null
        val jo = JSONObject(json)
        if (jo.getLong("time") < minTimestampFloor) return null
        Repo(jo, eTag, isDummy = false, baseUrl = baseUrl)
    }.getOrNull()
}

// make a dummy repo to remove the need to check for null Repo everywhere
private fun createDummy(minTimestamp: Long = MIN_TIMESTAMP, baseUrl: String = REPO_BASE_URL): Repo {
    val jo = JSONObject().apply {
        put("time", maxOf(minTimestamp, 0L))
        put("packages", JSONObject())
    }
    return Repo(jo, eTag = "", isDummy = true, baseUrl = baseUrl)
}
