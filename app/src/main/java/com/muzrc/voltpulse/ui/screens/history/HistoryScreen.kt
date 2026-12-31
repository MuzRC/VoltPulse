package com.muzrc.voltpulse.ui.screens.history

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.muzrc.voltpulse.R
import com.muzrc.voltpulse.data.local.entity.ChargeSessionEntity
import com.muzrc.voltpulse.ui.components.SegmentedPillRow
import com.muzrc.voltpulse.ui.components.StatusPillBadge
import com.muzrc.voltpulse.ui.components.TonalDarkCard
import com.muzrc.voltpulse.ui.theme.ChargeGreen
import com.muzrc.voltpulse.ui.theme.DarkOutline
import com.muzrc.voltpulse.ui.theme.DischargeAmber
import com.muzrc.voltpulse.ui.theme.ElectricCyan
import com.muzrc.voltpulse.ui.theme.OverheatRed
import com.muzrc.voltpulse.ui.theme.TextPrimary
import com.muzrc.voltpulse.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HistoryFilter {
    ALL, CHARGE, DISCHARGE
}

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel = viewModel()
) {
    val sessions by viewModel.sessions.collectAsState()
    var selectedFilter by rememberSaveable { mutableStateOf(HistoryFilter.ALL) }

    val currentLocale = Locale.getDefault()
    val dayHeaderFormat = remember(currentLocale) { SimpleDateFormat("dd MMM yyyy", currentLocale) }
    val timeOnlyFormat = remember(currentLocale) { SimpleDateFormat("HH:mm", currentLocale) }
    val shortDateTimeFormat = remember(currentLocale) { SimpleDateFormat("dd MMM HH:mm", currentLocale) }

    val filteredSessions = remember(sessions, selectedFilter) {
        when (selectedFilter) {
            HistoryFilter.ALL -> sessions
            HistoryFilter.CHARGE -> sessions.filter { it.sessionType == "CHARGE" }
            HistoryFilter.DISCHARGE -> sessions.filter { it.sessionType != "CHARGE" }
        }
    }

    val groupedByDate = remember(filteredSessions, currentLocale) {
        filteredSessions.groupBy { session ->
            dayHeaderFormat.format(Date(session.endTime))
        }.toList()
    }

    val filterOptions = listOf(
        HistoryFilter.ALL to stringResource(R.string.history_filter_all),
        HistoryFilter.CHARGE to stringResource(R.string.history_filter_charge),
        HistoryFilter.DISCHARGE to stringResource(R.string.history_filter_discharge)
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.history_title_minimal),
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.history_subtitle_minimal),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }
                if (filteredSessions.isNotEmpty()) {
                    StatusPillBadge(
                        text = stringResource(R.string.history_count_pill, filteredSessions.size),
                        color = ElectricCyan
                    )
                }
            }
        }

        item {
            SegmentedPillRow(
                options = filterOptions,
                selected = selectedFilter,
                onSelect = { selectedFilter = it },
                accentStart = when (selectedFilter) {
                    HistoryFilter.CHARGE -> ChargeGreen
                    HistoryFilter.DISCHARGE -> DischargeAmber
                    HistoryFilter.ALL -> ElectricCyan
                },
                accentEnd = when (selectedFilter) {
                    HistoryFilter.CHARGE -> ElectricCyan
                    HistoryFilter.DISCHARGE -> OverheatRed
                    HistoryFilter.ALL -> ChargeGreen
                }
            )
        }

        if (filteredSessions.isEmpty()) {
            item {
                TonalDarkCard(
                    highlighted = false,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Text(
                        text = if (sessions.isEmpty()) {
                            stringResource(R.string.history_empty)
                        } else {
                            stringResource(R.string.history_empty_filtered)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
        } else {
            groupedByDate.forEach { (dateLabel, daySessions) ->
                item(key = "date_header_$dateLabel") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp, bottom = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                        HorizontalDivider(
                            modifier = Modifier.weight(1f),
                            color = DarkOutline.copy(alpha = 0.6f)
                        )
                    }
                }

                items(daySessions, key = { it.sessionId }) { session ->
                    val startDay = dayHeaderFormat.format(Date(session.startTime))
                    val endDay = dayHeaderFormat.format(Date(session.endTime))
                    val timeRangeText = if (startDay == endDay) {
                        "${timeOnlyFormat.format(Date(session.startTime))} → ${timeOnlyFormat.format(Date(session.endTime))}"
                    } else {
                        "${shortDateTimeFormat.format(Date(session.startTime))} → ${timeOnlyFormat.format(Date(session.endTime))}"
                    }

                    SessionHistoryTonalCard(
                        session = session,
                        timeRangeText = timeRangeText
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionHistoryTonalCard(
    session: ChargeSessionEntity,
    timeRangeText: String
) {
    val isCharge = session.sessionType == "CHARGE"
    val accentColor = if (isCharge) ChargeGreen else DischargeAmber
    val durationMs = (session.endTime - session.startTime).coerceAtLeast(0L)
    val durationText = formatHistoryDurationRes(durationMs)
    val sotText = formatHistoryDurationRes(session.screenOnDurationMs)
    val peakTempText = String.format(Locale.US, "%.1f", session.maxTemperatureC)
    val isHotSession = session.maxTemperatureC >= 40.0f

    TonalDarkCard(
        accentColor = accentColor,
        highlighted = false,
        contentPadding = PaddingValues(13.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusPillBadge(
                text = if (isCharge) {
                    stringResource(R.string.history_badge_charge)
                } else {
                    stringResource(R.string.history_badge_discharge)
                },
                color = accentColor
            )
            Text(
                text = timeRangeText,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${session.startLevel}% → ${session.endLevel}%",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = String.format(Locale.US, "%.0f mAh", session.mahTransferred),
                style = MaterialTheme.typography.titleMedium,
                color = accentColor,
                fontWeight = FontWeight.SemiBold
            )
        }

        Spacer(modifier = Modifier.height(5.dp))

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
                color = if (isHotSession) OverheatRed else TextSecondary,
                fontWeight = if (isHotSession) FontWeight.SemiBold else FontWeight.Normal
            )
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
