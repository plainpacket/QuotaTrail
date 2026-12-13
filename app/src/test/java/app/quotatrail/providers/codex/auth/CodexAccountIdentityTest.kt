package app.quotatrail.providers.codex.auth

import app.quotatrail.domain.model.ProviderAccountId
import app.quotatrail.providers.codex.session.CodexSessionPayload
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodexAccountIdentityTest {
    @Test
    fun `two members of one workspace get different identities`() {
        val alice = CodexAccountIdentity.of(session(workspace = "ws-1", userId = "user-alice"))
        val bob = CodexAccountIdentity.of(session(workspace = "ws-1", userId = "user-bob"))

        assertEquals(ProviderAccountId("ws-1|user:user-alice"), alice)
        assertFalse(alice == bob)
        assertEquals("ws-1", CodexAccountIdentity.workspaceAccountId(alice))
        assertEquals("ws-1", CodexAccountIdentity.workspaceAccountId(bob))
    }

    @Test
    fun `tokens without a user id keep the workspace-only identity`() {
        assertEquals(
            ProviderAccountId("ws-1"),
            CodexAccountIdentity.of(session(workspace = "ws-1", userId = null)),
        )
    }

    @Test
    fun `re-login matches the same user and legacy workspace-only accounts`() {
        val alice = ProviderAccountId("ws-1|user:user-alice")
        val bob = ProviderAccountId("ws-1|user:user-bob")
        val legacy = ProviderAccountId("ws-1")

        assertTrue(CodexAccountIdentity.matches(alice, alice))
        assertFalse(CodexAccountIdentity.matches(alice, bob))
        assertTrue(CodexAccountIdentity.matches(legacy, alice))
        assertFalse(CodexAccountIdentity.matches(legacy, ProviderAccountId("ws-2|user:user-alice")))
        assertFalse(CodexAccountIdentity.matches(alice, null))
    }

    private fun session(workspace: String, userId: String?) = CodexSessionPayload(
        accessToken = "access",
        refreshToken = "refresh",
        idToken = jwt(
            buildString {
                append("""{"https://api.openai.com/auth":{"chatgpt_account_id":"$workspace"""")
                if (userId != null) append(""","chatgpt_user_id":"$userId"""")
                append("}}")
            },
        ),
        accountId = workspace,
        lastRefresh = null,
    )

    private fun jwt(payload: String): String {
        val encoder = Base64.getUrlEncoder().withoutPadding()
        return listOf("""{"alg":"none"}""", payload, "sig")
            .joinToString(".") { encoder.encodeToString(it.toByteArray()) }
    }
}
