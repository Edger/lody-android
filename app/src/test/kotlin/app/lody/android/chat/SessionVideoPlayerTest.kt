package app.lody.android.chat

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import app.lody.android.images.LocalVideoCoverRequest
import app.lody.android.images.LocalVideoDurationCache
import app.lody.android.images.LocalVideoFrameFetcher
import app.lody.android.runtime.MessageAttachment
import app.lody.android.runtime.RuntimeScope
import coil3.ImageLoader
import coil3.request.CachePolicy
import coil3.request.Options
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [34])
class SessionVideoPlayerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        LocalVideoDurationCache.clear()
        SessionFiles.clearCache(context)
    }

    @Test
    fun formatVideoDurationHandlesBadgeAndPlayerFormats() {
        assertEquals("0:23", formatVideoDuration(23_000L))
        assertEquals("1:42", formatVideoDuration(102_000L))
        assertEquals("00:12", formatVideoDuration(12_000L, zeroPadMinutes = true))
        assertEquals("01:23", formatVideoDuration(83_000L, zeroPadMinutes = true))
        assertEquals("1:02:03", formatVideoDuration(3_723_000L, zeroPadMinutes = true))
        assertEquals("0:00", formatVideoDuration(-500L))
    }

    @Test
    fun formatPlaybackSpeedAndBadgeExtension() {
        assertEquals("0.5x", formatPlaybackSpeed(0.5f))
        assertEquals("1.0x", formatPlaybackSpeed(1.0f))
        assertEquals("1.25x", formatPlaybackSpeed(1.25f))
        assertEquals("2.0x", formatPlaybackSpeed(2.0f))

        assertEquals("MP4", resolveVideoBadgeExtension("7789.mp4", null))
        assertEquals("MOV", resolveVideoBadgeExtension("clip", "video/quicktime"))
        assertEquals("MKV", resolveVideoBadgeExtension("movie", "video/x-matroska"))
    }

    @Test
    fun playerScreenPhaseAndReplayStateMachine() {
        assertEquals(
            VideoPlayerScreenPhase.Downloading,
            resolveVideoPlayerScreenPhase(isLocal = false, downloadState = AutoRefreshState.Loading, hasPlaybackError = false),
        )
        assertEquals(
            VideoPlayerScreenPhase.PermanentError,
            resolveVideoPlayerScreenPhase(
                isLocal = false,
                downloadState = AutoRefreshState.Failed(SessionFileError.Unavailable, retryable = false),
                hasPlaybackError = false,
            ),
        )
        assertEquals(
            VideoPlayerScreenPhase.RetryableDownloadError,
            resolveVideoPlayerScreenPhase(
                isLocal = false,
                downloadState = AutoRefreshState.Failed(SessionFileError.Download, retryable = true),
                hasPlaybackError = false,
            ),
        )
        assertEquals(
            VideoPlayerScreenPhase.PlaybackFailed,
            resolveVideoPlayerScreenPhase(
                isLocal = false,
                downloadState = AutoRefreshState.Ready(File("demo.mp4")),
                hasPlaybackError = true,
            ),
        )
        assertEquals(
            VideoPlayerScreenPhase.Ready,
            resolveVideoPlayerScreenPhase(
                isLocal = true,
                downloadState = null,
                hasPlaybackError = false,
            ),
        )
        assertEquals(
            VideoPlayerScreenPhase.PlaybackFailed,
            resolveVideoPlayerScreenPhase(
                isLocal = true,
                downloadState = null,
                hasPlaybackError = true,
            ),
        )

        assertEquals(VideoControlAction.Replay, nextReplayOrToggleAction(Player.STATE_ENDED, isPlaying = false))
        assertEquals(VideoControlAction.Replay, nextReplayOrToggleAction(Player.STATE_ENDED, isPlaying = true))
        assertEquals(VideoControlAction.Pause, nextReplayOrToggleAction(Player.STATE_READY, isPlaying = true))
        assertEquals(VideoControlAction.Play, nextReplayOrToggleAction(Player.STATE_READY, isPlaying = false))
    }

    @Test
    fun scrubberMathClampsFractionsAndPositions() {
        assertEquals(0f, computeScrubberFraction(10f, 0f), 0.0001f)
        assertEquals(0f, computeScrubberFraction(-20f, 200f), 0.0001f)
        assertEquals(0.5f, computeScrubberFraction(100f, 200f), 0.0001f)
        assertEquals(1f, computeScrubberFraction(300f, 200f), 0.0001f)

        assertEquals(0L, computeScrubberPositionMs(0.5f, 0L))
        assertEquals(0L, computeScrubberPositionMs(-0.2f, 10_000L))
        assertEquals(5_000L, computeScrubberPositionMs(0.5f, 10_000L))
        assertEquals(10_000L, computeScrubberPositionMs(1.5f, 10_000L))
    }

    @Test
    fun resolveLocalShareRouteDistinguishesFileAndContentUris() {
        assertEquals(LocalShareRoute.CopyToSessionFiles, resolveLocalShareRoute("file"))
        assertEquals(LocalShareRoute.DirectContentUri, resolveLocalShareRoute("content"))
        assertEquals(LocalShareRoute.DirectContentUri, resolveLocalShareRoute(null))
    }

    @Test
    fun sessionFileOpenerRoutesDownloadableVideoAndBlocksPendingVideo() {
        val opener = SessionFileOpener(
            context = context,
            coroutines = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            reader = { _, _, _, dir -> File(dir, "demo.mp4") },
            scope = RuntimeScope("acc", "ws"),
            sessionId = "s1",
        )
        val pending = SessionFileRef("f1", "clip.mp4", transport = "computer", mimeType = "video/mp4")
        opener.open(pending)
        assertNull(opener.videoPreview)

        val ready = SessionFileRef("f2", "clip.mp4", transport = "r2", mimeType = "video/mp4")
        opener.open(ready)
        assertEquals(ready, opener.videoPreview)
        assertNull(opener.preview)
        assertTrue(opener.busy.isEmpty())
    }

    @Test
    fun pendingAttachmentPreviewAndLocalPictureGuard() {
        val videoPick = PendingAttachment(
            id = "v1",
            uri = Uri.parse("file:///cache/chat-attachments/clip.mp4"),
            name = "clip.mp4",
            mime = "video/mp4",
            size = 1024L,
            image = false,
        )
        assertTrue(videoPick.isVideo)
        val videoPreview = videoPick.preview()
        assertEquals("file:///cache/chat-attachments/clip.mp4", videoPreview.localUri)
        assertEquals("video/mp4", videoPreview.mimeType)
        assertFalse(videoPreview.image)
        assertNull(videoPreview.localPicture(0))

        val imagePick = PendingAttachment(
            id = "i1",
            uri = Uri.parse("file:///cache/chat-attachments/pic.png"),
            name = "pic.png",
            mime = "image/png",
            size = 512L,
            image = true,
        )
        val imagePreview = imagePick.preview()
        assertNotNull(imagePreview.localPicture(0))

        val pdfPick = PendingAttachment(
            id = "p1",
            uri = Uri.parse("file:///cache/chat-attachments/doc.pdf"),
            name = "doc.pdf",
            mime = "application/pdf",
            size = 512L,
            image = false,
        )
        assertFalse(pdfPick.isVideo)
        assertNull(pdfPick.preview().localUri)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun messageAttachmentMimeTypeRoundTripsThroughOutboxJson() {
        val scope = RuntimeScope("acc1", "ws1")
        val storage = object : OutboxStorage {
            val entries = mutableMapOf<String, String>()
            override fun readAll(): Map<String, String> = entries.toMap()
            override fun write(key: String, value: String) { entries[key] = value }
            override fun remove(key: String) { entries.remove(key) }
            override fun clear() { entries.clear() }
        }
        val dispatcher = UnconfinedTestDispatcher()
        val outbox = SessionOutbox(
            storage = storage,
            tasks = CoroutineScope(dispatcher),
            catalog = kotlinx.coroutines.flow.MutableStateFlow(app.lody.android.catalog.CatalogState()),
            turnQuota = { _, _ -> null },
            upload = { _, _, _ -> emptyList() },
            send = { _, _ -> app.lody.android.runtime.RuntimeResult.Sent("unknown", null) },
        )
        val record = SessionOutbox.Record(
            scope = scope,
            sessionId = "s1",
            turnId = "t1",
            text = "",
            shownText = "",
            shownReferences = emptyList(),
            quotes = emptyList(),
            files = emptyList(),
            previews = listOf(
                MessageAttachment(
                    name = "extensionless_clip",
                    image = false,
                    localUri = "content://media/external/video/12",
                    mimeType = "video/mp4",
                ),
            ),
            at = "2026-01-01T00:00:00Z",
            machineId = "m1",
            cliType = "claude",
            agentType = "claude",
            resume = null,
            role = app.lody.android.runtime.RoleSend.Inherit,
            agentConfigId = null,
            persist = true,
            phase = "unknown",
        )
        outbox.submit(record)
        val reloaded = SessionOutbox(
            storage = storage,
            tasks = CoroutineScope(dispatcher),
            catalog = kotlinx.coroutines.flow.MutableStateFlow(app.lody.android.catalog.CatalogState()),
            turnQuota = { _, _ -> null },
            upload = { _, _, _ -> emptyList() },
            send = { _, _ -> app.lody.android.runtime.RuntimeResult.Sent("unknown", null) },
        )
        val restored = reloaded.record(scope, "s1")
        assertNotNull(restored)
        assertEquals("video/mp4", restored!!.previews.single().mimeType)
        assertEquals("content://media/external/video/12", restored.previews.single().localUri)
        outbox.clear()
    }

    @Test
    fun localVideoDurationCacheEnforcesBoundsAndClears() {
        LocalVideoDurationCache.clear()
        for (i in 1..70) {
            LocalVideoDurationCache.put("content://video/$i", i * 1000L)
        }
        assertEquals(LocalVideoDurationCache.MAX_ENTRIES, LocalVideoDurationCache.size())
        assertNull(LocalVideoDurationCache.get("content://video/1"))
        assertEquals(70_000L, LocalVideoDurationCache.get("content://video/70"))

        LocalVideoDurationCache.clear()
        assertEquals(0, LocalVideoDurationCache.size())
    }

    @Test
    fun localVideoFrameFetcherRejectsDiskCacheWrites() = runTest {
        val loader = ImageLoader.Builder(context).build()
        val request = LocalVideoCoverRequest(Uri.parse("file:///nonexistent.mp4"))
        val factory = LocalVideoFrameFetcher.Factory(context)
        val fetcher = factory.create(
            data = request,
            options = Options(context = context, diskCachePolicy = CachePolicy.ENABLED),
            imageLoader = loader,
        )
        var threw = false
        try {
            fetcher.fetch()
        } catch (_: IllegalStateException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun sessionFilesClearCacheRemovesSessionFilesDirectory() {
        val dir = SessionFiles.directory(context).apply { mkdirs() }
        val file = File(dir, "secret.mp4").apply { writeText("video-bytes") }
        assertTrue(file.exists())

        SessionFiles.clearCache(context)
        assertFalse(File(context.cacheDir, "session-files").exists())
    }

    @Test
    fun scaleDownVideoBitmapCaps4kAndPreservesSmallBitmaps() {
        val fourK = Bitmap.createBitmap(3840, 2160, Bitmap.Config.ARGB_8888)
        val scaled = scaleDownVideoBitmap(fourK, 384)
        assertNotNull(scaled)
        assertEquals(384, scaled!!.width)
        assertEquals(216, scaled.height)

        val small = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
        val untouched = scaleDownVideoBitmap(small, 384)
        assertTrue(untouched === small)
    }

    @Test
    fun sessionFileErrorReadRetryableMatchesTransientVsPermanent() {
        assertTrue(SessionFileError.Download.readRetryable)
        assertFalse(SessionFileError.Unavailable.readRetryable)
        assertFalse(SessionFileError.Permission.readRetryable)
        assertFalse(SessionFileError.TooLarge.readRetryable)
        assertFalse(SessionFileError.Pending.readRetryable)
        assertFalse(SessionFileError.Invalid.readRetryable)
        assertFalse(SessionFileError.Decode.readRetryable)
    }
}
