package app.quotatrail.providers.codex.auth

import app.quotatrail.domain.model.ProviderAccountId
import app.quotatrail.providers.codex.session.CodexSessionPayload

/**
 * Local identity of a Codex login.
 *
 * `chatgpt_account_id` names the ChatGPT *workspace*: every member of one Team/Business/Enterprise
 * workspace shares it, so it alone cannot tell two people apart. The identity therefore pairs it
 * with the signed-in user's id (`<workspace>|user:<user>`). Accounts saved by older versions hold
 * only the workspace id; they are matched by workspace and upgraded on the next login.
 *
 * Only [workspaceAccountId] may be sent to OpenAI (as the ChatGPT-Account-Id header).
 */
internal object CodexAccountIdentity {
    private const val USER_SEPARATOR = "|user:"

    fun of(session: CodexSessionPayload): ProviderAccountId? {
        val workspace = session.accountId?.takeIf { it.isNotBlank() } ?: return null
        val user = CodexJwtClaims.userId(session.idToken) ?: CodexJwtClaims.userId(session.accessToken)
        return ProviderAccountId(if (user == null) workspace else "$workspace$USER_SEPARATOR$user")
    }

    fun workspaceAccountId(identity: ProviderAccountId?): String? =
        identity?.value?.substringBefore(USER_SEPARATOR)?.takeIf { it.isNotBlank() }

    fun isLegacy(identity: ProviderAccountId): Boolean = !identity.value.contains(USER_SEPARATOR)

    /**
     * True when [actual] is the account [expected] names. A legacy (workspace-only) [expected]
     * cannot name a user, so any login into that workspace matches it, as before.
     */
    fun matches(expected: ProviderAccountId, actual: ProviderAccountId?): Boolean {
        actual ?: return false
        if (expected == actual) return true
        return (isLegacy(expected) || isLegacy(actual)) &&
            workspaceAccountId(expected) == workspaceAccountId(actual)
    }
}
