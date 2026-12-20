package com.example

import com.example.core.CoordinateMapper
import com.example.core.SafetyGuard
import com.example.model.AppSettings
import com.example.model.ModelOption
import com.example.model.PlannedAction
import com.example.model.PlannedActionType
import com.example.model.ThinkingOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SkyDiveCoreTest {

    @Test
    fun coordinateMapper_mapsCenterAndClampsBounds() {
        val center = CoordinateMapper.toPixels(500, 500, 1080, 2400)
        assertEquals(540f, center.x, 0.5f)
        assertEquals(1200f, center.y, 0.5f)

        val clamped = CoordinateMapper.toPixels(-120, 1450, 1080, 2400)
        assertEquals(0f, clamped.x, 0.5f)
        assertEquals(2400f, clamped.y, 0.5f)
    }

    @Test
    fun coordinateMapper_handlesSafeInsetsAndRoundTrip() {
        val pt = CoordinateMapper.toPixels(
            normX = 500,
            normY = 0,
            screenWidthPx = 1000,
            screenHeightPx = 2000,
            insetTopPx = 100,
            insetBottomPx = 100,
        )
        assertEquals(500f, pt.x, 0.5f)
        assertEquals(100f, pt.y, 0.5f)

        val (nx, ny) = CoordinateMapper.toNormalized(500f, 1000f, 1000, 2000)
        assertEquals(500, nx)
        assertEquals(500, ny)
    }

    @Test
    fun coordinateMapper_preservesAspectRatioAt1024px() {
        val (w, h) = CoordinateMapper.computeScaledSize(1080, 2400, 1024)
        assertEquals(1024, maxOf(w, h))
        assertEquals(461, w)
        assertEquals(1024, h)
    }

    @Test
    fun safetyGuard_blocksDestructiveFinancialSendAndCredentials() {
        val settings = AppSettings()

        val deleteReq = SafetyGuard.evaluate(
            PlannedAction(PlannedActionType.TAP, targetLabel = "Delete Draft"),
            settings
        )
        assertNotNull(deleteReq)
        assertEquals("Destructive", deleteReq?.riskCategory)

        val payReq = SafetyGuard.evaluate(
            PlannedAction(PlannedActionType.TAP, targetLabel = "Complete Purchase"),
            settings
        )
        assertNotNull(payReq)
        assertEquals("Financial", payReq?.riskCategory)

        val sendReq = SafetyGuard.evaluate(
            PlannedAction(PlannedActionType.TAP, targetLabel = "Send Email"),
            settings
        )
        assertNotNull(sendReq)
        assertEquals("External Send", sendReq?.riskCategory)

        val passwordReq = SafetyGuard.evaluate(
            PlannedAction(PlannedActionType.TYPE_TEXT, targetLabel = "Password", text = "s3cr3t"),
            settings
        )
        assertNotNull(passwordReq)
        assertEquals("Credentials", passwordReq?.riskCategory)
    }

    @Test
    fun safetyGuard_allowsBenignScrollAndNavigation() {
        val settings = AppSettings()
        assertNull(SafetyGuard.evaluate(PlannedAction(PlannedActionType.SCROLL_DOWN), settings))
        assertNull(SafetyGuard.evaluate(PlannedAction(PlannedActionType.TAP, targetLabel = "Export Report"), settings))
    }

    @Test
    fun settings_enforcesValidThinkingLevelPerModel() {
        val minimalSettings = AppSettings(
            model = ModelOption.HYDROGEN,
            thinkingLevel = ThinkingOption.MINIMAL,
        )
        assertEquals(ThinkingOption.LOW, minimalSettings.effectiveThinkingFor(ModelOption.HYDROGEN))
        assertEquals(ThinkingOption.LOW, minimalSettings.effectiveThinkingFor(ModelOption.FLASH_38))
        assertEquals(ThinkingOption.MINIMAL, minimalSettings.effectiveThinkingFor(ModelOption.FLASH_LITE))
    }
}
