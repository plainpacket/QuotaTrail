package app.quotatrail.domain.model

/**
 * Labels for accounts on shared surfaces: the status notification and the home-screen widget.
 *
 * Both can show on the lock screen, so they never use the user-chosen display name. A provider
 * with one account is shown by its provider name ("Codex"). A provider with several accounts adds
 * the account's position in sign-in order ("Claude #1", "Claude #2"), so the same account gets
 * the same number on every surface.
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
}
