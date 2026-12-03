package app.lody.android.home

import app.lody.android.auth.Account
import app.lody.android.auth.AuthState
import app.lody.android.auth.Workspace
import app.lody.android.auth.WorkspaceContentMode
import app.lody.android.catalog.CatalogState
import app.lody.android.catalog.ConnectionPhase
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeSyncStateTest {
    private val plaintext = Workspace("w", "Work", contentMode = WorkspaceContentMode.PLAINTEXT)
    private val encrypted = Workspace("e", "Encrypted", contentMode = WorkspaceContentMode.E2EE)
    private val unknown = Workspace("u", "Unknown", contentMode = WorkspaceContentMode.UNKNOWN)
    private val account = Account("user", "User", listOf(plaintext, encrypted, unknown))

    @Test
    fun coldStartRestoreStaysSyncingWithoutFlashingLiveAndOfflineRestoreShowsConnecting() {
        val restoring = AuthState(account = account, busy = true, verified = false)
        assertEquals(HomeSyncState.Syncing, homeSyncState(restoring, CatalogState(plaintext, ConnectionPhase.DISCONNECTED)))
        assertEquals(HomeSyncState.Syncing, homeSyncState(restoring, CatalogState(plaintext, ConnectionPhase.CONNECTING)))

        val offline = AuthState(account = account, busy = false, verified = false, failure = "network_unavailable")
        assertEquals(HomeSyncState.Connecting, homeSyncState(offline, CatalogState(plaintext, ConnectionPhase.DISCONNECTED)))
    }

    @Test
    fun verifiedPhasesMapToIosHomeSyncStates() {
        val verified = AuthState(account = account, busy = false, verified = true)
        assertEquals(HomeSyncState.Syncing, homeSyncState(verified, CatalogState(plaintext, ConnectionPhase.DISCONNECTED)))
        assertEquals(HomeSyncState.Syncing, homeSyncState(verified, CatalogState(plaintext, ConnectionPhase.CONNECTING)))
        assertEquals(HomeSyncState.Syncing, homeSyncState(verified, CatalogState(plaintext, ConnectionPhase.SYNCING)))
        assertEquals(HomeSyncState.Connecting, homeSyncState(verified, CatalogState(plaintext, ConnectionPhase.UNAVAILABLE)))
        assertEquals(HomeSyncState.Connecting, homeSyncState(verified, CatalogState(plaintext, ConnectionPhase.PAUSED)))
        assertEquals(HomeSyncState.Live, homeSyncState(verified, CatalogState(plaintext, ConnectionPhase.LIVE)))
    }

    @Test
    fun nonPlaintextWorkspacesDoNotSpinSyncPill() {
        val verified = AuthState(account = account, busy = false, verified = true)
        assertEquals(HomeSyncState.Live, homeSyncState(verified, CatalogState(encrypted, ConnectionPhase.UNAVAILABLE)))
        assertEquals(HomeSyncState.Live, homeSyncState(verified, CatalogState(unknown, ConnectionPhase.UNAVAILABLE)))
    }
}
