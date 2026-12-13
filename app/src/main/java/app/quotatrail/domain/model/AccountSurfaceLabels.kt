package app.quotatrail.domain.model

/**
 * Labels for accounts on shared surfaces: the status notification and the home-screen widget.
 *
 * An account the user named shows that name. Otherwise a provider with one account is shown by
 * its provider name ("Codex"), and a provider with several accounts adds the account's position in
 * sign-in order ("Claude #1", "Claude #2"), so the same account gets the same number everywhere.
 * The lock-screen copy of the notification uses only the numbered form, never a name.
 */
object AccountSurfaceLabels {
    /** 1-based position per account, only for providers that hold more than one active account. */
    fun ordinals(accounts: List<ProviderAccount>): Map<LocalAccountId, Int> =
        accounts
            .filter { it.status != AccountStatus.Deleted }
            .groupBy { it.providerId }
            .values
            .filter { it.size > 1 }
            .flatMap { group ->
                group
                    .sortedWith(compareBy<ProviderAccount> { it.createdAt }.thenBy { it.localAccountId.value })
                    .mapIndexed { index, account -> account.localAccountId to index + 1 }
            }
            .toMap()

    fun label(providerName: String, ordinal: Int?): String =
        if (ordinal == null) providerName else "$providerName #$ordinal"

    /** The user's name for [account] when it has one, else [label]. */
    fun label(account: ProviderAccount, providerName: String, ordinal: Int?): String =
        customName(account, providerName) ?: label(providerName, ordinal)

    /**
     * The display name, unless it is one the app generated: the provider name, "<provider> #n",
     * or the sign-in email Codex accounts start with.
     */
    fun customName(account: ProviderAccount, providerName: String): String? {
        val name = account.displayName.trim()
        if (name.isEmpty() || '@' in name) return null
        val generated = listOf(providerName, account.providerId.value).any { base ->
            name.equals(base, ignoreCase = true) ||
                Regex("${Regex.escape(base)} #\\d+", RegexOption.IGNORE_CASE).matches(name)
        }
        return name.takeUnless { generated }
    }
}
