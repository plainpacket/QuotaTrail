package app.quotatrail.domain.auth

import androidx.room.Room
import app.quotatrail.storage.local.db.QuotaTrailDatabase
import app.quotatrail.storage.preferences.CurrentAccountSelection
import app.quotatrail.storage.preferences.CurrentAccountStore
import app.quotatrail.domain.model.LocalAccountId
import app.quotatrail.domain.model.ProviderAccount
import app.quotatrail.domain.model.ProviderAccountId
import app.quotatrail.domain.model.ProviderId
import app.quotatrail.storage.secure.FakeSecureSessionStore
import app.quotatrail.storage.secure.ProviderSessionEnvelope
import app.quotatrail.domain.model.SnapshotId
import app.quotatrail.domain.quota.QuotaSnapshot
import app.quotatrail.domain.quota.QuotaSnapshotSource
import app.quotatrail.providers.SessionImportRouter
import app.quotatrail.providers.SessionImporter
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// Robolectric SDK 36 currently requires Java 21, while this project is pinned to Java 17.
@Config(sdk = [35])
class SessionLoginUseCaseTest {

    private val providerId = ProviderId("deepseek")
    private val fixedClock = Clock.fixed(Instant.parse("2026-06-01T00:00:00Z"), ZoneOffset.UTC)

    private val successImporter = object : SessionImporter {
        override suspend fun importFromApiKey(
            apiKey: String,
            account: ProviderAccount,
            apiBaseUrl: String?,
        ): Result<QuotaSnapshot> = Result.success(snapshot(account.localAccountId))

        override suspend fun importFromCookie(
            cookieJson: String,
            account: ProviderAccount,
        ) = Result.failure<QuotaSnapshot>(UnsupportedOperationException())

        override suspend fun importFromOAuthPkce(
            code: String,
            verifier: String,
            redirectUri: String,
            account: ProviderAccount,
        ) = Result.failure<QuotaSnapshot>(UnsupportedOperationException())
    }

    // --- "first account becomes current" ----------------------------------------------------

    @Test
    fun `first imported account becomes the current account`() = runTest {
        withUseCase(initialSelection = null) { useCase, store, _ ->
            val result = useCase.importApiKey(
                providerId = providerId,
                providerDisplayName = "DeepSeek",
                apiKey = "sk-first",
            )

            assert(result.isSuccess)
            // The store must have received an updateCurrentAccountSelection write.
            assertEquals(providerId, store.selection?.providerId)
        }
    }

    // --- "subsequent account must NOT steal current" ----------------------------------------

    @Test
    fun `second imported account does not replace the current account`() = runTest {
        val existing = CurrentAccountSelection(
            providerId = ProviderId("codex"),
            localAccountId = LocalAccountId("local-already-set"),
        )
        withUseCase(initialSelection = existing) { useCase, store, _ ->
            val result = useCase.importApiKey(
                providerId = providerId,
                providerDisplayName = "DeepSeek",
                apiKey = "sk-second",
            )

            assert(result.isSuccess)
            // Selection must be unchanged — still pointing at the pre-existing account.
            assertEquals(existing, store.selection)
        }
    }

    // --- re-login binds to the existing account ---------------------------------------------

    @Test
    fun `relogin overwrites the existing account in place without creating a duplicate`() = runTest {
        withUseCase(initialSelection = null) { useCase, store, database ->
            val first = useCase.importApiKey(
                providerId = providerId,
                providerDisplayName = "DeepSeek",
                apiKey = "sk-first",
                label = "My DeepSeek",
            ).getOrThrow()
            // Simulate the account having gone stale.
            database.providerAccountDao().updateStatus(
                providerId = providerId.value,
                localAccountId = first.localAccountId.value,
                status = "needs_reauth",
                updatedAt = 0L,
            )
            val selectionBefore = store.selection

            val result = useCase.reloginApiKey(localAccountId = first.localAccountId, apiKey = "sk-renewed")

            assert(result.isSuccess)
            val accounts = database.providerAccountDao().listByProvider(providerId.value)
            assertEquals(1, accounts.size)
            val rebound = accounts.single()
            assertEquals(first.localAccountId.value, rebound.localAccountId)
            assertEquals("My DeepSeek", rebound.displayName)
            assertEquals("active", rebound.status)
            // Re-login never changes which account is current.
            assertEquals(selectionBefore, store.selection)
        }
    }

    @Test
    fun `relogin fails when the target account no longer exists`() = runTest {
        withUseCase(initialSelection = null) { useCase, _, _ ->
            val result = useCase.reloginApiKey(
                localAccountId = LocalAccountId("deepseek-missing"),
                apiKey = "sk-renewed",
            )

            assert(result.isFailure)
        }
    }

    // --- account identity (Claude-style OAuth) ----------------------------------------------

