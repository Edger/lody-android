package app.lody.android.home

import android.os.Bundle
import androidx.test.core.app.ApplicationProvider
import app.lody.android.LodyApplication
import app.lody.android.auth.Account
import app.lody.android.auth.AccountController
import app.lody.android.auth.AuthState
import app.lody.android.auth.CloudAuthApi
import app.lody.android.auth.Credential
import app.lody.android.auth.CredentialStore
import app.lody.android.auth.Workspace
import app.lody.android.auth.WorkspaceContentMode
import app.lody.android.catalog.CatalogState
import app.lody.android.catalog.ConnectionPhase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = HomeAccountRestoreTest.TestApplication::class)
class HomeAccountRestoreTest {
    class TestApplication : LodyApplication() {
        // Only the account controller is needed before the activity attaches its Compose content.
        override fun onCreate() = Unit
    }

    private var saved: Credential? = Credential("saved")
    private val store = object : CredentialStore {
        override suspend fun read() = saved
        override suspend fun write(credential: Credential) { saved = credential }
        override suspend fun clear() { saved = null }
    }
    private val loginResult = CompletableDeferred<Credential>()
    private val api = object : CloudAuthApi {
        override suspend fun email(email: String, password: String) = loginResult.await()
        override suspend fun account(credential: Credential) = Account("user", "Fixture", emptyList())
        override suspend fun grant(credential: Credential, workspaceId: String) = error("No workspace")
        override suspend fun signOut(credential: Credential) = Unit
    }

    private fun recreateHome(controller: AccountController) {
        val app = ApplicationProvider.getApplicationContext<TestApplication>()
        ReflectionHelpers.setField(app, "account", controller)
        Robolectric.buildActivity(HomeActivity::class.java).create(Bundle())
    }

    @Test
    fun savedActivityStateStillRestoresTheAccountInANewProcess() = runTest {
        val controller = AccountController(api, store, backgroundScope)
        recreateHome(controller)
        assertTrue(controller.state.value.verified)
        assertEquals("user", controller.state.value.account?.id)
    }

    @Test
    fun recreatingHomeInTheSameProcessKeepsAnOngoingLogin() = runTest {
        val controller = AccountController(api, store, backgroundScope)
        val login = controller.login("user@example.test", "password")
        recreateHome(controller)
        loginResult.complete(Credential("new"))
        login.join()
        assertTrue(controller.state.value.verified)
        assertEquals("new", saved?.token)
    }
}
