package com.unshoo.pixelmusic.data.provider

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import coil.imageLoader
import com.unshoo.pixelmusic.utils.AlbumArtUtils
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.TimeUnit

class SharedArtworkContentProvider : ContentProvider() {

    override fun onCreate(): Boolean {
        // Runs in the app process before Application.onCreate(), so URIs built anywhere in the
        // app are signed from the first one on.
        context?.applicationContext?.let { ctx ->
            runCatching { initSigningKey(ctx) }
                .onFailure { android.util.Log.w("SharedArtworkProvider", "Signing key unavailable", it) }
        }
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String? {
        val url = uri.getQueryParameter("url") ?: uri.toString()
        return if (url.contains(".png", ignoreCase = true)) {
            "image/png"
        } else {
            DEFAULT_CONTENT_TYPE
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") {
            throw FileNotFoundException("Shared artwork provider is read-only")
        }

        val file = resolveArtworkFile(uri)
            ?: throw FileNotFoundException("No artwork found for uri=$uri")

        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor {
        val fileDescriptor = openFile(uri, mode)
        return AssetFileDescriptor(fileDescriptor, 0, AssetFileDescriptor.UNKNOWN_LENGTH)
    }

    private fun resolveArtworkFile(uri: Uri): File? {
        val appContext = context?.applicationContext ?: return null
        val authority = authority(appContext.packageName)
        if (uri.authority != authority) return null

        val path = uri.path ?: return null
        when {
            path.startsWith("/$PATH_SONG/") -> {
                val songId = parseSongId(uri, appContext.packageName)
                if (songId != null) {
                    val file = AlbumArtUtils.ensureAlbumArtCachedFile(
                        appContext = appContext,
                        songId = songId
                    )
                    if (file?.exists() == true && file.isFile && file.canRead()) {
                        return file
                    }
                }
                val rawId = path.removePrefix("/$PATH_SONG/").substringBefore('?').substringBefore('/')
                if (rawId.isNotBlank()) {
                    val cached = File(getArtworkCacheDir(appContext), "${rawId}.jpg")
                    if (cached.exists() && cached.isFile && cached.canRead()) return cached
                }
            }
            path.startsWith("/$PATH_REMOTE") -> {
                val rawUrl = uri.getQueryParameter("url")
                    ?: path.removePrefix("/$PATH_REMOTE/").takeIf { it.isNotBlank() }
                if (!rawUrl.isNullOrBlank() && isHttpUrl(rawUrl)) {
                    // Only URIs this app built (signed) may trigger a network download; anything
                    // else (other apps, or URIs from before signing) is served from cache only.
                    val signed = isValidSignature(rawUrl, uri.getQueryParameter(SIG_PARAM))
                    return resolveRemoteArtwork(appContext, rawUrl, allowDownload = signed)
                }
            }
            path.startsWith("/$PATH_FILE") -> {
                val rawPath = uri.getQueryParameter("path")
                    ?: path.removePrefix("/$PATH_FILE/").takeIf { it.isNotBlank() }
                if (!rawPath.isNullOrBlank()) {
                    return resolveLocalArtworkFile(
                        appContext = appContext,
                        rawPath = rawPath,
                        signed = isValidSignature(rawPath, uri.getQueryParameter(SIG_PARAM))
                    )
                }
            }
        }
        return null
    }

    /**
     * The provider is exported (launchers, widgets and car hosts read artwork through it), so a
     * `file` URI must never become a way to read the app's private data. A signed URI was built
     * by this app and is served as-is; an unsigned one is only served when it resolves inside the
     * app's own cache/files dirs, outside credential/database stores, and is really an image.
     */
    private fun resolveLocalArtworkFile(appContext: Context, rawPath: String, signed: Boolean): File? {
        val file = runCatching { File(rawPath).canonicalFile }.getOrNull() ?: return null
        if (!file.exists() || !file.isFile || !file.canRead()) return null
        if (signed) return file

        val canonicalPath = file.path
        val allowedRoots = listOfNotNull(appContext.cacheDir, appContext.filesDir)
            .mapNotNull { runCatching { it.canonicalPath }.getOrNull() }
        if (allowedRoots.none { root -> canonicalPath.startsWith(root + File.separator) }) return null

        val dataDir = runCatching { File(appContext.applicationInfo.dataDir).canonicalPath }.getOrNull()
        val filesDir = runCatching { appContext.filesDir.canonicalPath }.getOrNull()
        val blockedRoots = buildList {
            dataDir?.let {
                add("$it/shared_prefs")
                add("$it/databases")
                add("$it/no_backup")
            }
            filesDir?.let {
                add("$it/datastore")
                add("$it/addons")
            }
        }
        if (blockedRoots.any { root -> canonicalPath == root || canonicalPath.startsWith("$root/") }) return null

        return file.takeIf(::looksLikeImage)
    }

    private fun resolveRemoteArtwork(appContext: Context, rawUrl: String, allowDownload: Boolean): File? {
        val cacheDir = getArtworkCacheDir(appContext)
        val hash = rawUrl.hashCode().toString() + "_" + rawUrl.takeLast(12).filter { it.isLetterOrDigit() } + ".jpg"
        val targetFile = File(cacheDir, hash)
        if (targetFile.exists() && targetFile.isFile && targetFile.length() > 0L) {
            return targetFile
        }

        // Try reading from Coil disk cache if present
        try {
            appContext.imageLoader.diskCache?.openSnapshot(rawUrl)?.use { snapshot ->
                val diskFile = snapshot.data.toFile()
                if (diskFile.exists() && diskFile.isFile && diskFile.length() > 0L) {
                    return diskFile
                }
            }
        } catch (_: Throwable) {}

        // Prevent synchronous network calls on IPC Binder thread: enqueue async background download and return null immediately
        if (allowDownload) {
            enqueueAsyncArtworkDownload(rawUrl, targetFile)
        }
        return null
    }

    private fun enqueueAsyncArtworkDownload(rawUrl: String, targetFile: File) {
        val request = Request.Builder()
            .url(rawUrl)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
            .build()
        artworkHttpClient.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: java.io.IOException) {
                // Background download failed, ignore
            }

            override fun onResponse(call: Call, response: Response) {
                val tempFile = File(targetFile.parentFile, "${targetFile.name}.tmp_${System.currentTimeMillis()}")
                try {
                    response.use { resp ->
                        if (!resp.isSuccessful) return
                        val body = resp.body ?: return
                        if (body.contentLength() > MAX_REMOTE_ARTWORK_BYTES) return
                        tempFile.outputStream().use { out ->
                            body.byteStream().use { input ->
                                val buffer = ByteArray(16 * 1024)
                                var total = 0L
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read < 0) break
                                    total += read
                                    if (total > MAX_REMOTE_ARTWORK_BYTES) {
                                        throw java.io.IOException("Artwork exceeds size limit")
                                    }
                                    out.write(buffer, 0, read)
                                }
                            }
                        }
                    }
                    if (tempFile.exists() && tempFile.length() > 0L) {
                        if (tempFile.renameTo(targetFile) || (targetFile.delete() && tempFile.renameTo(targetFile))) {
                            // Target file ready
                        } else {
                            tempFile.delete()
                        }
                    } else {
                        tempFile.delete()
                    }
                } catch (_: Exception) {
                    tempFile.delete()
                }
            }
        })
    }

    companion object {
        private const val AUTHORITY_SUFFIX = ".artwork"
        private const val PATH_SONG = "song"
        const val PATH_REMOTE = "remote"
        private const val PATH_FILE = "file"
        private const val DEFAULT_CONTENT_TYPE = "image/jpeg"
        private const val SIG_PARAM = "sig"
        private const val SIGNING_KEY_FILE = "artwork_uri_key"
        private const val MAX_REMOTE_ARTWORK_BYTES = 15L * 1024 * 1024

        @Volatile
        private var signingKey: ByteArray? = null

        /** Loads (or creates once) the per-install key used to sign file/remote artwork URIs. */
        @Synchronized
        internal fun initSigningKey(context: Context) {
            if (signingKey != null) return
            val keyFile = File(context.noBackupFilesDir, SIGNING_KEY_FILE)
            val existing = runCatching { keyFile.readBytes() }.getOrNull()
            if (existing != null && existing.size == 32) {
                signingKey = existing
                return
            }
            val fresh = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
            runCatching {
                keyFile.parentFile?.mkdirs()
                keyFile.writeBytes(fresh)
            }
            signingKey = fresh
        }

        private fun sign(value: String): String? {
            val key = signingKey ?: return null
            return runCatching {
                val mac = javax.crypto.Mac.getInstance("HmacSHA256")
                mac.init(javax.crypto.spec.SecretKeySpec(key, "HmacSHA256"))
                mac.doFinal(value.toByteArray(Charsets.UTF_8))
                    .take(16)
                    .joinToString("") { "%02x".format(it.toInt() and 0xff) }
            }.getOrNull()
        }

        private fun isValidSignature(value: String, provided: String?): Boolean {
            if (provided.isNullOrBlank()) return false
            val expected = sign(value) ?: return false
            return java.security.MessageDigest.isEqual(
                expected.toByteArray(Charsets.UTF_8),
                provided.toByteArray(Charsets.UTF_8)
            )
        }

        private fun isHttpUrl(value: String): Boolean =
            value.startsWith("https://", ignoreCase = true) || value.startsWith("http://", ignoreCase = true)

        private fun looksLikeImage(file: File): Boolean {
            val header = ByteArray(12)
            val read = runCatching { file.inputStream().use { it.read(header) } }.getOrDefault(-1)
            if (read < 4) return false
            fun b(i: Int) = header[i].toInt() and 0xff
            return (b(0) == 0xFF && b(1) == 0xD8 && b(2) == 0xFF) || // JPEG
                (b(0) == 0x89 && b(1) == 0x50 && b(2) == 0x4E && b(3) == 0x47) || // PNG
                (b(0) == 0x47 && b(1) == 0x49 && b(2) == 0x46) || // GIF
                (b(0) == 0x42 && b(1) == 0x4D) || // BMP
                (read >= 12 && b(0) == 0x52 && b(1) == 0x49 && b(2) == 0x46 && b(3) == 0x46 &&
                    b(8) == 0x57 && b(9) == 0x45 && b(10) == 0x42 && b(11) == 0x50) || // WEBP
                (read >= 12 && b(4) == 0x66 && b(5) == 0x74 && b(6) == 0x79 && b(7) == 0x70) // HEIF/AVIF
        }

        private val artworkHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(12, TimeUnit.SECONDS)
                .build()
        }

        private fun getArtworkCacheDir(context: Context): File {
            val dir = File(context.cacheDir, "shared_artwork")
            if (!dir.exists()) dir.mkdirs()
            return dir
        }

        fun authority(packageName: String): String = packageName + AUTHORITY_SUFFIX

        fun buildSongUri(
            context: Context,
            songId: Long,
            cacheBustToken: String? = null
        ): Uri = buildSongUri(context.packageName, songId, cacheBustToken)

        internal fun buildSongUri(
            packageName: String,
            songId: Long,
            cacheBustToken: String? = null
        ): Uri {
            return Uri.parse(buildSongUriString(packageName, songId, cacheBustToken))
        }

        internal fun buildSongUriString(
            packageName: String,
            songId: Long,
            cacheBustToken: String? = null
        ): String {
            val baseUri = "content://${authority(packageName)}/$PATH_SONG/$songId"
            return cacheBustToken
                ?.takeIf { it.isNotBlank() }
                ?.let { "$baseUri?t=$it" }
                ?: baseUri
        }

        fun buildRemoteUri(
            packageName: String,
            remoteUrl: String
        ): Uri {
            val sig = sign(remoteUrl)?.let { "&$SIG_PARAM=$it" }.orEmpty()
            return Uri.parse("content://${authority(packageName)}/$PATH_REMOTE?url=${Uri.encode(remoteUrl)}$sig")
        }

        fun buildFileUri(
            packageName: String,
            file: File
        ): Uri {
            val path = file.absolutePath
            val sig = sign(path)?.let { "&$SIG_PARAM=$it" }.orEmpty()
            return Uri.parse("content://${authority(packageName)}/$PATH_FILE?path=${Uri.encode(path)}$sig")
        }

        fun unwrapRemoteUrl(uriString: String?): String? {
            if (uriString.isNullOrBlank()) return null
            var current: String = uriString
            var depth = 0
            while (current.startsWith("content://") && (current.contains("/$PATH_REMOTE") || current.contains("/remote")) && depth < 5) {
                val rawUrl = if (current.contains("url=")) {
                    val encoded = current.substringAfter("url=").substringBefore('&')
                    runCatching { java.net.URLDecoder.decode(encoded, "UTF-8") }.getOrNull()
                } else {
                    val pathPart = current.substringAfter("/remote/").substringAfter("/$PATH_REMOTE/").substringBefore('?')
                    if (pathPart.isNotBlank() && pathPart != current) {
                        runCatching { java.net.URLDecoder.decode(pathPart, "UTF-8") }.getOrNull()
                    } else null
                }
                if (rawUrl.isNullOrBlank() || rawUrl == current) break
                current = rawUrl
                depth++
            }
            return current
        }

        internal fun parseSongId(uri: Uri, packageName: String? = null): Long? {
            return parseSongId(uri.toString(), packageName)
        }

        internal fun parseSongId(uriString: String, packageName: String? = null): Long? {
            val expectedPrefix = packageName
                ?.let(::authority)
                ?.let { "content://$it/$PATH_SONG/" }

            if (expectedPrefix != null && !uriString.startsWith(expectedPrefix)) {
                return null
            }

            val basePrefix = expectedPrefix ?: run {
                val authoritySeparator = "://"
                val schemeSplit = uriString.indexOf(authoritySeparator)
                if (schemeSplit < 0) return null
                val pathStart = uriString.indexOf('/', schemeSplit + authoritySeparator.length)
                if (pathStart < 0) return null
                val pathPrefix = uriString.substring(pathStart)
                if (!pathPrefix.startsWith("/$PATH_SONG/")) return null
                uriString.substring(0, pathStart) + "/$PATH_SONG/"
            }

            val songIdSegment = uriString
                .removePrefix(basePrefix)
                .substringBefore('?')
                .substringBefore('/')

            if (songIdSegment.isBlank()) {
                return null
            }
            return songIdSegment.toLongOrNull()
        }
    }
}
