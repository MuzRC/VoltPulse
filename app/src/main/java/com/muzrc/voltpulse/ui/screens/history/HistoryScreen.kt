package com.muzrc.voltpulse.ui.screens.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.muzrc.voltpulse.R
import com.muzrc.voltpulse.data.local.entity.ChargeSessionEntity
import com.muzrc.voltpulse.ui.components.GradientActionButton
import com.muzrc.voltpulse.ui.components.InfoHelpIconButton
import com.muzrc.voltpulse.ui.components.SegmentedPillRow
import com.muzrc.voltpulse.ui.components.StatusPillBadge
import com.muzrc.voltpulse.ui.components.TonalDarkCard
import com.muzrc.voltpulse.ui.theme.AmoledBlack
import com.muzrc.voltpulse.ui.theme.ChargeGreen
import com.muzrc.voltpulse.ui.theme.DarkOutline
import com.muzrc.voltpulse.ui.theme.DarkSurface
import com.muzrc.voltpulse.ui.theme.DarkSurfaceVariant
import com.muzrc.voltpulse.ui.theme.DischargeAmber
import com.muzrc.voltpulse.ui.theme.ElectricCyan
import com.muzrc.voltpulse.ui.theme.OverheatRed
import com.muzrc.voltpulse.ui.theme.TextPrimary
import com.muzrc.voltpulse.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private enum class HistoryFilter {
    ALL, CHARGE, DISCHARGE
}

private data class DailySummaryMetrics(
    val chargeCount: Int,
    val dischargeCount: Int,
    val totalChargeMah: Float,
    val totalDischargeMah: Float,
    val totalSotMs: Long,
    val avgPeakTempC: Float,
    val maxPeakTempC: Float
)

private fun timestampToDayKey(ts: Long): Int {
    val cal = Calendar.getInstance().apply { timeInMillis = ts }
    return (cal.get(Calendar.YEAR) * 10000) +
        ((cal.get(Calendar.MONTH) + 1) * 100) +
        cal.get(Calendar.DAY_OF_MONTH)
}

private fun makeDayKey(year: Int, monthZeroBased: Int, day: Int): Int {
    return (year * 10000) + ((monthZeroBased + 1) * 100) + day
}

private fun dayKeyToYear(key: Int): Int = key / 10000
private fun dayKeyToMonthZeroBased(key: Int): Int = ((key / 100) % 100) - 1
private fun dayKeyToDay(key: Int): Int = key % 100

