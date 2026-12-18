package com.thelukez.unsalted.domain.settings

/** Where the "Support Unsalted" row and the tip prompt send the user. Opened in the default browser. */
const val SUPPORT_URL = "https://ko-fi.com/lukez"

/** How long after the install the first tip prompt waits. */
const val TIP_PROMPT_FIRST_DELAY_MS = 7L * 24 * 60 * 60 * 1000

/** How long after each answered tip prompt the next one waits. */
const val TIP_PROMPT_INTERVAL_MS = 30L * 24 * 60 * 60 * 1000

/**
 * Whether the tip prompt is due. [installedMs] is when the app was installed (`PackageInfo.firstInstallTime`)
 * and [lastShownMs] the last time the prompt was answered (null: never). The first prompt comes
 * [TIP_PROMPT_FIRST_DELAY_MS] after the install, later ones [TIP_PROMPT_INTERVAL_MS] after the last answer.
 * A reference time in the future (the phone clock was set back) is never due.
 */
internal fun shouldShowTipPrompt(nowMs: Long, installedMs: Long, lastShownMs: Long?): Boolean {
    val waitMs = if (lastShownMs == null) TIP_PROMPT_FIRST_DELAY_MS else TIP_PROMPT_INTERVAL_MS
    return nowMs - (lastShownMs ?: installedMs) >= waitMs
}
