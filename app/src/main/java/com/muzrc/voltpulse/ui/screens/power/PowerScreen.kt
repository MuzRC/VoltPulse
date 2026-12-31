package com.muzrc.voltpulse.ui.screens.power

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.muzrc.voltpulse.R
import com.muzrc.voltpulse.core.power.AutoPowerSaverConfig
import com.muzrc.voltpulse.core.power.AutoPowerSaverReason
import com.muzrc.voltpulse.core.power.AutoPowerSaverState
import com.muzrc.voltpulse.core.power.ChargeAlertConfig
import com.muzrc.voltpulse.core.power.StandbyBoosterStatus
import com.muzrc.voltpulse.core.power.SystemPowerController
import com.muzrc.voltpulse.core.shizuku.ShizukuStatus
import com.muzrc.voltpulse.ui.components.CollapsibleHeaderChevron
import com.muzrc.voltpulse.ui.components.CompactStepperRow
import com.muzrc.voltpulse.ui.components.GradientActionButton
import com.muzrc.voltpulse.ui.components.InfoHelpIconButton
import com.muzrc.voltpulse.ui.components.MinimalSwitchRow
import com.muzrc.voltpulse.ui.components.SegmentedPillRow
import com.muzrc.voltpulse.ui.components.StatusPillBadge
import com.muzrc.voltpulse.ui.components.TonalDarkCard
import com.muzrc.voltpulse.ui.screens.settings.SettingsViewModel
import com.muzrc.voltpulse.ui.theme.AmoledBlack
import com.muzrc.voltpulse.ui.theme.ChargeGreen
import com.muzrc.voltpulse.ui.theme.DarkOutline
import com.muzrc.voltpulse.ui.theme.DischargeAmber
import com.muzrc.voltpulse.ui.theme.ElectricCyan
import com.muzrc.voltpulse.ui.theme.TextPrimary
import com.muzrc.voltpulse.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun PowerScreen(
    viewModel: SettingsViewModel = viewModel(),
    onOpenSettings: () -> Unit = {}
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val permissionsState by viewModel.permissionsState.collectAsState()
    val shizukuStatus by viewModel.shizukuStatus.collectAsState()
    val autoPowerConfig by viewModel.autoPowerConfig.collectAsState()
    val autoPowerState by viewModel.autoPowerState.collectAsState()
    val autoPowerFeedback by viewModel.autoPowerFeedback.collectAsState()
    val standbyBoosterFeedback by viewModel.standbyBoosterFeedback.collectAsState()
    val deepDozeFeedback by viewModel.deepDozeFeedback.collectAsState()
    val chargeAlertConfig by viewModel.chargeAlertConfig.collectAsState()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshShizukuStatus()
                viewModel.refreshPermissionsStatus()
                viewModel.refreshAutoPowerState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = stringResource(R.string.power_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.power_subtitle),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary
                )
            }
        }

        if (!autoPowerState.hasPermission) {
            item {
                TonalDarkCard(
                    accentColor = DischargeAmber,
                    secondaryAccent = DischargeAmber,
                    highlighted = true,
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.power_perm_banner_title),
                                style = MaterialTheme.typography.bodyMedium,
                                color = DischargeAmber,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(R.string.power_perm_banner_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        GradientActionButton(
                            text = stringResource(R.string.power_btn_open_settings),
                            onClick = onOpenSettings,
                            accentStart = DischargeAmber,
                            accentEnd = DischargeAmber
                        )
                    }
                }
            }
        }

        if (autoPowerState.supportsOplusSecureRefreshRate && autoPowerState.hasPermission) {
            item {
                QuickRefreshRateCard(
                    state = autoPowerState,
                    onSelectMode = { viewModel.setManualOplusRefreshMode(it) }
                )
            }
        }

        item {
            MinimalAutoPowerSaverCard(
                config = autoPowerConfig,
                state = autoPowerState,
                shizukuStatus = shizukuStatus,
                feedback = autoPowerFeedback,
                onMasterToggle = { viewModel.setAutoPowerEnabled(it) },
                onOverheatToggle = { viewModel.setAutoPowerOverheatEnabled(it) },
                onLowBatteryToggle = { viewModel.setAutoPowerLowBatteryEnabled(it) },
                onReduceAnimationsToggle = { viewModel.setReduceAnimationsEnabled(it) },
                onReduceRefreshRateToggle = { viewModel.setReduceRefreshRateEnabled(it) },
                onAdjustOverheatTrigger = { viewModel.adjustOverheatTriggerTemp(it) },
                onAdjustOverheatRestore = { viewModel.adjustOverheatRestoreTemp(it) },
                onAdjustLowBattTrigger = { viewModel.adjustLowBatteryTriggerLevel(it) },
                onAdjustLowBattRestore = { viewModel.adjustLowBatteryRestoreLevel(it) },
                onAdjustCooldown = { viewModel.adjustCooldownMinutes(it) },
                onResetDefaults = { viewModel.resetAutoPowerThresholdsToDefaults() },
                onRestoreNow = { viewModel.restoreManagedPowerSaverNow() }
            )
        }

        item {
            MinimalChargeAlertCard(
                config = chargeAlertConfig,
                notificationGranted = permissionsState.notificationGranted,
                onToggleLimit = { viewModel.setChargeLimitEnabled(it) },
                onSelectLimitPercent = { viewModel.setChargeLimitPercent(it) },
                onToggleTempAlert = { viewModel.setChargeTempAlertEnabled(it) },
                onAdjustTempAlert = { viewModel.adjustChargeTempAlertC(it) }
            )
        }

        item {
            MinimalDeepDozeCard(
                config = autoPowerConfig,
                state = autoPowerState,
                shizukuStatus = shizukuStatus,
                feedback = deepDozeFeedback,
                onToggle = { viewModel.setAutoDeepDozeEnabled(it) },
                onSelectDelay = { viewModel.setDeepDozeDelayMinutes(it) },
                onUnforceNow = { viewModel.unforceDeepDozeNow() }
            )
        }

        item {
            MinimalStandbyBoosterCard(
                hasPermission = autoPowerState.hasPermission,
                status = autoPowerState.standbyBoosterStatus,
                feedback = standbyBoosterFeedback,
                onApply = { viewModel.applyStandbyBooster() },
                onRestoreDefaults = { viewModel.restoreStandbyBoosterDefaults() }
            )
        }
    }
}

