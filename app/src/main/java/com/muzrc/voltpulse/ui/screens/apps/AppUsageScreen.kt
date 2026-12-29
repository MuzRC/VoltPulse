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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.muzrc.voltpulse.R
import com.muzrc.voltpulse.core.shizuku.AppRestrictionState
import com.muzrc.voltpulse.core.usage.AppBatteryInsight
import com.muzrc.voltpulse.core.usage.AppUsageTracker
import com.muzrc.voltpulse.ui.components.formatHoursToHm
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
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppUsageScreen(
    viewModel: AppUsageViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsState()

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

    uiState.selectedApp?.let { selectedInsight ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { viewModel.selectApp(null) },
            sheetState = sheetState,
            containerColor = DarkSurfaceVariant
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
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.apps_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { viewModel.refreshData() }) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.apps_refresh_cd),
                        tint = ElectricCyan
                    )
                }
            }
        }

        if (!uiState.hasPermission) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSurface),
                    border = BorderStroke(1.dp, DarkOutline)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = stringResource(R.string.apps_perm_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = DischargeAmber
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.apps_perm_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { AppUsageTracker.openUsageAccessSettings(context) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = AmoledBlack
                            )
                        ) {
                            Text(stringResource(R.string.apps_perm_btn))
                        }
                    }
                }
            }
        } else {
            item {
                TotalUsageSummaryCard(uiState = uiState)
            }

            if (uiState.appInsights.isEmpty() && !uiState.isLoading) {
                item {
                    Text(
                        text = stringResource(R.string.apps_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            } else {
                item {
                    Text(
                        text = stringResource(R.string.apps_tap_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }

                items(uiState.appInsights, key = { it.packageName }) { item ->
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
    val timeFormat = remember(currentLocale) { SimpleDateFormat("HH:mm:ss", currentLocale) }
    val pctFormatted = String.format(Locale.US, "%.1f", uiState.totalDrainPercentOfBattery)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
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
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (uiState.isShizukuActive) ChargeGreen.copy(alpha = 0.16f) else DarkOutline
                ) {
                    Text(
                        text = if (uiState.isShizukuActive) {
                            stringResource(R.string.apps_mode_shizuku)
                        } else {
                            stringResource(R.string.apps_mode_standard)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (uiState.isShizukuActive) ChargeGreen else TextSecondary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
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
                    style = MaterialTheme.typography.displayMedium,
                    color = ElectricCyan
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.apps_capacity_pct, pctFormatted),
                    style = MaterialTheme.typography.bodyMedium,
                    color = DischargeAmber,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = DarkOutline)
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
                        style = MaterialTheme.typography.titleMedium,
                        color = ChargeGreen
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
                        style = MaterialTheme.typography.titleMedium,
                        color = DischargeAmber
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
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                }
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

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        border = BorderStroke(1.dp, DarkOutline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = insight.appLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = ElectricCyan.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.1f%%", insight.percentageOfTotalDrain),
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        R.string.apps_row_screen_bg,
                        formatHoursToHm(fgHours),
                        formatHoursToHm(bgHours)
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.apps_row_peak_diag,
                        insight.peakHourRange,
                        insight.diagnosisTitle
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (bgHours >= 4f) OverheatRed else TextSecondary
                )
            }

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
            .padding(horizontal = 20.dp, vertical = 8.dp)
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
                    color = TextPrimary
                )
                Text(
                    text = insight.packageName,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = String.format(
                        Locale.US,
                        "%s%.0f mAh",
                        if (insight.isShizukuSystemMeasured) "" else "~",
                        insight.totalEstimatedMah
                    ),
                    style = MaterialTheme.typography.headlineSmall,
                    color = DischargeAmber
                )
                Text(
                    text = stringResource(R.string.apps_pct_of_total, pctTotalStr),
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface),
            border = BorderStroke(1.dp, DarkOutline)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.apps_detail_screen, formatHoursToHm(fgHours)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = ChargeGreen
                    )
                    Text(
                        text = stringResource(R.string.apps_detail_bg, formatHoursToHm(bgHours)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = DischargeAmber
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Bolt,
                        contentDescription = null,
                        tint = OverheatRed,
                        modifier = Modifier.size(16.dp)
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
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = stringResource(R.string.apps_detail_hourly_title),
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
        Spacer(modifier = Modifier.height(8.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface),
            border = BorderStroke(1.dp, DarkOutline)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                val maxSlotMah = insight.hourlyBreakdown.maxOfOrNull { it.estimatedMah }?.coerceAtLeast(1f) ?: 1f

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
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

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LegendDot(color = OverheatRed, text = stringResource(R.string.apps_legend_peak))
                    LegendDot(color = ElectricCyan, text = stringResource(R.string.apps_legend_screen))
                    LegendDot(color = DischargeAmber, text = stringResource(R.string.apps_legend_bg))
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = CardDefaults.cardColors(containerColor = DarkSurface),
            border = BorderStroke(1.dp, ChargeGreen.copy(alpha = 0.4f))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Lightbulb,
                        contentDescription = null,
                        tint = ChargeGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.apps_detail_recommendations, insight.diagnosisTitle),
                        style = MaterialTheme.typography.titleMedium,
                        color = ChargeGreen
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                insight.recommendations.forEach { tip ->
                    Row(
                        modifier = Modifier.padding(vertical = 3.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "• ",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ElectricCyan
                        )
                        Text(
                            text = tip,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        feedbackMessage?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodyMedium,
                color = ChargeGreen,
                modifier = Modifier.padding(bottom = 10.dp)
            )
        }

        if (isShizukuActive) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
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
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.apps_shizuku_status_bg, bgStatusText),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (restrictionState?.backgroundRestricted == true) DischargeAmber else TextSecondary
                            )
                            Text(
                                text = stringResource(R.string.apps_shizuku_status_wakelock, wlStatusText),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (restrictionState?.wakeLockRestricted == true) DischargeAmber else TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = stringResource(R.string.apps_shizuku_status_bucket, bucketText),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (restrictionState?.isRestrictedBucket == true) DischargeAmber else TextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = onRestrictShizuku,
                enabled = !isApplyingAction,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ChargeGreen,
                    contentColor = AmoledBlack
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Block,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.apps_btn_restrict_shizuku))
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = onBlockWakeLockShizuku,
                enabled = !isApplyingAction,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, DischargeAmber)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = DischargeAmber,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.apps_btn_block_wakelock), color = DischargeAmber)
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = onSetStandbyBucketShizuku,
                enabled = !isApplyingAction,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ElectricCyan)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Snooze,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.apps_btn_standby_bucket), color = ElectricCyan)
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = onUnrestrictShizuku,
                enabled = !isApplyingAction,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ChargeGreen)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = null,
                    tint = ChargeGreen,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.apps_btn_unrestrict_shizuku), color = ChargeGreen)
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = onForceStopShizuku,
                enabled = !isApplyingAction,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, OverheatRed)
            ) {
                Icon(
                    imageVector = Icons.Outlined.PowerSettingsNew,
                    contentDescription = null,
                    tint = OverheatRed,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.apps_btn_force_stop), color = OverheatRed)
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        OutlinedButton(
            onClick = onOpenAppSettings,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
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

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun LegendDot(color: androidx.compose.ui.graphics.Color, text: String) {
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
