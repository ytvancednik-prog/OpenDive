package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.SafetyRequest
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianGlass

@Composable
fun SafetyReviewCard(
    request: SafetyRequest,
    onAllowOnce: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .widthIn(max = 420.dp)
            .fillMaxWidth()
            .border(1.dp, CrimsonAlert.copy(alpha = 0.65f), RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        color = ObsidianGlass,
        tonalElevation = 12.dp,
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(CrimsonAlert.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = CrimsonAlert,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = request.riskCategory.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = CrimsonAlert,
                    )
                    Text(
                        text = request.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = InkPrimary,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = request.reason,
                style = MaterialTheme.typography.bodyLarge,
                color = InkSecondary,
            )

            if (request.action.targetLabel.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Target: ${request.action.targetLabel} · (${request.action.x}, ${request.action.y})",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CrimsonAlert.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("safety_cancel_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Cancel", color = InkPrimary)
                }
                Button(
                    onClick = onAllowOnce,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("safety_allow_once_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CrimsonAlert,
                        contentColor = InkPrimary,
                    ),
                ) {
                    Text("Allow Once")
                }
            }
        }
    }
}
