package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.ensureFirebaseInitialized
import com.example.model.AgentMode
import com.example.model.AiDecision
import com.example.model.AppSettings
import com.example.model.ConnectionTestState
import com.example.model.MarkKind
import com.example.model.ModelOption
import com.example.model.OverlayMark
import com.example.model.PlannedAction
import com.example.model.PlannedActionType
import com.example.model.ThinkingOption
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "SkyDiveAiClient"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class SkyDiveAiClient(private val appContext: Context) {

    private fun aiInstance() = run {
        val app = ensureFirebaseInitialized(appContext)
            ?: throw IllegalStateException(
                "Firebase is still starting up. Please reopen Opendive and try again."
            )
        Firebase.ai(app = app)
    }

    private val decisionSchema = Schema.obj(
        properties = mapOf(
            "stepTitle" to Schema.string(description = "Short 2-5 word HUD status badge label"),
            "narration" to Schema.string(description = "Concise spoken guidance for the user (1-2 short sentences)"),
            "clearMarks" to Schema.boolean(description = "True to clear existing overlay annotations first"),
            "restyleAccentHex" to Schema.string(description = "Optional #RRGGBB color if user requested overlay color change", nullable = true),
            "restyleBackgroundHex" to Schema.string(description = "Optional #RRGGBB note card background hex", nullable = true),
            "restyleTextHex" to Schema.string(description = "Optional #RRGGBB note card text hex", nullable = true),
            "marks" to Schema.array(
                description = "Visual overlays using normalized 0-1000 coordinates",
                items = Schema.obj(
                    properties = mapOf(
                        "kind" to Schema.enumeration(
                            listOf("pulse_ring", "highlight_box", "directional_arrow", "pointer_beacon", "note_card"),
                            description = "Annotation graphic type"
                        ),
                        "x" to Schema.integer(description = "Normalized X 0..1000"),
                        "y" to Schema.integer(description = "Normalized Y 0..1000"),
                        "x2" to Schema.integer(description = "Arrow end X 0..1000"),
                        "y2" to Schema.integer(description = "Arrow end Y 0..1000"),
                        "width" to Schema.integer(description = "Box width 0..1000"),
                        "height" to Schema.integer(description = "Box height 0..1000"),
                        "label" to Schema.string(description = "Short floating note or callout label"),
                    ),
                    optionalProperties = listOf("x2", "y2", "width", "height", "label")
                )
            ),
            "action" to Schema.obj(
                description = "Optional physical device action for Act mode (use type='none' in Teach mode)",
                properties = mapOf(
                    "type" to Schema.enumeration(
                        listOf("none", "tap", "double_tap", "long_press", "swipe", "scroll_down", "scroll_up", "type_text", "back", "home", "recents", "wait"),
                        description = "Gesture or navigation action type"
                    ),
                    "x" to Schema.integer(description = "Target normalized X 0..1000"),
                    "y" to Schema.integer(description = "Target normalized Y 0..1000"),
                    "x2" to Schema.integer(description = "Swipe end X 0..1000"),
                    "y2" to Schema.integer(description = "Swipe end Y 0..1000"),
                    "text" to Schema.string(description = "Text to type for type_text"),
                    "targetLabel" to Schema.string(description = "Visible label of button or field being targeted"),
                    "riskHint" to Schema.enumeration(listOf("low", "high"), description = "high for send/delete/pay/password/submit"),
                ),
                optionalProperties = listOf("x", "y", "x2", "y2", "text", "targetLabel", "riskHint")
            )
        ),
        optionalProperties = listOf(
            "clearMarks",
            "restyleAccentHex",
            "restyleBackgroundHex",
            "restyleTextHex",
            "marks",
            "action"
        )
    )

    private fun buildSystemPrompt(settings: AppSettings, mode: AgentMode): String = buildString {
        appendLine("You are Opendive, an expert real-time Android visual assistant.")
        appendLine("You inspect the user's current screen using normalized 0..1000 coordinates (0,0 top-left; 1000,1000 bottom-right).")
        appendLine("Current mode: ${mode.name}.")
        if (mode == AgentMode.TEACH) {
            appendLine("In TEACH mode: NEVER perform device actions (always set action.type='none'). Instead return 1-3 crisp visual marks (pulse_ring, highlight_box, directional_arrow, pointer_beacon, or note_card) guiding the user's eye clearly.")
        } else {
            appendLine("In ACT mode: Pick the single best next step action (tap, swipe, scroll_down, type_text, back, etc.) AND emit a matching pulse_ring or pointer_beacon mark at the target coordinates. Mark riskHint='high' for any Send, Delete, Purchase, Pay, Submit, Transfer, or Password action.")
        }
        appendLine("If the user asks to change overlay colors, populate restyleAccentHex, restyleBackgroundHex, or restyleTextHex (#RRGGBB). If the user asks to clear marks, set clearMarks=true.")
        appendLine("Keep stepTitle under 5 words and narration brief, warm, and natural for speech playback.")
        if (settings.customInstructions.isNotBlank()) {
            appendLine("User standing rules (always follow):")
            appendLine(settings.customInstructions.trim())
        }
    }

    private fun ThinkingOption.toSdkLevel(model: ModelOption): ThinkingLevel {
        val safe = if (!model.supportsMinimalThinking && this == ThinkingOption.MINIMAL) {
            ThinkingOption.LOW
        } else {
            this
        }
        return when (safe) {
            ThinkingOption.MINIMAL -> ThinkingLevel.MINIMAL
            ThinkingOption.LOW -> ThinkingLevel.LOW
            ThinkingOption.MEDIUM -> ThinkingLevel.MEDIUM
            ThinkingOption.HIGH -> ThinkingLevel.HIGH
        }
    }

    private fun createStructuredModel(
        modelOption: ModelOption,
        settings: AppSettings,
        mode: AgentMode,
        overrideThinking: ThinkingOption? = null,
    ): GenerativeModel {
        val level = (overrideThinking ?: settings.effectiveThinkingFor(modelOption)).toSdkLevel(modelOption)
        return aiInstance().generativeModel(
            modelName = modelOption.id,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = decisionSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(buildSystemPrompt(settings, mode)) },
        )
    }

    private fun createPingModel(modelOption: ModelOption, thinking: ThinkingOption): GenerativeModel =
        aiInstance().generativeModel(
            modelName = modelOption.id,
            generationConfig = generationConfig {
                maxOutputTokens = 64
                thinkingConfig = thinkingConfig {
                    thinkingLevel = thinking.toSdkLevel(modelOption)
                }
            }
        )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg }
        }
        return false
    }

    suspend fun testConnection(settings: AppSettings): ConnectionTestState {
        val startMs = System.currentTimeMillis()
        val model = settings.model
        return try {
            val response = withTimeout(18_000L) {
                createPingModel(model, settings.effectiveThinkingFor(model))
                    .generateContent("Reply with OK.")
            }
            val elapsed = System.currentTimeMillis() - startMs
            if (response.text.isNullOrBlank()) {
                ConnectionTestState.Failed("Empty response from ${model.displayName}.")
            } else {
                ConnectionTestState.Success(model.displayName, elapsed)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Connection test timed out", e)
            ConnectionTestState.Failed("Timed out reaching ${model.displayName}.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Connection test failed", e)
            ConnectionTestState.Failed(e.localizedMessage ?: "Firebase AI connection failed.")
        }
    }

    suspend fun analyzeScreenAndPlan(
        userPrompt: String,
        screenshot: Bitmap?,
        settings: AppSettings,
        mode: AgentMode,
        screenContextNote: String,
        onFailoverNotice: (String) -> Unit,
    ): AiDecision {
        val primaryOption = settings.model
        val fallbackOption = ModelOption.FLASH_LITE

        val inputContent = content {
            if (screenshot != null) {
                image(screenshot)
            }
            text(
                buildString {
                    appendLine("User instruction: $userPrompt")
                    if (screenContextNote.isNotBlank()) {
                        appendLine("Screen context: $screenContextNote")
                    }
                    if (screenshot == null) {
                        appendLine("No live screenshot attached; provide clear guidance or sandbox target marks using 0..1000 coordinates.")
                    }
                }
            )
        }

        val (rawJson, modelUsed, usedFallback) = try {
            val primaryModel = createStructuredModel(primaryOption, settings, mode)
            val json = withTimeout(PRIMARY_TIMEOUT_MS) {
                streamJson(primaryModel, inputContent)
            }
            Triple(json, primaryOption.id, false)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ${primaryOption.id} timed out; failing over to ${fallbackOption.id}", e)
            if (primaryOption == fallbackOption) throw e
            onFailoverNotice("Rate spike on ${primaryOption.badge} — switched to ${fallbackOption.badge}")
            val fallbackModel = createStructuredModel(fallbackOption, settings, mode, ThinkingOption.MINIMAL)
            val json = withTimeout(FALLBACK_TIMEOUT_MS) {
                streamJson(fallbackModel, inputContent)
            }
            Triple(json, fallbackOption.id, true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e) || primaryOption == fallbackOption) {
                throw e
            }
            Log.w(TAG, "Transient failure on ${primaryOption.id}; failing over to ${fallbackOption.id}", e)
            onFailoverNotice("Quota/load fallback: ${primaryOption.badge} → ${fallbackOption.badge}")
            val fallbackModel = createStructuredModel(fallbackOption, settings, mode, ThinkingOption.MINIMAL)
            val json = withTimeout(FALLBACK_TIMEOUT_MS) {
                streamJson(fallbackModel, inputContent)
            }
            Triple(json, fallbackOption.id, true)
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }

        return parseDecision(rawJson, modelUsed, usedFallback)
    }

    private suspend fun streamJson(
        model: GenerativeModel,
        input: com.google.firebase.ai.type.Content,
    ): String {
        val buffer = StringBuilder()
        model.generateContentStream(input).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
            }
        }
        return buffer.toString()
    }

    private fun parseDecision(jsonString: String, modelUsed: String, usedFallback: Boolean): AiDecision {
        val obj = JSONObject(jsonString)
        val stepTitle = obj.optString("stepTitle", "Guiding Screen").ifBlank { "Guiding Screen" }
        val narration = obj.optString("narration", "I've updated your screen guidance.")
        val clearMarks = obj.optBoolean("clearMarks", false)

        val now = System.currentTimeMillis()
        val marksList = mutableListOf<OverlayMark>()
        val marksArr = obj.optJSONArray("marks")
        if (marksArr != null) {
            for (i in 0 until marksArr.length()) {
                val m = marksArr.optJSONObject(i) ?: continue
                val kind = MarkKind.fromApi(m.optString("kind", "pulse_ring"))
                val x = m.optInt("x", 500).coerceIn(0, 1000)
                val y = m.optInt("y", 500).coerceIn(0, 1000)
                marksList += OverlayMark(
                    kind = kind,
                    x = x,
                    y = y,
                    x2 = m.optInt("x2", x).coerceIn(0, 1000),
                    y2 = m.optInt("y2", y).coerceIn(0, 1000),
                    width = m.optInt("width", 220).coerceIn(40, 900),
                    height = m.optInt("height", 90).coerceIn(32, 700),
                    label = m.optString("label", ""),
                    createdAtMs = now,
                    expiresAtMs = now + 9_000L,
                )
            }
        }

        val actionObj = obj.optJSONObject("action")
        val plannedAction = if (actionObj != null) {
            PlannedAction(
                type = PlannedActionType.fromApi(actionObj.optString("type", "none")),
                x = actionObj.optInt("x", 500).coerceIn(0, 1000),
                y = actionObj.optInt("y", 500).coerceIn(0, 1000),
                x2 = actionObj.optInt("x2", 500).coerceIn(0, 1000),
                y2 = actionObj.optInt("y2", 500).coerceIn(0, 1000),
                text = actionObj.optString("text", ""),
                targetLabel = actionObj.optString("targetLabel", ""),
                riskHint = actionObj.optString("riskHint", "low"),
            )
        } else {
            PlannedAction()
        }

        return AiDecision(
            narration = narration,
            stepTitle = stepTitle,
            marks = marksList,
            action = plannedAction,
            restyleAccentHex = parseHexColor(obj.optString("restyleAccentHex", "")),
            restyleBackgroundHex = parseHexColor(obj.optString("restyleBackgroundHex", ""), alpha = 0xE6),
            restyleTextHex = parseHexColor(obj.optString("restyleTextHex", "")),
            clearMarks = clearMarks,
            modelUsed = modelUsed,
            usedFallback = usedFallback,
        )
    }

    private fun parseHexColor(raw: String, alpha: Int = 0xFF): Long? {
        val cleaned = raw.trim().removePrefix("#")
        if (cleaned.length != 6 && cleaned.length != 8) return null
        return try {
            val value = cleaned.toLong(16)
            if (cleaned.length == 6) {
                ((alpha.toLong() and 0xFFL) shl 24) or (value and 0xFFFFFFL)
            } else {
                value
            }
        } catch (_: NumberFormatException) {
            null
        }
    }
}
