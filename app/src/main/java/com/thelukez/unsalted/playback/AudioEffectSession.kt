package com.thelukez.unsalted.playback

import android.content.Intent
import android.media.audiofx.AudioEffect
import android.os.Bundle

/**
 * Intents that let the phone's own equalizer attach to the player's audio session. The app has no
 * equalizer of its own: the service announces the session, and the Now Playing sheet opens the panel.
 */
object AudioEffectSession {
    /** Session-extras key under which the service publishes the audio session id to controllers. */
    const val EXTRA_SESSION_ID = "unsalted.audio_session_id"

    fun openIntent(packageName: String, sessionId: Int): Intent =
        Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
            .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
            .putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)

    fun closeIntent(packageName: String, sessionId: Int): Intent =
        Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
            .putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
            .putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)

    /** The session extra is left out when [sessionId] is null (not connected yet). */
    fun panelIntent(packageName: String, sessionId: Int?): Intent =
        Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
            if (sessionId != null) putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
        }

    fun sessionExtras(sessionId: Int): Bundle = Bundle().apply { putInt(EXTRA_SESSION_ID, sessionId) }

    fun sessionIdFrom(extras: Bundle?): Int? =
        extras?.takeIf { it.containsKey(EXTRA_SESSION_ID) }?.getInt(EXTRA_SESSION_ID)

    /** The id in [extras], else [known]: extras that carry only other state must not forget the session. */
    fun sessionIdFrom(extras: Bundle?, known: Int?): Int? = sessionIdFrom(extras) ?: known
}