private fun dayKeyToDate(key: Int): Date {
    return Calendar.getInstance().apply {
        set(Calendar.YEAR, dayKeyToYear(key))
        set(Calendar.MONTH, dayKeyToMonthZeroBased(key))
        set(Calendar.DAY_OF_MONTH, dayKeyToDay(key))
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.time
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel = viewModel()
) {
    val allSessions by viewModel.sessions.collectAsState()
    val todayKey = remember { timestampToDayKey(System.currentTimeMillis()) }

    var selectedDayKey by rememberSaveable { mutableIntStateOf(todayKey) }
    var selectedFilter by rememberSaveable { mutableStateOf(HistoryFilter.ALL) }
    var showCalendarSheet by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    val currentLocale = Locale.getDefault()
    val fullDateFormat = remember(currentLocale) { SimpleDateFormat("dd MMM yyyy", currentLocale) }
    val timeOnlyFormat = remember(currentLocale) { SimpleDateFormat("HH:mm", currentLocale) }
    val shortDateTimeFormat = remember(currentLocale) { SimpleDateFormat("dd MMM HH:mm", currentLocale) }

    val sessionsByDay = remember(allSessions) {
        allSessions.groupBy { timestampToDayKey(it.endTime) }
    }

    val recordedDayKeys = remember(sessionsByDay) { sessionsByDay.keys }
    val daySessions = remember(sessionsByDay, selectedDayKey) {
        sessionsByDay[selectedDayKey].orEmpty()
    }

    val filteredDaySessions = remember(daySessions, selectedFilter) {
        when (selectedFilter) {
            HistoryFilter.ALL -> daySessions
            HistoryFilter.CHARGE -> daySessions.filter { it.sessionType == "CHARGE" }
            HistoryFilter.DISCHARGE -> daySessions.filter { it.sessionType != "CHARGE" }
        }
    }

    val dailySummary = remember(daySessions) {
        if (daySessions.isEmpty()) {
            null
        } else {
            var chargeCount = 0
            var dischargeCount = 0
            var chargeMah = 0f
            var dischargeMah = 0f
            var sotMs = 0L
            var tempSum = 0f
            var maxTemp = 0f

            for (s in daySessions) {
                if (s.sessionType == "CHARGE") {
                    chargeCount++
                    chargeMah += s.mahTransferred
                } else {
                    dischargeCount++
                    dischargeMah += s.mahTransferred
                    sotMs += s.screenOnDurationMs
                }
                tempSum += s.maxTemperatureC
                if (s.maxTemperatureC > maxTemp) maxTemp = s.maxTemperatureC
            }

            DailySummaryMetrics(
                chargeCount = chargeCount,
                dischargeCount = dischargeCount,
                totalChargeMah = chargeMah,
                totalDischargeMah = dischargeMah,
                totalSotMs = sotMs,
                avgPeakTempC = tempSum / daySessions.size,
                maxPeakTempC = maxTemp
            )
        }
    }

    val selectedDateLabel = remember(selectedDayKey, currentLocale) {
        fullDateFormat.format(dayKeyToDate(selectedDayKey))
    }
    val isViewingToday = selectedDayKey == todayKey

    val filterOptions = listOf(
        HistoryFilter.ALL to stringResource(R.string.history_filter_all),
        HistoryFilter.CHARGE to stringResource(R.string.history_filter_charge),
        HistoryFilter.DISCHARGE to stringResource(R.string.history_filter_discharge)
    )

    if (showDeleteConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            containerColor = DarkSurface,
            title = {
                Text(
                    text = stringResource(R.string.history_delete_dialog_title),
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.history_delete_dialog_body,
                        selectedDateLabel,
                        daySessions.size
                    ),
                    color = TextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteSessionsForDay(
                            year = dayKeyToYear(selectedDayKey),
                            monthZeroBased = dayKeyToMonthZeroBased(selectedDayKey),
                            dayOfMonth = dayKeyToDay(selectedDayKey)
                        )
                        showDeleteConfirmDialog = false
                        showCalendarSheet = false
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = OverheatRed)
                ) {
                    Text(
                        text = stringResource(R.string.history_delete_confirm_btn),
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text(
                        text = stringResource(R.string.update_dialog_btn_cancel),
                        color = TextSecondary
                    )
                }
            }
        )
    }

    if (showCalendarSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCalendarSheet = false },
            sheetState = sheetState,
            containerColor = DarkSurface
        ) {
            HistoryCalendarBottomSheet(
                todayKey = todayKey,
                selectedDayKey = selectedDayKey,
                recordedDayKeys = recordedDayKeys,
                sessionsByDay = sessionsByDay,
                selectedDateLabel = selectedDateLabel,
                onSelectDay = { dayKey ->
                    selectedDayKey = dayKey
                    showCalendarSheet = false
                },
                onJumpToday = {
                    selectedDayKey = todayKey
                    showCalendarSheet = false
                },
                onRequestDeleteSelectedDay = {
                    showDeleteConfirmDialog = true
                }
            )
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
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
                        text = if (isViewingToday) {
                            stringResource(R.string.history_today_label_fmt, selectedDateLabel)
                        } else {
                            selectedDateLabel
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isViewingToday) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = ElectricCyan.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f)),
                            modifier = Modifier.clickable { selectedDayKey = todayKey }
                        ) {
                            Text(
                                text = stringResource(R.string.history_btn_today),
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = DarkSurfaceVariant,
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.45f))
                    ) {
                        IconButton(
                            onClick = { showCalendarSheet = true },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DateRange,
                                contentDescription = stringResource(R.string.history_calendar_cd),
                                tint = ElectricCyan,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        if (dailySummary != null) {
            item {
                DailySummaryCard(
                    summary = dailySummary,
                    totalSessionsCount = daySessions.size
                )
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

        if (filteredDaySessions.isEmpty()) {
            item {
                TonalDarkCard(
                    accentColor = ElectricCyan,
                    highlighted = false,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Text(
                        text = when {
                            allSessions.isEmpty() -> stringResource(R.string.history_empty)
                            daySessions.isEmpty() -> stringResource(R.string.history_empty_day, selectedDateLabel)
                            else -> stringResource(R.string.history_empty_filtered)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    if (allSessions.isNotEmpty() && daySessions.isEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        GradientActionButton(
                            text = stringResource(R.string.history_open_calendar_btn),
                            onClick = { showCalendarSheet = true },
                            accentStart = ElectricCyan,
                            accentEnd = ChargeGreen
                        )
                    }
                }
            }
        } else {
            items(filteredDaySessions, key = { it.sessionId }) { session ->
                val startKey = timestampToDayKey(session.startTime)
                val endKey = timestampToDayKey(session.endTime)
                val timeRangeText = if (startKey == endKey) {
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

@Composable
private fun DailySummaryCard(
    summary: DailySummaryMetrics,
    totalSessionsCount: Int
) {
    val sotText = formatHistoryDurationRes(summary.totalSotMs)
    val avgTempText = String.format(Locale.US, "%.1f", summary.avgPeakTempC)
    val maxTempText = String.format(Locale.US, "%.1f", summary.maxPeakTempC)
    val isHotDay = summary.maxPeakTempC >= 40.0f

    TonalDarkCard(
        accentColor = ElectricCyan,
        secondaryAccent = ChargeGreen,
        highlighted = true,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.history_daily_summary_title),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            StatusPillBadge(
                text = stringResource(
                    R.string.history_daily_counts_pill,
                    summary.chargeCount,
                    summary.dischargeCount
                ),
                color = ElectricCyan
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.history_summary_charge),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Text(
                    text = String.format(Locale.US, "+%.0f mAh", summary.totalChargeMah),
                    style = MaterialTheme.typography.titleMedium,
                    color = ChargeGreen,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.history_summary_discharge),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Text(
                    text = String.format(Locale.US, "-%.0f mAh", summary.totalDischargeMah),
                    style = MaterialTheme.typography.titleMedium,
                    color = DischargeAmber,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.history_summary_sot),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    InfoHelpIconButton(
                        title = stringResource(R.string.info_sot_title),
                        description = stringResource(R.string.info_sot_desc)
                    )
                }
                Text(
                    text = sotText,
                    style = MaterialTheme.typography.titleMedium,
                    color = ElectricCyan,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = DarkOutline.copy(alpha = 0.6f))
        Spacer(modifier = Modifier.height(7.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.history_summary_temp_avg_max, avgTempText, maxTempText),
                style = MaterialTheme.typography.labelSmall,
                color = if (isHotDay) OverheatRed else TextSecondary,
                fontWeight = if (isHotDay) FontWeight.SemiBold else FontWeight.Normal
            )
            Text(
                text = stringResource(R.string.history_count_pill, totalSessionsCount),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun HistoryCalendarBottomSheet(
    todayKey: Int,
    selectedDayKey: Int,
    recordedDayKeys: Set<Int>,
    sessionsByDay: Map<Int, List<ChargeSessionEntity>>,
    selectedDateLabel: String,
    onSelectDay: (Int) -> Unit,
    onJumpToday: () -> Unit,
    onRequestDeleteSelectedDay: () -> Unit
) {
    var displayYear by remember(selectedDayKey) { mutableIntStateOf(dayKeyToYear(selectedDayKey)) }
    var displayMonth by remember(selectedDayKey) { mutableIntStateOf(dayKeyToMonthZeroBased(selectedDayKey)) }

    val currentLocale = Locale.getDefault()
    val monthHeaderFormat = remember(currentLocale) { SimpleDateFormat("MMMM yyyy", currentLocale) }

    val monthLabel = remember(displayYear, displayMonth, currentLocale) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, displayYear)
            set(Calendar.MONTH, displayMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        monthHeaderFormat.format(cal.time)
    }

    val daysInMonthAndOffset = remember(displayYear, displayMonth) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, displayYear)
            set(Calendar.MONTH, displayMonth)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK) // 1=Sun .. 7=Sat
        val mondayBasedOffset = (firstDayOfWeek + 5) % 7 // 0=Mon .. 6=Sun
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        mondayBasedOffset to maxDay
    }

    val leadingBlanks = daysInMonthAndOffset.first
    val totalDays = daysInMonthAndOffset.second
    val totalCells = ((leadingBlanks + totalDays + 6) / 7) * 7
    val selectedDaySessionCount = sessionsByDay[selectedDayKey]?.size ?: 0

    val weekdayLabels = listOf(
        stringResource(R.string.cal_mon),
        stringResource(R.string.cal_tue),
        stringResource(R.string.cal_wed),
        stringResource(R.string.cal_thu),
        stringResource(R.string.cal_fri),
        stringResource(R.string.cal_sat),
        stringResource(R.string.cal_sun)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = stringResource(R.string.history_calendar_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.history_calendar_recorded_days, recordedDayKeys.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            OutlinedButton(
                onClick = onJumpToday,
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    text = stringResource(R.string.history_btn_today),
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        TonalDarkCard(
            accentColor = ElectricCyan,
            highlighted = false,
            contentPadding = PaddingValues(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (displayMonth == 0) {
                            displayMonth = 11
                            displayYear -= 1
                        } else {
                            displayMonth -= 1
                        }
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowLeft,
                        contentDescription = null,
                        tint = TextPrimary
                    )
                }

                Text(
                    text = monthLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )

                IconButton(
                    onClick = {
                        if (displayMonth == 11) {
                            displayMonth = 0
                            displayYear += 1
                        } else {
                            displayMonth += 1
                        }
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = TextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                weekdayLabels.forEach { dayName ->
                    Text(
                        text = dayName,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            val rows = totalCells / 7
            for (r in 0 until rows) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    for (c in 0 until 7) {
                        val cellIndex = (r * 7) + c
                        val dayNum = cellIndex - leadingBlanks + 1
                        if (dayNum in 1..totalDays) {
                            val key = makeDayKey(displayYear, displayMonth, dayNum)
                            val hasLogs = recordedDayKeys.contains(key)
                            val isSelected = key == selectedDayKey
                            val isToday = key == todayKey
                            val canSelect = hasLogs || isToday

                            val tileShape = RoundedCornerShape(10.dp)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(tileShape)
                                    .then(
                                        when {
                                            isSelected -> Modifier.background(
                                                Brush.linearGradient(
                                                    colors = listOf(ElectricCyan, ChargeGreen)
                                                )
                                            )
                                            isToday -> Modifier
                                                .background(ElectricCyan.copy(alpha = 0.12f))
                                                .border(1.dp, ElectricCyan.copy(alpha = 0.55f), tileShape)
                                            hasLogs -> Modifier.background(DarkSurfaceVariant.copy(alpha = 0.85f))
                                            else -> Modifier
                                        }
                                    )
                                    .clickable(enabled = canSelect) { onSelectDay(key) },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = dayNum.toString(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = when {
                                            isSelected -> AmoledBlack
                                            hasLogs || isToday -> TextPrimary
                                            else -> TextSecondary.copy(alpha = 0.35f)
                                        },
                                        fontWeight = if (isSelected || hasLogs || isToday) FontWeight.Bold else FontWeight.Normal
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(4.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when {
                                                    hasLogs && isSelected -> AmoledBlack
                                                    hasLogs -> ElectricCyan
                                                    else -> Color.Transparent
                                                }
                                            )
                                    )
                                }
                            }
                        } else {
                            Spacer(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = selectedDateLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.history_count_pill, selectedDaySessionCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = onRequestDeleteSelectedDay,
                enabled = selectedDaySessionCount > 0,
                border = BorderStroke(
                    1.dp,
                    if (selectedDaySessionCount > 0) OverheatRed.copy(alpha = 0.8f) else DarkOutline
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Delete,
                    contentDescription = null,
                    tint = if (selectedDaySessionCount > 0) OverheatRed else TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.history_btn_delete_day),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selectedDaySessionCount > 0) OverheatRed else TextSecondary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(22.dp))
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