@Composable
private fun QuickRefreshRateCard(
    state: AutoPowerSaverState,
    onSelectMode: (Int) -> Unit
) {
    val maxHz = state.maxSupportedRefreshRateHz.coerceAtLeast(90)
    val highHzLabel = "${maxHz}Hz"
    val autoLabel = stringResource(R.string.settings_autopower_refresh_mode_auto)

    val currentBadge = when (state.currentOplusRefreshMode) {
        SystemPowerController.OPLUS_REFRESH_MODE_HIGH -> highHzLabel
        SystemPowerController.OPLUS_REFRESH_MODE_60HZ -> "60Hz"
        else -> autoLabel
    }

    val refreshModes = listOf(
        SystemPowerController.OPLUS_REFRESH_MODE_AUTO to autoLabel,
        SystemPowerController.OPLUS_REFRESH_MODE_60HZ to "60Hz",
        SystemPowerController.OPLUS_REFRESH_MODE_HIGH to highHzLabel
    )

    TonalDarkCard(
        accentColor = ElectricCyan,
        secondaryAccent = ChargeGreen,
        highlighted = true
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.power_refresh_card_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.power_refresh_card_sub, maxHz),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            StatusPillBadge(text = currentBadge, color = ElectricCyan)
        }

        Spacer(modifier = Modifier.height(10.dp))

        SegmentedPillRow(
            options = refreshModes,
            selected = state.currentOplusRefreshMode,
            onSelect = onSelectMode,
            accentStart = ElectricCyan,
            accentEnd = ChargeGreen
        )
    }
}

