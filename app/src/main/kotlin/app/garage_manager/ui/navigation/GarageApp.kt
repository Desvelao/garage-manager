package app.garage_manager.ui.navigation

import app.garage_manager.ui.share.ShareTargets
import app.garage_manager.ui.share.ShareTargetDialog
import app.garage_manager.core.model.DocumentCategory
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.garage_manager.ui.statistics.StatisticsScreen
import androidx.compose.runtime.LaunchedEffect
import app.garage_manager.ui.settings.SettingsScreen

/** The app shell: bottom navigation and the screen of the selected tab. */
@Composable
fun GarageApp(
    openServiceRequest: Boolean = false,
    onServiceOpened: () -> Unit = {},
    navController: NavHostController = rememberNavController(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    // A notification was tapped: show what is due.
    LaunchedEffect(openServiceRequest) {
        if (openServiceRequest) {
            navController.navigateToTab(TopLevelDestination.SERVICE)
            onServiceOpened()
        }
    }
    // Content shared into the app from another app: pick the vehicle and the editor, which then opens prefilled.
    val garage = remember { EntryRoutes("garage") }
    ShareTargetDialog(
        ShareTargets(
            onDocument = { id -> navController.openEntry(garage.documentNew(id)) },
            onPhoto = { id -> navController.openEntry(garage.documentNew(id, DocumentCategory.PHOTO)) },
            onExpense = { id -> navController.openEntry(garage.expenseNew(id)) },
            onReminder = { id -> navController.openEntry(garage.reminderNew(id)) },
            onBackup = { navController.navigateToTab(TopLevelDestination.SETTINGS) },
            onGoToGarage = { navController.navigateToTab(TopLevelDestination.GARAGE) },
        ),
    )
    Scaffold(
        bottomBar = {
            BottomBar(
                current = backStackEntry?.destination,
                onSelect = { destination -> navController.navigateToTab(destination) },
            )
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = TopLevelDestination.HOME.route,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
        ) {
            homeGraph(navController, onOpenGarage = { navController.navigateToTab(TopLevelDestination.GARAGE) })
            garageGraph(navController)
            serviceGraph(navController)
            composable(TopLevelDestination.STATISTICS.route) { StatisticsScreen() }
            composable(TopLevelDestination.SETTINGS.route) { SettingsScreen() }
        }
    }
}

/** Opens an entry screen of the Garage tab, with Back returning to the Garage tab. */
private fun NavHostController.openEntry(route: String) {
    navigateToTab(TopLevelDestination.GARAGE)
    navigate(route) { launchSingleTop = true }
}

/** One copy of each tab: going back from any tab returns to Home, and tabs keep their state. */
private fun NavHostController.navigateToTab(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun BottomBar(current: NavDestination?, onSelect: (TopLevelDestination) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column {
        HorizontalDivider(color = colors.outlineVariant)
        NavigationBar(containerColor = colors.surface) {
            TopLevelDestination.entries.forEach { destination ->
                val selected = current?.hierarchy?.any { it.route == destination.route } == true
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(destination) },
                    // The label names the tab, so the icon is decorative. The indicator pill marks the selected tab
                    // besides its colour.
                    icon = { Icon(painterResource(destination.icon), contentDescription = null) },
                    label = {
                        Text(
                            stringResource(destination.label),
                            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.primary,
                        selectedTextColor = colors.primary,
                        indicatorColor = colors.secondaryContainer,
                        unselectedIconColor = colors.onSurfaceVariant,
                        unselectedTextColor = colors.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}
