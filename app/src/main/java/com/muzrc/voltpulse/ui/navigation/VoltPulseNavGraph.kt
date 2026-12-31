package com.muzrc.voltpulse.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.muzrc.voltpulse.R
import com.muzrc.voltpulse.ui.screens.apps.AppUsageScreen
import com.muzrc.voltpulse.ui.screens.dashboard.DashboardScreen
import com.muzrc.voltpulse.ui.screens.history.HistoryScreen
import com.muzrc.voltpulse.ui.screens.power.PowerScreen
import com.muzrc.voltpulse.ui.screens.settings.SettingsScreen
import com.muzrc.voltpulse.ui.screens.settings.SettingsViewModel
import com.muzrc.voltpulse.ui.theme.AmoledBlack
import com.muzrc.voltpulse.ui.theme.DarkOutline
import com.muzrc.voltpulse.ui.theme.DarkSurface
import com.muzrc.voltpulse.ui.theme.ElectricCyan
import com.muzrc.voltpulse.ui.theme.TextSecondary

private data class NavTab(
    @StringRes val titleRes: Int,
    val icon: ImageVector
)

@Composable
fun VoltPulseMainScaffold() {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val sharedSettingsViewModel: SettingsViewModel = viewModel()

    val tabs = listOf(
        NavTab(R.string.nav_dashboard, Icons.Outlined.BatteryChargingFull),
        NavTab(R.string.nav_history, Icons.Outlined.History),
        NavTab(R.string.nav_apps, Icons.Outlined.Apps),
        NavTab(R.string.nav_power, Icons.Outlined.Bolt),
        NavTab(R.string.nav_settings, Icons.Outlined.Settings)
    )

    Scaffold(
        containerColor = AmoledBlack,
        bottomBar = {
            Column {
                HorizontalDivider(thickness = 0.5.dp, color = DarkOutline.copy(alpha = 0.7f))
                NavigationBar(
                    containerColor = DarkSurface,
                    tonalElevation = 0.dp
                ) {
                    tabs.forEachIndexed { index, tab ->
                        val label = stringResource(tab.titleRes)
                        NavigationBarItem(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            icon = { Icon(imageVector = tab.icon, contentDescription = label) },
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = ElectricCyan,
                                selectedTextColor = ElectricCyan,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary,
                                indicatorColor = ElectricCyan.copy(alpha = 0.14f)
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> DashboardScreen()
                1 -> HistoryScreen()
                2 -> AppUsageScreen()
                3 -> PowerScreen(
                    viewModel = sharedSettingsViewModel,
                    onOpenSettings = { selectedTab = 4 }
                )
                4 -> SettingsScreen(viewModel = sharedSettingsViewModel)
            }
        }
    }
}