@Composable
private fun MinimalAutoPowerSaverCard(
    config: AutoPowerSaverConfig,
    state: AutoPowerSaverState,
    shizukuStatus: ShizukuStatus,
    feedback: String?,
    onMasterToggle: (Boolean) -> Unit,
    onOverheatToggle: (Boolean) -> Unit,
    onLowBatteryToggle: (Boolean) -> Unit,
    onReduceAnimationsToggle: (Boolean) -> Unit,
    onReduceRefreshRateToggle: (Boolean) -> Unit,
    onAdjustOverheatTrigger: (Float) -> Unit,
    onAdjustOverheatRestore: (Float) -> Unit,
    onAdjustLowBattTrigger: (Int) -> Unit,
    onAdjustLowBattRestore: (Int) -> Unit,
    onAdjustCooldown: (Int) -> Unit,
    onResetDefaults: () -> Unit,
    onRestoreNow: () -> Unit
) {
    var showThresholds by remember { mutableStateOf(false) }

    val (badgeText, badgeColor) = when {
        !state.hasPermission -> stringResource(R.string.settings_autopower_badge_no_perm) to DischargeAmber
        !config.enabled -> stringResource(R.string.settings_autopower_badge_off) to TextSecondary
        state.managedByVoltPulse -> stringResource(R.string.settings_autopower_badge_active) to ChargeGreen
        else -> stringResource(R.string.settings_autopower_badge_standby) to ElectricCyan
    }

    val triggerTempText = String.format(Locale.US, "%.1f", config.overheatTriggerTempC)
    val restoreTempText = String.format(Locale.US, "%.1f", config.overheatRestoreTempC)

    TonalDarkCard(
        accentColor = if (state.managedByVoltPulse) ChargeGreen else ElectricCyan,
        secondaryAccent = ChargeGreen,
        highlighted = config.enabled && state.hasPermission
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.power_autosaver_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    StatusPillBadge(
                        text = badgeText,
                        color = badgeColor,
                        pulsing = state.managedByVoltPulse
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.power_autosaver_sub),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = config.enabled,
                onCheckedChange = onMasterToggle,
                enabled = state.hasPermission || config.enabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = AmoledBlack,
                    checkedTrackColor = ChargeGreen,
                    uncheckedThumbColor = TextSecondary,
                    uncheckedTrackColor = DarkOutline
                )
            )
        }

        AnimatedVisibility(
            visible = config.enabled && state.hasPermission,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = DarkOutline.copy(alpha = 0.7f))

                MinimalSwitchRow(
                    title = stringResource(R.string.settings_autopower_overheat_title),
                    subtitle = stringResource(
                        R.string.power_overheat_compact,
                        triggerTempText,
                        restoreTempText
                    ),
                    checked = config.overheatTriggerEnabled,
                    onCheckedChange = onOverheatToggle
                )

                HorizontalDivider(color = DarkOutline.copy(alpha = 0.45f))

                MinimalSwitchRow(
                    title = stringResource(R.string.settings_autopower_lowbatt_title),
                    subtitle = stringResource(
                        R.string.power_lowbatt_compact,
                        config.lowBatteryTriggerLevel,
                        config.lowBatteryRestoreLevel
                    ),
                    checked = config.lowBatteryTriggerEnabled,
                    onCheckedChange = onLowBatteryToggle
                )

                HorizontalDivider(color = DarkOutline.copy(alpha = 0.45f))

                MinimalSwitchRow(
                    title = stringResource(R.string.settings_autopower_anim_title),
                    subtitle = stringResource(R.string.power_anim_compact),
                    checked = config.reduceAnimationsEnabled,
                    onCheckedChange = onReduceAnimationsToggle
                )

                HorizontalDivider(color = DarkOutline.copy(alpha = 0.45f))

                val refreshSubtitle = when {
                    state.supportsOplusSecureRefreshRate -> stringResource(
                        R.string.power_refresh_compact_oplus,
                        state.maxSupportedRefreshRateHz.coerceAtLeast(90)
                    )
                    state.supportsHighRefreshRate -> stringResource(
                        R.string.power_refresh_compact_shizuku,
                        state.maxSupportedRefreshRateHz
                    )
                    else -> stringResource(
                        R.string.settings_autopower_refresh_desc_60hz_only,
                        state.maxSupportedRefreshRateHz
                    )
                }

                MinimalSwitchRow(
                    title = stringResource(R.string.settings_autopower_refresh_title),
                    subtitle = refreshSubtitle,
                    checked = config.reduceRefreshRateEnabled && state.supportsHighRefreshRate,
                    enabled = state.supportsHighRefreshRate,
                    onCheckedChange = onReduceRefreshRateToggle
                )

                if (state.supportsHighRefreshRate && !state.supportsOplusSecureRefreshRate && config.reduceRefreshRateEnabled && shizukuStatus != ShizukuStatus.READY) {
                    Text(
                        text = stringResource(R.string.settings_autopower_refresh_shizuku_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = DischargeAmber,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }

                HorizontalDivider(color = DarkOutline.copy(alpha = 0.6f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showThresholds = !showThresholds }
                        .padding(vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.power_thresholds_header, config.cooldownMinutes),
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan,
                        fontWeight = FontWeight.Medium
                    )
                    CollapsibleHeaderChevron(expanded = showThresholds, tint = ElectricCyan)
                }

                AnimatedVisibility(
                    visible = showThresholds,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Column(modifier = Modifier.padding(bottom = 6.dp)) {
                        CompactStepperRow(
                            label = stringResource(R.string.settings_autopower_threshold_overheat_trigger),
                            valueText = "${triggerTempText}°C",
                            onDecrement = { onAdjustOverheatTrigger(-0.5f) },
                            onIncrement = { onAdjustOverheatTrigger(0.5f) }
                        )
                        CompactStepperRow(
                            label = stringResource(R.string.settings_autopower_threshold_overheat_restore),
                            valueText = "${restoreTempText}°C",
                            onDecrement = { onAdjustOverheatRestore(-0.5f) },
                            onIncrement = { onAdjustOverheatRestore(0.5f) }
                        )
                        CompactStepperRow(
                            label = stringResource(R.string.settings_autopower_threshold_lowbatt_trigger),
                            valueText = "${config.lowBatteryTriggerLevel}%",
                            onDecrement = { onAdjustLowBattTrigger(-1) },
                            onIncrement = { onAdjustLowBattTrigger(1) }
                        )
                        CompactStepperRow(
                            label = stringResource(R.string.settings_autopower_threshold_lowbatt_restore),
                            valueText = "${config.lowBatteryRestoreLevel}%",
                            onDecrement = { onAdjustLowBattRestore(-1) },
                            onIncrement = { onAdjustLowBattRestore(1) }
                        )
                        CompactStepperRow(
                            label = stringResource(R.string.settings_autopower_threshold_cooldown),
                            valueText = stringResource(R.string.settings_autopower_threshold_minutes_fmt, config.cooldownMinutes),
                            onDecrement = { onAdjustCooldown(-1) },
                            onIncrement = { onAdjustCooldown(1) }
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedButton(
                            onClick = onResetDefaults,
                            border = BorderStroke(1.dp, DischargeAmber.copy(alpha = 0.7f)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_autopower_btn_reset_defaults),
                                style = MaterialTheme.typography.labelSmall,
                                color = DischargeAmber
                            )
                        }
                    }
                }
            }
        }

        if (state.managedByVoltPulse || state.animationsManaged || state.refreshRateManaged) {
            val reasonLabel = when (state.activeReason) {
                AutoPowerSaverReason.OVERHEAT -> stringResource(R.string.settings_autopower_reason_overheat)
                AutoPowerSaverReason.LOW_BATTERY -> stringResource(R.string.settings_autopower_reason_lowbatt)
                AutoPowerSaverReason.OVERHEAT_AND_LOW_BATTERY -> stringResource(R.string.settings_autopower_reason_both)
                AutoPowerSaverReason.NONE -> stringResource(R.string.settings_autopower_reason_active)
            }
            val activeLayers = buildList {
                if (state.managedByVoltPulse) add(stringResource(R.string.settings_autopower_layer_low_power))
                if (state.animationsManaged) add(stringResource(R.string.settings_autopower_layer_anim))
                if (state.refreshRateManaged) add(stringResource(R.string.settings_autopower_layer_refresh))
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.settings_autopower_active_reason_fmt, reasonLabel),
                style = MaterialTheme.typography.labelSmall,
                color = ChargeGreen,
                fontWeight = FontWeight.SemiBold
            )
            if (activeLayers.isNotEmpty()) {
                Text(
                    text = activeLayers.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onRestoreNow,
                border = BorderStroke(1.dp, ElectricCyan)
            ) {
                Text(
                    text = stringResource(R.string.settings_autopower_btn_restore),
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
            }
        } else if (state.systemLowPowerActive) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.settings_autopower_manual_detected),
                style = MaterialTheme.typography.labelSmall,
                color = ElectricCyan
            )
        }

        feedback?.let { msg ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = msg,
                style = MaterialTheme.typography.labelSmall,
                color = ChargeGreen
            )
        }
    }
}

