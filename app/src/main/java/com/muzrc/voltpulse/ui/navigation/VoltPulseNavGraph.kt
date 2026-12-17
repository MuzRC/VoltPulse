package com.muzrc.voltpulse.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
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
import com.muzrc.voltpulse.R
import com.muzrc.voltpulse.ui.screens.apps.AppUsageScreen
import com.muzrc.voltpulse.ui.screens.dashboard.DashboardScreen
import com.muzrc.voltpulse.ui.screens.history.HistoryScreen
import com.muzrc.voltpulse.ui.screens.settings.SettingsScreen
import com.muzrc.voltpulse.ui.theme.AmoledBlack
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

    val tabs = listOf(
        NavTab(R.string.nav_dashboard, Icons.Outlined.BatteryChargingFull),
        NavTab(R.string.nav_history, Icons.Outlined.History),
        NavTab(R.string.nav_apps, Icons.Outlined.Apps),
        NavTab(R.string.nav_settings, Icons.Outlined.Settings)
    )

    Scaffold(
        containerColor = AmoledBlack,
        bottomBar = {
            NavigationBar(containerColor = DarkSurface) {
                tabs.forEachIndexed { index, tab ->
                    val label = stringResource(tab.titleRes)
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(imageVector = tab.icon, contentDescription = label) },
                        label = { Text(label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = ElectricCyan,
                            selectedTextColor = ElectricCyan,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary,
                            indicatorColor = ElectricCyan.copy(alpha = 0.15f)
                        )
                    )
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
                3 -> SettingsScreen()
            }
        }
    }
}
