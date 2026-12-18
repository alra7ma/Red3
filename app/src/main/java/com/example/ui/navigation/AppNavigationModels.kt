package com.example.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R
import com.example.model.MonitorPreset
import com.example.ui.icons.AppIcons

enum class AppTab(
    val titleRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    DASHBOARD(
        titleRes = R.string.nav_dashboard,
        selectedIcon = AppIcons.Filled.Radar,
        unselectedIcon = AppIcons.Outlined.Radar,
        testTag = "nav_tab_dashboard",
    ),
    LIVE_PAGE(
        titleRes = R.string.nav_live_page,
        selectedIcon = AppIcons.Filled.Public,
        unselectedIcon = AppIcons.Outlined.Public,
        testTag = "nav_tab_live_page",
    ),
    VIP(
        titleRes = R.string.nav_vip,
        selectedIcon = AppIcons.Filled.AutoAwesome,
        unselectedIcon = AppIcons.Outlined.AutoAwesome,
        testTag = "nav_tab_vip",
    ),
    HISTORY(
        titleRes = R.string.nav_history,
        selectedIcon = AppIcons.Filled.History,
        unselectedIcon = AppIcons.Outlined.History,
        testTag = "nav_tab_history",
    ),
    SETTINGS(
        titleRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_tab_settings",
    ),
}

data class VipNumbersLaunch(
    val url: String,
    val title: String,
    val preset: MonitorPreset = MonitorPreset.VODAFONE_RED,
    val targetCount: Long? = null,
    val autoStartOnOpen: Boolean = true,
    val launchNonce: Long = System.currentTimeMillis(),
)