    @Test
    fun `adding an account that is already saved reuses it instead of creating a duplicate`() = runTest {
        val sessionStore = FakeSecureSessionStore()
        val identityImporter = IdentityImporter(sessionStore, identity = "account:a|org:o")
        withUseCase(initialSelection = null, importer = identityImporter, sessionStore = sessionStore) { useCase, _, database ->
            val first = useCase.importOAuthPkce(providerId, "Claude", "code", "verifier", "uri").getOrThrow()
            val second = useCase.importOAuthPkce(providerId, "Claude", "code", "verifier", "uri").getOrThrow()

            assertEquals(first.localAccountId, second.localAccountId)
            assertEquals(1, database.providerAccountDao().listByProvider(providerId.value).size)
            assertEquals("account:a|org:o", database.providerAccountDao().getById(first.localAccountId.value)!!.providerAccountId)
            assertNotNull(sessionStore.load(providerId.value, first.localAccountId.value))
            assertEquals(1, sessionStore.count())
        }
    }

    @Test
    fun `different accounts with identities stay separate`() = runTest {
        val sessionStore = FakeSecureSessionStore()
        val importer = IdentityImporter(sessionStore, identity = "account:a")
        withUseCase(initialSelection = null, importer = importer, sessionStore = sessionStore) { useCase, _, database ->
            useCase.importOAuthPkce(providerId, "Claude", "code", "verifier", "uri").getOrThrow()
            importer.identity = "account:b"
            useCase.importOAuthPkce(providerId, "Claude", "code", "verifier", "uri").getOrThrow()

            assertEquals(2, database.providerAccountDao().listByProvider(providerId.value).size)
        }
    }

    private inner class IdentityImporter(
        private val sessionStore: FakeSecureSessionStore,
        var identity: String,
    ) : SessionImporter {
        override suspend fun importFromApiKey(apiKey: String, account: ProviderAccount, apiBaseUrl: String?) =
            Result.failure<QuotaSnapshot>(UnsupportedOperationException())

        override suspend fun importFromCookie(cookieJson: String, account: ProviderAccount) =
            Result.failure<QuotaSnapshot>(UnsupportedOperationException())

        override suspend fun importFromOAuthPkce(
            code: String,
            verifier: String,
            redirectUri: String,
            account: ProviderAccount,
        ): Result<QuotaSnapshot> {
            sessionStore.save(
                ProviderSessionEnvelope(
                    providerId = providerId.value,
                    localAccountId = account.localAccountId.value,
                    providerAccountId = identity,
                    schemaVersion = 1,
                    payloadCiphertext = byteArrayOf(1),
                    payloadNonce = byteArrayOf(2),
                    createdAt = fixedClock.instant().toString(),
                    updatedAt = fixedClock.instant().toString(),
                ),
            )
            return Result.success(snapshot(account.localAccountId).copy(providerAccountId = ProviderAccountId(identity)))
        }
    }

    // --- helpers ----------------------------------------------------------------------------

    private suspend fun withUseCase(
        initialSelection: CurrentAccountSelection?,
        importer: SessionImporter = successImporter,
        sessionStore: FakeSecureSessionStore? = null,
        block: suspend (SessionLoginUseCase, RecordingCurrentAccountStore, QuotaTrailDatabase) -> Unit,
    ) {
        val database = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            QuotaTrailDatabase::class.java,
        ).build()
        val store = RecordingCurrentAccountStore(initialSelection)
        val router = SessionImportRouter(mapOf(providerId to importer))
        val useCase = SessionLoginUseCase(
            importRouter = router,
            database = database,
            accountDao = database.providerAccountDao(),
            snapshotDao = database.quotaSnapshotDao(),
            currentAccountStore = store,
            clock = fixedClock,
            sessionStore = sessionStore,
        )
        try {
            block(useCase, store, database)
        } finally {
            database.close()
        }
    }

    private fun snapshot(localAccountId: LocalAccountId): QuotaSnapshot =
        QuotaSnapshot(
            snapshotId = SnapshotId("${localAccountId.value}:snap"),
            providerId = providerId,
            localAccountId = localAccountId,
            providerAccountId = null,
            fetchedAt = fixedClock.instant(),
            source = QuotaSnapshotSource.ApiKeyImport,
            planType = null,
            windows = emptyList(),
            credits = null,
            responseDigest = null,
        )

    /**
     * A fake [CurrentAccountStore] that records every write.
     * Reads always return the value last written (or the initial value).
     */
    private class RecordingCurrentAccountStore(
        initial: CurrentAccountSelection?,
    ) : CurrentAccountStore {
        var selection: CurrentAccountSelection? = initial
            private set

        /** How many times [updateCurrentAccountSelection] was called. */
        var writeCount: Int = 0
            private set

        override suspend fun currentAccountSelection(): CurrentAccountSelection? = selection

        override suspend fun updateCurrentAccountSelection(selection: CurrentAccountSelection?) {
            this.selection = selection
            writeCount++
        }
    }
}