@Composable
private fun MinimalChargeAlertCard(
    config: ChargeAlertConfig,
    notificationGranted: Boolean,
    onToggleLimit: (Boolean) -> Unit,
    onSelectLimitPercent: (Int) -> Unit,
    onToggleTempAlert: (Boolean) -> Unit,
    onAdjustTempAlert: (Float) -> Unit
) {
    val isAnyEnabled = config.chargeLimitEnabled || config.chargeTempAlertEnabled
    val (badgeText, badgeColor) = when {
        !notificationGranted -> stringResource(R.string.settings_charge_alert_badge_no_notif) to DischargeAmber
        config.chargeLimitEnabled -> stringResource(R.string.settings_charge_alert_badge_active, config.chargeLimitPercent) to ChargeGreen
        config.chargeTempAlertEnabled -> stringResource(R.string.settings_charge_alert_badge_temp_only) to ElectricCyan
        else -> stringResource(R.string.settings_charge_alert_badge_off) to TextSecondary
    }

    val tempText = String.format(Locale.US, "%.1f", config.chargeTempAlertC)

    TonalDarkCard(
        accentColor = ChargeGreen,
        secondaryAccent = ElectricCyan,
        highlighted = isAnyEnabled && notificationGranted
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.power_charge_alert_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.power_charge_alert_sub),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            StatusPillBadge(text = badgeText, color = badgeColor)
        }

        if (!notificationGranted) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.settings_charge_alert_notif_hint),
                style = MaterialTheme.typography.labelSmall,
                color = DischargeAmber
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = DarkOutline.copy(alpha = 0.7f))

        MinimalSwitchRow(
            title = stringResource(R.string.power_charge_limit_row_title),
            subtitle = if (config.chargeLimitEnabled) {
                stringResource(R.string.power_charge_limit_row_sub, config.chargeLimitPercent)
            } else {
                null
            },
            checked = config.chargeLimitEnabled,
            onCheckedChange = onToggleLimit
        )

        AnimatedVisibility(
            visible = config.chargeLimitEnabled,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)) {
                val limitOptions = listOf(80, 85, 90, 95).map { it to "$it%" }
                SegmentedPillRow(
                    options = limitOptions,
                    selected = config.chargeLimitPercent,
                    onSelect = onSelectLimitPercent,
                    accentStart = ChargeGreen,
                    accentEnd = ElectricCyan
                )
            }
        }

        HorizontalDivider(color = DarkOutline.copy(alpha = 0.45f))

        MinimalSwitchRow(
            title = stringResource(R.string.settings_charge_temp_enable_title),
            subtitle = if (config.chargeTempAlertEnabled) {
                stringResource(R.string.power_charge_temp_row_sub, tempText)
            } else {
                null
            },
            checked = config.chargeTempAlertEnabled,
            onCheckedChange = onToggleTempAlert
        )

        AnimatedVisibility(
            visible = config.chargeTempAlertEnabled,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            CompactStepperRow(
                label = stringResource(R.string.power_charge_temp_threshold_short),
                valueText = "${tempText}°C",
                onDecrement = { onAdjustTempAlert(-0.5f) },
                onIncrement = { onAdjustTempAlert(0.5f) },
                accentColor = ChargeGreen
            )
        }
    }
}

