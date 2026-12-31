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
import androidx.compose.material3.HorizontalDivider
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
import com.muzrc.voltpulse.core.sensor.BatteryTelemetrySnapshot
import com.muzrc.voltpulse.ui.theme.ChargeGreen
import com.muzrc.voltpulse.ui.theme.DarkOutline
import com.muzrc.voltpulse.ui.theme.DischargeAmber
import com.muzrc.voltpulse.ui.theme.ElectricCyan
import com.muzrc.voltpulse.ui.theme.OverheatRed
import com.muzrc.voltpulse.ui.theme.TextPrimary
import com.muzrc.voltpulse.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun RealtimePowerCard(
    snapshot: BatteryTelemetrySnapshot,
    modifier: Modifier = Modifier
) {
    val isHot = snapshot.temperatureC >= 42f
    val accentColor = when {
        isHot -> OverheatRed
        snapshot.isCharging -> ChargeGreen
        else -> DischargeAmber
    }
    val secondaryAccent = when {
        isHot -> DischargeAmber
        snapshot.isCharging -> ElectricCyan
        else -> ElectricCyan
    }

    val currentSign = if (snapshot.currentNowMa > 0f) "+" else ""
    val avgSign = if (snapshot.currentAverageMa > 0f) "+" else ""

    TonalDarkCard(
        modifier = modifier,
        accentColor = accentColor,
        secondaryAccent = secondaryAccent,
        highlighted = true,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = stringResource(R.string.power_card_title),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${snapshot.level}%",
                    style = MaterialTheme.typography.displayMedium,
                    color = accentColor,
                    fontWeight = FontWeight.Bold
                )
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = accentColor.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    StatusPillBadge(
                        text = if (snapshot.isCharging) {
                            stringResource(R.string.power_card_charging, snapshot.chargeSource)
                        } else {
                            stringResource(R.string.power_card_discharging)
                        },
                        color = accentColor,
                        pulsing = snapshot.isCharging || isHot
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = String.format(Locale.US, "%s%.0f mA", currentSign, snapshot.currentNowMa),
                        style = MaterialTheme.typography.headlineSmall,
                        color = accentColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = DarkOutline.copy(alpha = 0.65f))
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TelemetrySubItem(
                label = stringResource(R.string.power_card_power),
                value = String.format(Locale.US, "%.2f W", snapshot.powerWatts),
                valueColor = ElectricCyan
            )
            TelemetrySubItem(
                label = stringResource(R.string.power_card_voltage),
                value = "${snapshot.voltageMv} mV",
                valueColor = TextPrimary
            )
            TelemetrySubItem(
                label = stringResource(R.string.power_card_temp),
                value = String.format(Locale.US, "%.1f °C", snapshot.temperatureC),
                valueColor = if (snapshot.temperatureC >= 40f) OverheatRed else ChargeGreen
            )
            TelemetrySubItem(
                label = stringResource(R.string.power_card_avg_ma),
                value = String.format(Locale.US, "%s%.0f mA", avgSign, snapshot.currentAverageMa),
                valueColor = if (snapshot.currentAverageMa > 0f) ChargeGreen else TextSecondary
            )
        }
    }
}

@Composable
private fun TelemetrySubItem(
    label: String,
    value: String,
    valueColor: Color
) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = valueColor,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}
