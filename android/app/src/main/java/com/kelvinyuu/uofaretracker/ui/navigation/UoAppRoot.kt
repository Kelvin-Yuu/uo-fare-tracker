package com.kelvinyuu.uofaretracker.ui.navigation

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.kelvinyuu.uofaretracker.ui.deals.DealsRoute
import com.kelvinyuu.uofaretracker.ui.settings.SettingsRoute
import com.kelvinyuu.uofaretracker.ui.tracker.TrackerRoute
import com.kelvinyuu.uofaretracker.ui.trips.TripsRoute

@Composable
fun UoAppRoot(
    onOpenUrl: (String) -> Unit,
    sharedIncomingText: String? = null,
    onConsumeSharedText: () -> Unit = {},
    sharedIncomingImageUri: Uri? = null,
    onConsumeSharedImageUri: () -> Unit = {},
    pendingNavRoute: String? = null,
    onConsumeNavRoute: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    var fullScreenOverlay by remember { mutableStateOf<(@Composable () -> Unit)?>(null) }

    // Switch to Deals tab automatically whenever text or image is shared from XHS / WeChat / browser.
    LaunchedEffect(sharedIncomingText, sharedIncomingImageUri) {
        if (!sharedIncomingText.isNullOrBlank() || sharedIncomingImageUri != null) {
            navController.navigateToTab(UoDestination.Deals.route)
        }
    }

    // Handle notification tap routing into the appropriate top-level tab.
    LaunchedEffect(pendingNavRoute) {
        val destination = UoDestination.fromRoute(pendingNavRoute)
        if (destination != null) {
            navController.navigateToTab(destination.route)
            onConsumeNavRoute()
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ) {
                UoDestination.entries.forEach { destination ->
                    val selected = currentDestination?.hierarchy?.any {
                        it.route == destination.route
                    } == true
                    val labelText = stringResource(destination.labelRes)

                    NavigationBarItem(
                        selected = selected,
                        onClick = { navController.navigateToTab(destination.route) },
                        icon = {
                            Icon(
                                imageVector = if (selected) {
                                    destination.selectedIcon
                                } else {
                                    destination.unselectedIcon
                                },
                                contentDescription = labelText,
                            )
                        },
                        label = {
                            Text(
                                text = labelText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = UoDestination.Deals.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            composable(route = UoDestination.Deals.route) {
                DealsRoute(
                    onOpenUrl = onOpenUrl,
                    sharedIncomingText = sharedIncomingText,
                    onConsumeSharedText = onConsumeSharedText,
                    sharedIncomingImageUri = sharedIncomingImageUri,
                    onConsumeSharedImageUri = onConsumeSharedImageUri,
                )
            }
            composable(route = UoDestination.Tracker.route) {
                TrackerRoute(
                    onOpenUrl = onOpenUrl,
                )
            }
            composable(route = UoDestination.Trips.route) {
                TripsRoute(
                    onOpenUrl = onOpenUrl,
                    onSetFullScreenOverlay = { fullScreenOverlay = it },
                )
            }
            composable(route = UoDestination.Settings.route) {
                SettingsRoute()
            }
        }
    }

        fullScreenOverlay?.invoke()
    }
}

private fun NavHostController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}
