package app.lody.android.chat

import android.content.Context
import app.lody.android.BackendEnvironment
import coil3.annotation.ExperimentalCoilApi
import coil3.disk.DiskCache
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import okio.Path.Companion.toOkioPath
import java.io.File
import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * Isolated 400 MiB Coil [DiskCache] for session media (`cacheDir/media-cache`), keeping video
 * files separate from `cacheDir/images` so videos never evict avatars or chat images.
 */
@OptIn(ExperimentalCoilApi::class)
internal object SessionVideoCache {
    private const val MAX_SIZE_BYTES = 400L * 1024 * 1024

    @Volatile
    private var instance: DiskCache? = null
    private val lock = Any()

    private val _readyKeys = MutableStateFlow<Set<String>>(emptySet())
    val readyKeys: StateFlow<Set<String>> = _readyKeys.asStateFlow()

    fun markReady(key: String) {
        _readyKeys.update { current -> if (key in current) current else current + key }
    }

    fun isReady(key: String): Boolean = key in _readyKeys.value

    fun plaintextVideoKey(
        accountId: String,
        workspaceId: String,
        storageSessionId: String,
        fileId: String,
    ): String = "pv_${sha256Parts(accountId, workspaceId, storageSessionId, fileId)}"

    fun e2eeCoverMemoryKey(
        accountId: String,
        workspaceId: String,
        storageSessionId: String,
        fileId: String,
    ): String = "em_${sha256Parts(accountId, workspaceId, storageSessionId, fileId)}"

    private fun cacheDir(context: Context): File =
        context.applicationContext.cacheDir.resolve("media-cache" + BackendEnvironment.storageSuffix)

    internal fun diskCache(context: Context): DiskCache {
        instance?.let { return it }
        return synchronized(lock) {
            instance ?: DiskCache.Builder()
                .directory(cacheDir(context).toOkioPath())
                .maxSizeBytes(MAX_SIZE_BYTES)
                .build()
                .also { instance = it }
        }
    }

    fun openSnapshot(context: Context, key: String): DiskCache.Snapshot? =
        diskCache(context).openSnapshot(key)

    fun openEditor(context: Context, key: String): DiskCache.Editor? =
        diskCache(context).openEditor(key)

    fun remove(context: Context, key: String): Boolean =
        diskCache(context).remove(key)

    fun clear(context: Context) {
        _readyKeys.value = emptySet()
        synchronized(lock) {
            val current = instance
            if (current != null) {
                current.clear()
            } else {
                runCatching { cacheDir(context).deleteRecursively() }
            }
        }
    }

    private fun sha256Parts(vararg parts: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val lenBuf = ByteBuffer.allocate(4)
        for (part in parts) {
            val bytes = part.toByteArray(Charsets.UTF_8)
            lenBuf.clear()
            lenBuf.putInt(bytes.size)
            digest.update(lenBuf.array())
            digest.update(bytes)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
