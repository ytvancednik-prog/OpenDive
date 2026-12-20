package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppSettings
import com.example.model.GestureSpeed
import com.example.model.ModelOption
import com.example.model.OverlayPalette
import com.example.model.ThinkingOption
import com.example.model.VoicePreset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.skydiveDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "skydive_gemini_settings"
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val MODEL_ID = stringPreferencesKey("model_id")
        val THINKING = stringPreferencesKey("thinking_level")
        val GESTURE_SPEED = stringPreferencesKey("gesture_speed")
        val LIVE_FPS = floatPreferencesKey("live_fps")
        val IDLE_MINUTES = intPreferencesKey("idle_minutes")
        val VOICE_PRESET = stringPreferencesKey("voice_preset")
        val VOICE_ENABLED = booleanPreferencesKey("voice_enabled")
        val ACCENT_HEX = longPreferencesKey("accent_hex")
        val BG_HEX = longPreferencesKey("bg_hex")
        val TEXT_HEX = longPreferencesKey("text_hex")
        val SAFETY_HIGH_STAKES = booleanPreferencesKey("safety_high_stakes")
        val HUMAN_TOUCH_PRIORITY = booleanPreferencesKey("human_touch_priority")
        val PASSWORD_GUARD = booleanPreferencesKey("password_guard")
        val CUSTOM_RULES = stringPreferencesKey("custom_rules")
    }

    val settingsFlow: Flow<AppSettings> = context.skydiveDataStore.data.map { prefs ->
        val model = ModelOption.fromId(prefs[Keys.MODEL_ID] ?: ModelOption.HYDROGEN.id)
        val rawThinking = ThinkingOption.fromName(prefs[Keys.THINKING] ?: ThinkingOption.LOW.name)
        val safeThinking = if (!model.supportsMinimalThinking && rawThinking == ThinkingOption.MINIMAL) {
            ThinkingOption.LOW
        } else {
            rawThinking
        }
        AppSettings(
            model = model,
            thinkingLevel = safeThinking,
            gestureSpeed = GestureSpeed.fromName(prefs[Keys.GESTURE_SPEED] ?: GestureSpeed.BALANCED.name),
            liveFps = (prefs[Keys.LIVE_FPS] ?: 1.0f).coerceIn(0.5f, 1.5f),
            idleTimeoutMinutes = (prefs[Keys.IDLE_MINUTES] ?: 10).coerceIn(1, 30),
            voicePreset = VoicePreset.fromName(prefs[Keys.VOICE_PRESET] ?: VoicePreset.AOEDE.name),
            voiceEnabled = prefs[Keys.VOICE_ENABLED] ?: true,
            overlayPalette = OverlayPalette(
                accentHex = prefs[Keys.ACCENT_HEX] ?: 0xFF22D3EEL,
                backgroundHex = prefs[Keys.BG_HEX] ?: 0xE60B0F19L,
                textHex = prefs[Keys.TEXT_HEX] ?: 0xFFF8FAFCL,
            ),
            safetyConfirmHighStakes = prefs[Keys.SAFETY_HIGH_STAKES] ?: true,
            humanTouchPriority = prefs[Keys.HUMAN_TOUCH_PRIORITY] ?: true,
            passwordFieldGuard = prefs[Keys.PASSWORD_GUARD] ?: true,
            customInstructions = prefs[Keys.CUSTOM_RULES] ?: "",
        )
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.skydiveDataStore.edit { prefs ->
            val current = AppSettings(
                model = ModelOption.fromId(prefs[Keys.MODEL_ID] ?: ModelOption.HYDROGEN.id),
                thinkingLevel = ThinkingOption.fromName(prefs[Keys.THINKING] ?: ThinkingOption.LOW.name),
                gestureSpeed = GestureSpeed.fromName(prefs[Keys.GESTURE_SPEED] ?: GestureSpeed.BALANCED.name),
                liveFps = prefs[Keys.LIVE_FPS] ?: 1.0f,
                idleTimeoutMinutes = prefs[Keys.IDLE_MINUTES] ?: 10,
                voicePreset = VoicePreset.fromName(prefs[Keys.VOICE_PRESET] ?: VoicePreset.AOEDE.name),
                voiceEnabled = prefs[Keys.VOICE_ENABLED] ?: true,
                overlayPalette = OverlayPalette(
                    accentHex = prefs[Keys.ACCENT_HEX] ?: 0xFF22D3EEL,
                    backgroundHex = prefs[Keys.BG_HEX] ?: 0xE60B0F19L,
                    textHex = prefs[Keys.TEXT_HEX] ?: 0xFFF8FAFCL,
                ),
                safetyConfirmHighStakes = prefs[Keys.SAFETY_HIGH_STAKES] ?: true,
                humanTouchPriority = prefs[Keys.HUMAN_TOUCH_PRIORITY] ?: true,
                passwordFieldGuard = prefs[Keys.PASSWORD_GUARD] ?: true,
                customInstructions = prefs[Keys.CUSTOM_RULES] ?: "",
            )
            val next = transform(current)
            val safeThinking = next.effectiveThinkingFor(next.model)
            prefs[Keys.MODEL_ID] = next.model.id
            prefs[Keys.THINKING] = safeThinking.name
            prefs[Keys.GESTURE_SPEED] = next.gestureSpeed.name
            prefs[Keys.LIVE_FPS] = next.liveFps.coerceIn(0.5f, 1.5f)
            prefs[Keys.IDLE_MINUTES] = next.idleTimeoutMinutes.coerceIn(1, 30)
            prefs[Keys.VOICE_PRESET] = next.voicePreset.name
            prefs[Keys.VOICE_ENABLED] = next.voiceEnabled
            prefs[Keys.ACCENT_HEX] = next.overlayPalette.accentHex
            prefs[Keys.BG_HEX] = next.overlayPalette.backgroundHex
            prefs[Keys.TEXT_HEX] = next.overlayPalette.textHex
            prefs[Keys.SAFETY_HIGH_STAKES] = next.safetyConfirmHighStakes
            prefs[Keys.HUMAN_TOUCH_PRIORITY] = next.humanTouchPriority
            prefs[Keys.PASSWORD_GUARD] = next.passwordFieldGuard
            prefs[Keys.CUSTOM_RULES] = next.customInstructions
        }
    }
}
