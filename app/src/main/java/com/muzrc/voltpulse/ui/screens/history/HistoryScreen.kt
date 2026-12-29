package com.muzrc.voltpulse.ui.screens.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.muzrc.voltpulse.R
import com.muzrc.voltpulse.data.local.entity.ChargeSessionEntity
import com.muzrc.voltpulse.ui.theme.ChargeGreen
import com.muzrc.voltpulse.ui.theme.DarkOutline
import com.muzrc.voltpulse.ui.theme.DarkSurface
import com.muzrc.voltpulse.ui.theme.DischargeAmber
import com.muzrc.voltpulse.ui.theme.TextPrimary
import com.muzrc.voltpulse.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel = viewModel()
) {
    val sessions by viewModel.sessions.collectAsState()
    val currentLocale = Locale.getDefault()
    val dateFormat = remember(currentLocale) { SimpleDateFormat("dd MMM, HH:mm", currentLocale) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.history_title),
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary
            )
        }

        if (sessions.isEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.history_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        } else {
            items(sessions, key = { it.sessionId }) { session ->
                SessionHistoryCard(session = session, dateFormat = dateFormat)
            }
        }
    }
}

@Composable
private fun SessionHistoryCard(
    session: ChargeSessionEntity,
    dateFormat: SimpleDateFormat
) {
    val isCharge = session.sessionType == "CHARGE"
    val accentColor = if (isCharge) ChargeGreen else DischargeAmber
    val durationMs = (session.endTime - session.startTime).coerceAtLeast(0L)
    val durationText = formatHistoryDurationRes(durationMs)
    val sotText = formatHistoryDurationRes(session.screenOnDurationMs)
    val peakTempText = String.format(Locale.US, "%.1f", session.maxTemperatureC)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        border = BorderStroke(1.dp, DarkOutline)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isCharge) {
                        stringResource(R.string.history_session_charge)
                    } else {
                        stringResource(R.string.history_session_discharge)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor
                )
                Text(
                    text = "${dateFormat.format(Date(session.startTime))} → ${dateFormat.format(Date(session.endTime))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${session.startLevel}% → ${session.endLevel}%",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
                Text(
                    text = String.format(Locale.US, "%.0f mAh", session.mahTransferred),
                    style = MaterialTheme.typography.titleMedium,
                    color = accentColor
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (!isCharge) {
                        stringResource(R.string.history_duration_with_sot, durationText, sotText)
                    } else {
                        stringResource(R.string.history_duration, durationText)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Text(
                    text = stringResource(R.string.history_peak_temp, peakTempText),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun formatHistoryDurationRes(durationMs: Long): String {
    if (durationMs <= 0L) return "--"
    if (durationMs < 60_000L) return stringResource(R.string.time_less_than_min)
    val totalMinutes = (durationMs / 60_000L).toInt().coerceAtMost(999 * 60)
    val h = totalMinutes / 60
    val m = totalMinutes % 60
    return stringResource(R.string.time_format_hm, h, m)
}
