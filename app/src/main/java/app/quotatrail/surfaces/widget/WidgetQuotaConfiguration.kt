package app.quotatrail.surfaces.widget

/** Maximum independently configured fields, matching the 4×4 widget capacity. */
const val WIDGET_MAX_FIELDS = 8

/** Slot editors shown when a widget is first configured; more can be added up to [WIDGET_MAX_FIELDS]. */
const val WIDGET_INITIAL_SLOTS = 2

data class WidgetSlotConfiguration(
    val providerId: String,
    val localAccountId: String,
    val windowId: String,
) {
    val isComplete: Boolean
        get() = providerId.isNotBlank() && localAccountId.isNotBlank() && windowId.isNotBlank()

    fun accountMatches(providerId: String, localAccountId: String): Boolean =
        this.providerId == providerId && this.localAccountId == localAccountId
}

data class WidgetQuotaConfiguration(
    val slots: List<WidgetSlotConfiguration> = emptyList(),
) {
    val isDefault: Boolean get() = slots.isEmpty()

    val refreshAccountIds: List<String>
        get() = slots.map { it.localAccountId }.filter(String::isNotBlank).distinct()

    fun accountMatches(providerId: String, localAccountId: String): Boolean =
        slots.any { it.accountMatches(providerId, localAccountId) }
}

/**
 * Per-widget display settings: text size of slot labels, values and reset times as a percent of
 * the default, and whether slots show the usage bar.
 */
data class WidgetDisplayOptions(
    val labelScalePercent: Int = DEFAULT_SCALE_PERCENT,
    val valueScalePercent: Int = DEFAULT_SCALE_PERCENT,
    val resetScalePercent: Int = DEFAULT_SCALE_PERCENT,
    val showUsageBar: Boolean = true,
) {
    val labelScale: Float get() = labelScalePercent / 100f
    val valueScale: Float get() = valueScalePercent / 100f
    val resetScale: Float get() = resetScalePercent / 100f

    fun coerced(): WidgetDisplayOptions = copy(
        labelScalePercent = coerceScale(labelScalePercent),
        valueScalePercent = coerceScale(valueScalePercent),
        resetScalePercent = coerceScale(resetScalePercent),
    )

    companion object {
        const val DEFAULT_SCALE_PERCENT = 100
        const val MIN_SCALE_PERCENT = 80
        const val MAX_SCALE_PERCENT = 200
        const val SCALE_STEP_PERCENT = 10

        fun coerceScale(percent: Int): Int {
            val clamped = percent.coerceIn(MIN_SCALE_PERCENT, MAX_SCALE_PERCENT)
            val steps = Math.round((clamped - MIN_SCALE_PERCENT) / SCALE_STEP_PERCENT.toFloat())
            return MIN_SCALE_PERCENT + steps * SCALE_STEP_PERCENT
        }
    }
}

fun interface WidgetQuotaStateLoader {
    suspend fun loadWidgetQuotaState(configuration: WidgetQuotaConfiguration): WidgetQuotaState
}