@Composable
private fun MinimalDeepDozeCard(
    config: AutoPowerSaverConfig,
    state: AutoPowerSaverState,
    shizukuStatus: ShizukuStatus,
    feedback: String?,
    onToggle: (Boolean) -> Unit,
    onSelectDelay: (Int) -> Unit,
    onUnforceNow: () -> Unit
) {
    val shizukuReady = shizukuStatus == ShizukuStatus.READY
    val (badgeText, badgeColor) = when {
        !shizukuReady -> stringResource(R.string.settings_deepdoze_badge_no_shizuku) to DischargeAmber
        state.deepDozeForcedByVoltPulse -> stringResource(R.string.settings_deepdoze_badge_forced) to ChargeGreen
        !config.autoDeepDozeEnabled -> stringResource(R.string.settings_deepdoze_badge_off) to TextSecondary
        else -> stringResource(R.string.settings_deepdoze_badge_standby) to ElectricCyan
    }

    TonalDarkCard(
        accentColor = ElectricCyan,
        secondaryAccent = ChargeGreen,
        highlighted = config.autoDeepDozeEnabled && shizukuReady
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.power_deepdoze_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    InfoHelpIconButton(
                        title = stringResource(R.string.info_deepdoze_title),
                        description = stringResource(R.string.info_deepdoze_desc)
                    )
                    StatusPillBadge(
                        text = badgeText,
                        color = badgeColor,
                        pulsing = state.deepDozeForcedByVoltPulse
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (shizukuReady) {
                        stringResource(R.string.power_deepdoze_sub, config.deepDozeDelayMinutes)
                    } else {
                        stringResource(R.string.power_deepdoze_need_shizuku)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (shizukuReady) TextSecondary else DischargeAmber
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = config.autoDeepDozeEnabled,
                onCheckedChange = onToggle,
                enabled = shizukuReady || config.autoDeepDozeEnabled,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = AmoledBlack,
                    checkedTrackColor = ChargeGreen,
                    uncheckedThumbColor = TextSecondary,
                    uncheckedTrackColor = DarkOutline
                )
            )
        }

        AnimatedVisibility(
            visible = config.autoDeepDozeEnabled && shizukuReady,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                val delayOptions = listOf(3, 5, 10, 15).map {
                    it to stringResource(R.string.settings_autopower_threshold_minutes_fmt, it)
                }
                SegmentedPillRow(
                    options = delayOptions,
                    selected = config.deepDozeDelayMinutes,
                    onSelect = onSelectDelay,
                    accentStart = ElectricCyan,
                    accentEnd = ChargeGreen
                )
            }
        }

        if (state.deepDozeForcedByVoltPulse) {
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onUnforceNow,
                border = BorderStroke(1.dp, ElectricCyan)
            ) {
                Text(
                    text = stringResource(R.string.settings_deepdoze_btn_unforce),
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricCyan
                )
            }
        }

        feedback?.let { msg ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = msg,
                style = MaterialTheme.typography.labelSmall,
                color = ChargeGreen
            )
        }
    }
}

