package com.muzrc.voltpulse.ui.screens.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.muzrc.voltpulse.R
import com.muzrc.voltpulse.ui.components.HealthMetricGrid
import com.muzrc.voltpulse.ui.components.InfoHelpIconButton
import com.muzrc.voltpulse.ui.components.RealtimePowerCard
import com.muzrc.voltpulse.ui.components.StatusPillBadge
import com.muzrc.voltpulse.ui.components.TelemetryChartCanvas
import com.muzrc.voltpulse.ui.components.TonalDarkCard
import com.muzrc.voltpulse.ui.theme.ChargeGreen
import com.muzrc.voltpulse.ui.theme.DischargeAmber
import com.muzrc.voltpulse.ui.theme.ElectricCyan
import com.muzrc.voltpulse.ui.theme.TextPrimary
import com.muzrc.voltpulse.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel = viewModel()
) {
    val snapshot by viewModel.telemetry.collectAsState()
    val estimates by viewModel.estimates.collectAsState()
    val recentLogs by viewModel.recentLogs.collectAsState()
    val unpluggedStatus by viewModel.unpluggedStatus.collectAsState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                StatusPillBadge(
                    text = if (snapshot.isCharging) {
                        stringResource(R.string.unplugged_badge_charging)
                    } else {
                        stringResource(R.string.unplugged_badge_battery)
                    },
                    color = if (snapshot.isCharging) ChargeGreen else DischargeAmber,
                    pulsing = snapshot.isCharging
                )
            }
        }

        item {
            RealtimePowerCard(snapshot = snapshot)
        }

        item {
            TimeSinceUnpluggedCard(status = unpluggedStatus)
        }

        item {
            HealthMetricGrid(
                snapshot = snapshot,
                estimates = estimates
            )
        }

        item {
            TelemetryChartCanvas(logs = recentLogs)
        }
    }
}

@Composable
private fun TimeSinceUnpluggedCard(status: UnpluggedStatus) {
    val currentLocale = Locale.getDefault()
    val dateFormat = remember(currentLocale) { SimpleDateFormat("dd MMM, HH:mm", currentLocale) }
    val accentColor = if (status.isCharging) ChargeGreen else DischargeAmber

    TonalDarkCard(
        accentColor = accentColor,
        secondaryAccent = ElectricCyan,
        highlighted = false,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.unplugged_card_title),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            StatusPillBadge(
                text = if (status.isCharging) {
                    stringResource(R.string.unplugged_badge_charging)
                } else {
                    stringResource(R.string.unplugged_badge_battery)
                },
                color = accentColor,
                pulsing = status.isCharging
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        if (!status.isCharging) {
            val elapsedText = status.elapsedMs?.let { formatElapsedDurationRes(it) } ?: "--"
            val sotText = formatOptionalSotRes(status.screenOnDurationMs)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = elapsedText,
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (status.elapsedMs != null) ElectricCyan else TextSecondary,
                    fontWeight = FontWeight.Bold
                )
                if (status.startLevel != null) {
                    Text(
                        text = "${status.startLevel}% → ${status.currentLevel}%",
                        style = MaterialTheme.typography.titleMedium,
                        color = DischargeAmber,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (status.unpluggedAtTimestamp != null) {
                        stringResource(
                            R.string.unplugged_since_time,
                            dateFormat.format(Date(status.unpluggedAtTimestamp))
                        )
                    } else {
                        stringResource(R.string.unplugged_waiting_unplug)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                if (status.unpluggedAtTimestamp != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.unplugged_sot_value, sotText),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        InfoHelpIconButton(
                            title = stringResource(R.string.info_sot_title),
                            description = stringResource(R.string.info_sot_desc)
                        )
                    }
                }
            }
        } else {
            val lastDurationText = status.lastDischargeDurationMs?.let { formatElapsedDurationRes(it) }
            val lastSotText = formatOptionalSotRes(status.lastDischargeSotMs)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.unplugged_status_charging),
                    style = MaterialTheme.typography.headlineSmall,
                    color = ChargeGreen,
                    fontWeight = FontWeight.Bold
                )
                if (lastDurationText != null) {
                    Text(
                        text = stringResource(R.string.unplugged_last_duration, lastDurationText),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (status.lastDischargeStartLevel != null && status.lastDischargeEndLevel != null) {
                        stringResource(
                            R.string.unplugged_last_cycle_levels,
                            status.lastDischargeStartLevel,
                            status.lastDischargeEndLevel
                        )
                    } else {
                        stringResource(R.string.unplugged_charging_hint)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                if (lastDurationText != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.unplugged_sot_value, lastSotText),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        InfoHelpIconButton(
                            title = stringResource(R.string.info_sot_title),
                            description = stringResource(R.string.info_sot_desc)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun formatElapsedDurationRes(durationMs: Long): String {
    if (durationMs < 0L) return "--"
    if (durationMs < 60_000L) return stringResource(R.string.time_less_than_min)
    val totalMinutes = (durationMs / 60_000L).toInt().coerceAtMost(999 * 60)
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return stringResource(R.string.time_format_hm, h, m)
}

@Composable
private fun formatOptionalSotRes(sotMs: Long): String {
    if (sotMs <= 0L) return "--"
    if (sotMs < 60_000L) return stringResource(R.string.time_less_than_min)
    val totalMinutes = (sotMs / 60_000L).toInt().coerceAtMost(999 * 60)
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return stringResource(R.string.time_format_hm, h, m)
}
