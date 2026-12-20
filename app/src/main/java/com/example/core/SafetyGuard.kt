package com.example.core

import com.example.model.AppSettings
import com.example.model.PlannedAction
import com.example.model.PlannedActionType
import com.example.model.SafetyRequest

object SafetyGuard {

    private val DESTRUCTIVE_TERMS = listOf(
        "delete", "remove", "erase", "uninstall", "factory reset", "wipe",
        "clear all", "format", "permanent", "destroy", "discard", "close account"
    )

    private val FINANCIAL_TERMS = listOf(
        "purchase", "buy", "pay", "checkout", "place order", "confirm order",
        "transfer", "wire", "subscribe", "billing", "card", "bank"
    )

    private val SEND_SUBMIT_TERMS = listOf(
        "send", "submit", "post", "publish", "broadcast", "reply all", "confirm"
    )

    private val CREDENTIAL_TERMS = listOf(
        "password", "passcode", "pin", "otp", "verification code", "secret",
        "api key", "private key", "seed phrase", "ssn", "cvv"
    )

    /**
     * Evaluates whether a planned Act-mode action requires explicit human confirmation
     * before dispatching to AccessibilityService or the Sandbox.
     */
    fun evaluate(
        action: PlannedAction,
        settings: AppSettings,
        stepContext: String = "",
    ): SafetyRequest? {
        if (action.type == PlannedActionType.NONE ||
            action.type == PlannedActionType.WAIT ||
            action.type == PlannedActionType.SCROLL_DOWN ||
            action.type == PlannedActionType.SCROLL_UP
        ) {
            return null
        }

        val combined = listOf(action.targetLabel, action.text, stepContext)
            .joinToString(" ")
            .lowercase()

        if (settings.passwordFieldGuard &&
            action.type == PlannedActionType.TYPE_TEXT &&
            CREDENTIAL_TERMS.any { it in combined }
        ) {
            return SafetyRequest(
                title = "Confirm Sensitive Entry",
                reason = "Opendive paused before entering credential or secret text.",
                action = action,
                riskCategory = "Credentials",
            )
        }

        if (!settings.safetyConfirmHighStakes) {
            return null
        }

        if (action.riskHint.equals("high", ignoreCase = true)) {
            return SafetyRequest(
                title = "High-Stakes Action Review",
                reason = "This action was flagged as sensitive (${action.targetLabel.ifBlank { action.type.name }}).",
                action = action,
                riskCategory = "Sensitive",
            )
        }

        return when {
            DESTRUCTIVE_TERMS.any { it in combined } -> SafetyRequest(
                title = "Confirm Destructive Action",
                reason = "About to trigger a delete or irreversible action on \"${action.targetLabel.ifBlank { "selected item" }}\".",
                action = action,
                riskCategory = "Destructive",
            )

            FINANCIAL_TERMS.any { it in combined } -> SafetyRequest(
                title = "Confirm Purchase or Payment",
                reason = "About to proceed with a payment, purchase, or financial action.",
                action = action,
                riskCategory = "Financial",
            )

            SEND_SUBMIT_TERMS.any { it in combined } -> SafetyRequest(
                title = "Confirm Send or Submit",
                reason = "About to send or publish content externally (\"${action.targetLabel.ifBlank { "Submit" }}\").",
                action = action,
                riskCategory = "External Send",
            )

            else -> null
        }
    }
}
