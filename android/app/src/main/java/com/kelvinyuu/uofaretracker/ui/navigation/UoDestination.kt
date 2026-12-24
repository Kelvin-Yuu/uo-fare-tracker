package com.kelvinyuu.uofaretracker.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.QueryStats
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector
import com.kelvinyuu.uofaretracker.core.notification.UoNotificationDispatcher

/**
 * Top-level bottom navigation destinations for UO Fare Tracker.
 * Routes align with [UoNotificationDispatcher] deep-link route constants.
 */
enum class UoDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    Deals(
        route = UoNotificationDispatcher.ROUTE_DEALS,
        label = "优惠雷达",
        selectedIcon = Icons.Filled.LocalOffer,
        unselectedIcon = Icons.Outlined.LocalOffer,
    ),
    Tracker(
        route = UoNotificationDispatcher.ROUTE_TRACKER,
        label = "航线追踪",
        selectedIcon = Icons.Filled.QueryStats,
        unselectedIcon = Icons.Outlined.QueryStats,
    ),
    Trips(
        route = UoNotificationDispatcher.ROUTE_TRIPS,
        label = "我的行程",
        selectedIcon = Icons.Filled.ConfirmationNumber,
        unselectedIcon = Icons.Outlined.ConfirmationNumber,
    ),
    Settings(
        route = "settings",
        label = "采集与设置",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
    );

    companion object {
        fun fromRoute(route: String?): UoDestination? {
            if (route.isNullOrBlank()) return null
            return entries.firstOrNull { it.route.equals(route.trim(), ignoreCase = true) }
        }
    }
}
