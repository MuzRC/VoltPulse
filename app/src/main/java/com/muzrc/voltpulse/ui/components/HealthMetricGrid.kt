package com.muzrc.voltpulse.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.muzrc.voltpulse.R
import com.muzrc.voltpulse.core.sensor.BatteryEstimates
import com.muzrc.voltpulse.core.sensor.BatteryTelemetrySnapshot
import com.muzrc.voltpulse.ui.theme.ChargeGreen
import com.muzrc.voltpulse.ui.theme.DarkOutline
import com.muzrc.voltpulse.ui.theme.DarkSurfaceVariant
import com.muzrc.voltpulse.ui.theme.DischargeAmber
import com.muzrc.voltpulse.ui.theme.ElectricCyan
import com.muzrc.voltpulse.ui.theme.OverheatRed
import com.muzrc.voltpulse.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun HealthMetricGrid(
    snapshot: BatteryTelemetrySnapshot,
    estimates: BatteryEstimates,
    modifier: Modifier = Modifier
) {
    val healthColor = when {
        estimates.healthPercentage >= 85f -> ChargeGreen
        estimates.healthPercentage >= 70f -> DischargeAmber
        else -> OverheatRed
    }

    val resistanceVal = estimates.internalResistanceMohm
    val (resistanceQualityText, resistanceQualityColor) = when {
        resistanceVal == null -> stringResource(R.string.metric_ir_measuring) to TextSecondary
        resistanceVal <= 60f -> stringResource(R.string.metric_ir_optimal) to ChargeGreen
        resistanceVal <= 100f -> stringResource(R.string.metric_ir_normal) to ElectricCyan
        else -> stringResource(R.string.metric_ir_aging) to DischargeAmber
    }

    val remainingMahFormatted = String.format(Locale.US, "%.0f", estimates.remainingCapacityMah)
    val sotFormatted = formatHoursToHmRes(estimates.remainingSotHours)
    val combinedFormatted = formatHoursToHmRes(estimates.remainingCombinedHours)
    val standbyFormatted = formatHoursToHmRes(estimates.remainingStandbyHours)
    val displayCycleCount = estimates.kernelCycleCount ?: snapshot.cycleCount.takeIf { it >= 0 }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricTonalBox(
                modifier = Modifier.weight(1f),
                title = stringResource(R.string.metric_battery_health),
                primaryValue = String.format(Locale.US, "%.1f%%", estimates.healthPercentage),
                subtitle = String.format(
                    Locale.US,
                    "%.0f / %.0f mAh",
                    estimates.actualCapacityMah,
                    estimates.designCapacityMah
                ),
                extraSub = stringResource(R.string.metric_remaining_mah, remainingMahFormatted),
                accentColor = healthColor
            )
            MetricTonalBox(
                modifier = Modifier.weight(1f),
                title = stringResource(R.string.metric_internal_resistance),
                primaryValue = resistanceVal?.let {
                    String.format(Locale.US, "%.0f mΩ", it)
                } ?: stringResource(R.string.metric_waiting_load),
                subtitle = resistanceQualityText,
                subtitleColor = resistanceQualityColor,
                extraSub = stringResource(R.string.metric_ir_cell_label),
                accentColor = ElectricCyan,
                helpTitle = stringResource(R.string.info_ir_title),
                helpDesc = stringResource(R.string.info_ir_desc)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricTonalBox(
                modifier = Modifier.weight(1f),
                title = stringResource(R.string.metric_est_sot),
                primaryValue = sotFormatted,
                subtitle = stringResource(R.string.metric_est_sot_sub),
                accentColor = DischargeAmber
            )
            MetricTonalBox(
                modifier = Modifier.weight(1f),
                title = stringResource(R.string.metric_est_combined),
                primaryValue = combinedFormatted,
                subtitle = stringResource(R.string.metric_standby_sub, standbyFormatted),
                accentColor = ChargeGreen
            )
        }

        // Compact minimal status strip so 24H chart sits higher on screen
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = DarkSurfaceVariant.copy(alpha = 0.7f),
            border = BorderStroke(1.dp, DarkOutline.copy(alpha = 0.7f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(
                        R.string.metric_tech_status,
                        snapshot.technology,
                        snapshot.healthStatus
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (displayCycleCount != null && displayCycleCount >= 0) {
                    StatusPillBadge(
                        text = stringResource(R.string.metric_cycles, displayCycleCount),
                        color = ElectricCyan
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricTonalBox(
    title: String,
    primaryValue: String,
    subtitle: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    subtitleColor: Color = TextSecondary,
    extraSub: String? = null,
    helpTitle: String? = null,
    helpDesc: String? = null
) {
    TonalDarkCard(
        modifier = modifier,
        accentColor = accentColor,
        highlighted = false,
        contentPadding = PaddingValues(13.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (helpTitle != null && helpDesc != null) {
                InfoHelpIconButton(
                    title = helpTitle,
                    description = helpDesc,
                    accentColor = accentColor
                )
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(
            text = primaryValue,
            style = MaterialTheme.typography.headlineSmall,
            color = accentColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = subtitleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!extraSub.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = extraSub,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun formatHoursToHmRes(hoursFloat: Float): String {
    if (hoursFloat.isNaN() || hoursFloat.isInfinite() || hoursFloat <= 0f) return "--"
    val totalMinutes = (hoursFloat * 60f).toInt().coerceAtMost(999 * 60)
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return stringResource(R.string.time_format_hm, h, m)
}

fun formatHoursToHm(hoursFloat: Float): String {
    if (hoursFloat.isNaN() || hoursFloat.isInfinite() || hoursFloat <= 0f) return "--"
    val totalMinutes = (hoursFloat * 60f).toInt().coerceAtMost(999 * 60)
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    val isMalay = Locale.getDefault().language.equals("ms", ignoreCase = true)
    return if (isMalay) "${h}j ${m}m" else "${h}h ${m}m"
}
