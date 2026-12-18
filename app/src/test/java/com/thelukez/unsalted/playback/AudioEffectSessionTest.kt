package com.thelukez.unsalted.playback

import android.media.audiofx.AudioEffect
import android.os.Bundle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AudioEffectSessionTest {
    @Test
    fun openIntent_carriesSessionPackageAndMusicContentType() {
        val intent = AudioEffectSession.openIntent("com.example", 42)
        assertEquals(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION, intent.action)
        assertEquals(42, intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1))
        assertEquals("com.example", intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME))
        assertEquals(AudioEffect.CONTENT_TYPE_MUSIC, intent.getIntExtra(AudioEffect.EXTRA_CONTENT_TYPE, -1))
    }

    @Test
    fun closeIntent_carriesSessionAndPackage() {
        val intent = AudioEffectSession.closeIntent("com.example", 42)
        assertEquals(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION, intent.action)
        assertEquals(42, intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1))
        assertEquals("com.example", intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME))
    }

    @Test
    fun panelIntent_carriesSessionPackageAndMusicContentType() {
        val intent = AudioEffectSession.panelIntent("com.example", 42)
        assertEquals(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL, intent.action)
        assertEquals(42, intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1))
        assertEquals("com.example", intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME))
        assertEquals(AudioEffect.CONTENT_TYPE_MUSIC, intent.getIntExtra(AudioEffect.EXTRA_CONTENT_TYPE, -1))
    }

    @Test
    fun panelIntent_omitsSessionExtraWhenIdIsNull() {
        val intent = AudioEffectSession.panelIntent("com.example", null)
        assertFalse(intent.hasExtra(AudioEffect.EXTRA_AUDIO_SESSION))
        assertEquals("com.example", intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME))
        assertEquals(AudioEffect.CONTENT_TYPE_MUSIC, intent.getIntExtra(AudioEffect.EXTRA_CONTENT_TYPE, -1))
    }

    @Test
    fun sessionExtras_roundTripTheId() {
        val extras = AudioEffectSession.sessionExtras(7)
        assertEquals(7, AudioEffectSession.sessionIdFrom(extras))
    }

    @Test
    fun sessionIdFrom_isNullWhenMissingOrNoExtras() {
        assertNull(AudioEffectSession.sessionIdFrom(null))
        assertNull(AudioEffectSession.sessionIdFrom(Bundle()))
    }
}
