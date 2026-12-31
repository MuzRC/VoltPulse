package com.muzrc.voltpulse.ui.screens.apps

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.muzrc.voltpulse.R
import com.muzrc.voltpulse.core.shizuku.AppRestrictionState
import com.muzrc.voltpulse.core.usage.AppBatteryInsight
import com.muzrc.voltpulse.core.usage.AppUsageTracker
import com.muzrc.voltpulse.ui.components.GradientActionButton
import com.muzrc.voltpulse.ui.components.SegmentedPillRow
import com.muzrc.voltpulse.ui.components.StatusPillBadge
import com.muzrc.voltpulse.ui.components.TonalDarkCard
import com.muzrc.voltpulse.ui.components.formatHoursToHm
import com.muzrc.voltpulse.ui.theme.ChargeGreen
import com.muzrc.voltpulse.ui.theme.DarkOutline
import com.muzrc.voltpulse.ui.theme.DarkSurface
import com.muzrc.voltpulse.ui.theme.DarkSurfaceVariant
import com.muzrc.voltpulse.ui.theme.DischargeAmber
import com.muzrc.voltpulse.ui.theme.ElectricCyan
import com.muzrc.voltpulse.ui.theme.OverheatRed
import com.muzrc.voltpulse.ui.theme.TextPrimary
import com.muzrc.voltpulse.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class AppUsageFilter {
    ALL, SCREEN, BACKGROUND
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppUsageScreen(
    viewModel: AppUsageViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsState()
    var selectedFilter by rememberSaveable { mutableStateOf(AppUsageFilter.ALL) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshData()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(uiState.hasPermission) {
        if (uiState.hasPermission) {
            while (true) {
                delay(30_000L)
                viewModel.refreshData()
            }
        }
    }

    val filteredInsights = remember(uiState.appInsights, selectedFilter) {
        when (selectedFilter) {
            AppUsageFilter.ALL -> uiState.appInsights
            AppUsageFilter.SCREEN -> uiState.appInsights
                .filter { it.foregroundTimeMs >= 60_000L }
                .sortedByDescending { it.foregroundTimeMs }
            AppUsageFilter.BACKGROUND -> uiState.appInsights
                .filter { it.backgroundTimeMs >= 60_000L || it.backgroundTimeMs > it.foregroundTimeMs }
                .sortedByDescending { it.backgroundTimeMs }
        }
    }

    val filterOptions = listOf(
        AppUsageFilter.ALL to stringResource(R.string.apps_filter_all),
        AppUsageFilter.SCREEN to stringResource(R.string.apps_filter_screen),
        AppUsageFilter.BACKGROUND to stringResource(R.string.apps_filter_background)
    )

    uiState.selectedApp?.let { selectedInsight ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { viewModel.selectApp(null) },
            sheetState = sheetState,
            containerColor = DarkSurface
        ) {
            AppDetailBottomSheetContent(
                insight = selectedInsight,
                isShizukuActive = uiState.isShizukuActive,
                restrictionState = uiState.selectedAppRestriction,
                isLoadingRestriction = uiState.isLoadingAppRestriction,
                isApplyingAction = uiState.isApplyingAppAction,
                feedbackMessage = uiState.actionFeedbackMessage,
                onRestrictShizuku = {
                    viewModel.restrictAppWithShizuku(
                        selectedInsight.packageName,
                        selectedInsight.appLabel
                    )
                },
                onBlockWakeLockShizuku = {
                    viewModel.blockWakeLockWithShizuku(
                        selectedInsight.packageName,
                        selectedInsight.appLabel
                    )
                },
                onSetStandbyBucketShizuku = {
                    viewModel.setRestrictedStandbyBucketWithShizuku(
                        selectedInsight.packageName,
                        selectedInsight.appLabel
                    )
                },
                onUnrestrictShizuku = {
                    viewModel.unrestrictAppWithShizuku(
                        selectedInsight.packageName,
                        selectedInsight.appLabel
                    )
                },
                onForceStopShizuku = {
                    viewModel.forceStopAppWithShizuku(
                        selectedInsight.packageName,
                        selectedInsight.appLabel
                    )
                },
                onOpenAppSettings = {
                    AppUsageTracker.openAppInfoSettings(context, selectedInsight.packageName)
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
                        text = stringResource(R.string.apps_title_minimal),
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(R.string.apps_subtitle_minimal),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = DarkSurfaceVariant,
                    border = BorderStroke(1.dp, DarkOutline)
                ) {
                    IconButton(
                        onClick = { viewModel.refreshData() },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.apps_refresh_cd),
                            tint = ElectricCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        if (!uiState.hasPermission) {
            item {
                TonalDarkCard(
                    accentColor = DischargeAmber,
                    secondaryAccent = ElectricCyan,
                    highlighted = true,
                    contentPadding = PaddingValues(16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.apps_perm_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = DischargeAmber,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.apps_perm_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    GradientActionButton(
                        text = stringResource(R.string.apps_perm_btn),
                        onClick = { AppUsageTracker.openUsageAccessSettings(context) },
                        modifier = Modifier.fillMaxWidth(),
                        accentStart = ElectricCyan,
                        accentEnd = ChargeGreen
                    )
                }
            }
        } else {
            item {
                TotalUsageSummaryCard(uiState = uiState)
            }

            item {
                SegmentedPillRow(
                    options = filterOptions,
                    selected = selectedFilter,
                    onSelect = { selectedFilter = it },
                    accentStart = when (selectedFilter) {
                        AppUsageFilter.SCREEN -> ChargeGreen
                        AppUsageFilter.BACKGROUND -> DischargeAmber
                        AppUsageFilter.ALL -> ElectricCyan
                    },
                    accentEnd = when (selectedFilter) {
                        AppUsageFilter.SCREEN -> ElectricCyan
                        AppUsageFilter.BACKGROUND -> OverheatRed
                        AppUsageFilter.ALL -> ChargeGreen
                    }
                )
            }

            if (filteredInsights.isEmpty() && !uiState.isLoading) {
                item {
                    TonalDarkCard(
                        highlighted = false,
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        Text(
                            text = if (uiState.appInsights.isEmpty()) {
                                stringResource(R.string.apps_empty)
                            } else {
                                stringResource(R.string.apps_empty_filtered)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.apps_tap_hint_short),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.apps_count_label, filteredInsights.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                items(filteredInsights, key = { it.packageName }) { item ->
                    AppUsageRowCard(
                        insight = item,
                        onClick = { viewModel.selectApp(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TotalUsageSummaryCard(uiState: AppUsageUiState) {
    val currentLocale = Locale.getDefault()
    val timeFormat = remember(currentLocale) { SimpleDateFormat("HH:mm", currentLocale) }
    val pctFormatted = String.format(Locale.US, "%.1f", uiState.totalDrainPercentOfBattery)

    TonalDarkCard(
        accentColor = ElectricCyan,
        secondaryAccent = ChargeGreen,
        highlighted = true,
        contentPadding = PaddingValues(15.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.apps_summary_title),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            StatusPillBadge(
                text = if (uiState.isShizukuActive) {
                    stringResource(R.string.apps_mode_shizuku)
                } else {
                    stringResource(R.string.apps_mode_standard)
                },
                color = if (uiState.isShizukuActive) ChargeGreen else TextSecondary,
                pulsing = uiState.isShizukuActive
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = String.format(
                    Locale.US,
                    "%s%.0f mAh",
                    if (uiState.isShizukuActive) "" else "~",
                    uiState.totalDrainMah
                ),
                style = MaterialTheme.typography.displaySmall,
                color = ElectricCyan,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.apps_capacity_pct, pctFormatted),
                style = MaterialTheme.typography.labelMedium,
                color = DischargeAmber,
                modifier = Modifier.padding(bottom = 5.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = DarkOutline.copy(alpha = 0.65f))
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = stringResource(R.string.apps_screen_active),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Text(
                    text = String.format(Locale.US, "~%.0f mAh", uiState.screenDrainMah),
                    style = MaterialTheme.typography.titleSmall,
                    color = ChargeGreen,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Column {
                Text(
                    text = stringResource(R.string.apps_background),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Text(
                    text = String.format(Locale.US, "~%.0f mAh", uiState.backgroundDrainMah),
                    style = MaterialTheme.typography.titleSmall,
                    color = DischargeAmber,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(R.string.apps_auto_update),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Text(
                    text = timeFormat.format(Date(uiState.lastUpdatedTimestamp)),
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun AppUsageRowCard(
    insight: AppBatteryInsight,
    onClick: () -> Unit
) {
    val fgHours = insight.foregroundTimeMs / 3_600_000f
    val bgHours = insight.backgroundTimeMs / 3_600_000f
    val isHighBg = bgHours >= 4f || (bgHours >= 1f && bgHours > fgHours * 2f)
    val totalMs = (insight.foregroundTimeMs + insight.backgroundTimeMs).coerceAtLeast(1L).toFloat()
    val screenRatio = (insight.foregroundTimeMs / totalMs).coerceIn(0f, 1f)
    val bgRatio = (insight.backgroundTimeMs / totalMs).coerceIn(0f, 1f)

    TonalDarkCard(
        modifier = Modifier.clickable(onClick = onClick),
        accentColor = if (isHighBg) OverheatRed else ElectricCyan,
        highlighted = false,
        contentPadding = PaddingValues(13.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = insight.appLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    StatusPillBadge(
                        text = String.format(Locale.US, "%.1f%%", insight.percentageOfTotalDrain),
                        color = if (isHighBg) DischargeAmber else ElectricCyan
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        R.string.apps_row_screen_bg,
                        formatHoursToHm(fgHours),
                        formatHoursToHm(bgHours)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.apps_row_peak_diag,
                        insight.peakHourRange,
                        insight.diagnosisTitle
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isHighBg) OverheatRed else TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = String.format(
                        Locale.US,
                        "%s%.0f mAh",
                        if (insight.isShizukuSystemMeasured) "" else "~",
                        insight.totalEstimatedMah
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = DischargeAmber,
                    fontWeight = FontWeight.Bold
                )
                if (insight.isShizukuSystemMeasured) {
                    Text(
                        text = stringResource(R.string.apps_system_measured),
                        style = MaterialTheme.typography.labelSmall,
                        color = ChargeGreen
                    )
                }
            }
        }

        // Subtle dual proportion bar (Screen = Cyan/Green, Background = Amber)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(DarkOutline.copy(alpha = 0.6f))
        ) {
            if (screenRatio > 0.01f) {
                Box(
                    modifier = Modifier
                        .weight(screenRatio)
                        .height(3.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(ElectricCyan, ChargeGreen)
                            )
                        )
                )
            }
            if (bgRatio > 0.01f) {
                Box(
                    modifier = Modifier
                        .weight(bgRatio)
                        .height(3.dp)
                        .background(if (isHighBg) OverheatRed else DischargeAmber)
                )
            }
        }
    }
}

@Composable
private fun AppDetailBottomSheetContent(
    insight: AppBatteryInsight,
    isShizukuActive: Boolean,
    restrictionState: AppRestrictionState?,
    isLoadingRestriction: Boolean,
    isApplyingAction: Boolean,
    feedbackMessage: String?,
    onRestrictShizuku: () -> Unit,
    onBlockWakeLockShizuku: () -> Unit,
    onSetStandbyBucketShizuku: () -> Unit,
    onUnrestrictShizuku: () -> Unit,
    onForceStopShizuku: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    val fgHours = insight.foregroundTimeMs / 3_600_000f
    val bgHours = insight.backgroundTimeMs / 3_600_000f
    val pctTotalStr = String.format(Locale.US, "%.1f", insight.percentageOfTotalDrain)
    val peakMahStr = String.format(Locale.US, "%.0f", insight.peakHourMah)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = insight.appLabel,
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = insight.packageName,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = String.format(
                        Locale.US,
                        "%s%.0f mAh",
                        if (insight.isShizukuSystemMeasured) "" else "~",
                        insight.totalEstimatedMah
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    color = DischargeAmber,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.apps_pct_of_total, pctTotalStr),
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
            }
        }

        TonalDarkCard(
            accentColor = ElectricCyan,
            highlighted = false,
            contentPadding = PaddingValues(13.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.apps_detail_screen, formatHoursToHm(fgHours)),
                    style = MaterialTheme.typography.bodySmall,
                    color = ChargeGreen,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = stringResource(R.string.apps_detail_bg, formatHoursToHm(bgHours)),
                    style = MaterialTheme.typography.bodySmall,
                    color = DischargeAmber,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Bolt,
                    contentDescription = null,
                    tint = OverheatRed,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(
                        R.string.apps_detail_peak_hour,
                        insight.peakHourRange,
                        peakMahStr
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = OverheatRed,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        TonalDarkCard(
            accentColor = ElectricCyan,
            highlighted = false,
            contentPadding = PaddingValues(13.dp)
        ) {
            Text(
                text = stringResource(R.string.apps_detail_hourly_title),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(8.dp))

            val maxSlotMah = insight.hourlyBreakdown.maxOfOrNull { it.estimatedMah }?.coerceAtLeast(1f) ?: 1f

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(115.dp)
            ) {
                val barCount = insight.hourlyBreakdown.size
                if (barCount > 0) {
                    val totalSpacing = 4.dp.toPx() * (barCount - 1)
                    val barWidth = ((size.width - totalSpacing) / barCount).coerceAtLeast(2f)

                    insight.hourlyBreakdown.forEachIndexed { index, slot ->
                        val ratio = (slot.estimatedMah / maxSlotMah).coerceIn(0.04f, 1f)
                        val barHeight = size.height * ratio
                        val left = index * (barWidth + 4.dp.toPx())
                        val top = size.height - barHeight

                        val isPeak = slot.estimatedMah >= maxSlotMah * 0.85f && slot.estimatedMah > 0.5f
                        val barColor = when {
                            isPeak -> OverheatRed
                            slot.foregroundMinutes > slot.backgroundMinutes -> ElectricCyan
                            else -> DischargeAmber
                        }

                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(left, top),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val firstLabel = insight.hourlyBreakdown.firstOrNull()?.hourLabel ?: "00:00"
                val midLabel = insight.hourlyBreakdown.getOrNull(12)?.hourLabel ?: "12:00"
                val lastLabel = insight.hourlyBreakdown.lastOrNull()?.hourLabel ?: "23:00"
                Text(text = firstLabel, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text(text = midLabel, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                Text(text = lastLabel, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LegendDot(color = OverheatRed, text = stringResource(R.string.apps_legend_peak))
                LegendDot(color = ElectricCyan, text = stringResource(R.string.apps_legend_screen))
                LegendDot(color = DischargeAmber, text = stringResource(R.string.apps_legend_bg))
            }
        }

        TonalDarkCard(
            accentColor = ChargeGreen,
            highlighted = true,
            contentPadding = PaddingValues(13.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Lightbulb,
                    contentDescription = null,
                    tint = ChargeGreen,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = insight.diagnosisTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = ChargeGreen,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            insight.recommendations.forEach { tip ->
                Row(
                    modifier = Modifier.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Text(
                        text = "• ",
                        style = MaterialTheme.typography.bodySmall,
                        color = ElectricCyan
                    )
                    Text(
                        text = tip,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                }
            }
        }

        feedbackMessage?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.labelMedium,
                color = ChargeGreen,
                fontWeight = FontWeight.Medium
            )
        }

        if (isShizukuActive) {
            TonalDarkCard(
                accentColor = ElectricCyan,
                secondaryAccent = ChargeGreen,
                highlighted = true,
                contentPadding = PaddingValues(13.dp)
            ) {
                Text(
                    text = stringResource(R.string.apps_shizuku_controls_title),
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                if (isLoadingRestriction && restrictionState == null) {
                    Text(
                        text = stringResource(R.string.apps_shizuku_status_loading),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                } else {
                    val bgStatusText = when {
                        restrictionState == null -> stringResource(R.string.apps_shizuku_state_unknown)
                        restrictionState.backgroundRestricted -> stringResource(R.string.apps_shizuku_state_restricted)
                        else -> stringResource(R.string.apps_shizuku_state_normal)
                    }
                    val wlStatusText = when {
                        restrictionState == null -> stringResource(R.string.apps_shizuku_state_unknown)
                        restrictionState.wakeLockRestricted -> stringResource(R.string.apps_shizuku_state_blocked)
                        else -> stringResource(R.string.apps_shizuku_state_normal)
                    }
                    val bucketText = restrictionState?.standbyBucket
                        ?: stringResource(R.string.apps_shizuku_state_unknown)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusPillBadge(
                            text = stringResource(R.string.apps_shizuku_status_bg, bgStatusText),
                            color = if (restrictionState?.backgroundRestricted == true) DischargeAmber else TextSecondary
                        )
                        StatusPillBadge(
                            text = stringResource(R.string.apps_shizuku_status_wakelock, wlStatusText),
                            color = if (restrictionState?.wakeLockRestricted == true) DischargeAmber else TextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    StatusPillBadge(
                        text = stringResource(R.string.apps_shizuku_status_bucket, bucketText),
                        color = if (restrictionState?.isRestrictedBucket == true) DischargeAmber else ElectricCyan
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Compact 2-column Shizuku controls grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactSheetActionButton(
                        icon = Icons.Outlined.Block,
                        label = stringResource(R.string.apps_btn_restrict_short),
                        color = ChargeGreen,
                        enabled = !isApplyingAction,
                        onClick = onRestrictShizuku,
                        modifier = Modifier.weight(1f)
                    )
                    CompactSheetActionButton(
                        icon = Icons.Outlined.Lock,
                        label = stringResource(R.string.apps_btn_wakelock_short),
                        color = DischargeAmber,
                        enabled = !isApplyingAction,
                        onClick = onBlockWakeLockShizuku,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactSheetActionButton(
                        icon = Icons.Outlined.Snooze,
                        label = stringResource(R.string.apps_btn_bucket_short),
                        color = ElectricCyan,
                        enabled = !isApplyingAction,
                        onClick = onSetStandbyBucketShizuku,
                        modifier = Modifier.weight(1f)
                    )
                    CompactSheetActionButton(
                        icon = Icons.Outlined.Refresh,
                        label = stringResource(R.string.apps_btn_unrestrict_short),
                        color = ChargeGreen,
                        enabled = !isApplyingAction,
                        onClick = onUnrestrictShizuku,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CompactSheetActionButton(
                        icon = Icons.Outlined.PowerSettingsNew,
                        label = stringResource(R.string.apps_btn_forcestop_short),
                        color = OverheatRed,
                        enabled = !isApplyingAction,
                        onClick = onForceStopShizuku,
                        modifier = Modifier.weight(1f)
                    )
                    CompactSheetActionButton(
                        icon = Icons.Outlined.Settings,
                        label = stringResource(R.string.apps_btn_appinfo_short),
                        color = ElectricCyan,
                        enabled = true,
                        onClick = onOpenAppSettings,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            OutlinedButton(
                onClick = onOpenAppSettings,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f))
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.apps_btn_open_settings), color = ElectricCyan)
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
    }
}

@Composable
private fun CompactSheetActionButton(
    icon: ImageVector,
    label: String,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, color.copy(alpha = if (enabled) 0.7f else 0.3f)),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) color else TextSecondary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (enabled) color else TextSecondary,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LegendDot(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color = color, shape = CircleShape)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = text, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}