@Composable
private fun MinimalStandbyBoosterCard(
    hasPermission: Boolean,
    status: StandbyBoosterStatus,
    feedback: String?,
    onApply: () -> Unit,
    onRestoreDefaults: () -> Unit
) {
    var expanded by remember(status.isFullyOptimized, hasPermission) {
        mutableStateOf(!status.isFullyOptimized && hasPermission)
    }

    val (badgeText, badgeColor) = when {
        !hasPermission -> stringResource(R.string.settings_standby_badge_no_perm) to DischargeAmber
        status.isFullyOptimized -> stringResource(
            R.string.settings_standby_badge_optimal,
            status.activeOptimizationsCount,
            status.totalOptimizationsCount
        ) to ChargeGreen
        else -> stringResource(
            R.string.settings_standby_badge_partial,
            status.activeOptimizationsCount,
            status.totalOptimizationsCount
        ) to ElectricCyan
    }

    TonalDarkCard(
        accentColor = ChargeGreen,
        secondaryAccent = ElectricCyan,
        highlighted = hasPermission && status.isFullyOptimized
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.power_standby_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    StatusPillBadge(text = badgeText, color = badgeColor)
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.power_standby_sub),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            CollapsibleHeaderChevron(expanded = expanded)
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(modifier = Modifier.padding(top = 10.dp)) {
                HorizontalDivider(color = DarkOutline.copy(alpha = 0.7f))
                Spacer(modifier = Modifier.height(4.dp))
                StandbyCompactItem(
                    label = stringResource(R.string.settings_standby_item_wifi_scan),
                    isOptimal = status.wifiScanDisabled
                )
                StandbyCompactItem(
                    label = stringResource(R.string.settings_standby_item_ble_scan),
                    isOptimal = status.bleScanDisabled
                )
                StandbyCompactItem(
                    label = stringResource(R.string.settings_standby_item_adaptive),
                    isOptimal = status.adaptiveBatteryEnabled
                )
                StandbyCompactItem(
                    label = stringResource(R.string.settings_standby_item_app_standby),
                    isOptimal = status.appStandbyEnabled
                )
                StandbyCompactItem(
                    label = stringResource(R.string.settings_standby_item_freezer),
                    isOptimal = status.cachedAppsFreezerEnabled
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GradientActionButton(
                text = stringResource(R.string.power_standby_btn_optimize_short),
                onClick = onApply,
                enabled = hasPermission,
                modifier = Modifier.weight(1f),
                accentStart = ChargeGreen,
                accentEnd = ElectricCyan
            )
            if (status.hasBackupToRestore) {
                OutlinedButton(
                    onClick = onRestoreDefaults,
                    enabled = hasPermission,
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.75f)),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.power_standby_btn_restore_short),
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        feedback?.let { msg ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = msg,
                style = MaterialTheme.typography.labelSmall,
                color = ChargeGreen
            )
        }
    }
}

@Composable
private fun StandbyCompactItem(
    label: String,
    isOptimal: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (isOptimal) {
                stringResource(R.string.settings_standby_status_on)
            } else {
                stringResource(R.string.settings_standby_status_off)
            },
            style = MaterialTheme.typography.labelSmall,
            color = if (isOptimal) ChargeGreen else TextSecondary,
            fontWeight = FontWeight.Bold
        )
    }
}
