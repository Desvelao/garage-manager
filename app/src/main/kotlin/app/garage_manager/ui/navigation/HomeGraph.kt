package app.garage_manager.ui.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import app.garage_manager.ui.home.HomeScreen

/** The Home tab: the dashboard, and the entry screens it opens (add fuel, deal with a deadline, open an event). */
fun NavGraphBuilder.homeGraph(navController: NavHostController, onOpenGarage: () -> Unit) {
    val entries = EntryRoutes("home")
    navigation(startDestination = "home/overview", route = TopLevelDestination.HOME.route) {
        composable("home/overview") {
            HomeScreen(
                onOpenGarage = onOpenGarage,
                onAddFuel = { vehicleId -> navController.navigateOnce(entries.fuelNew(vehicleId)) },
                onOpenDeadline = { deadline -> navController.navigateOnce(entries.openDeadline(deadline)) },
                // Events with no record to open (a purchase, a mileage reading) are shown but not tappable.
                onOpenEvent = { event -> entries.openEvent(event)?.let { route -> { navController.navigateOnce(route) } } },
            )
        }
        entryDestinations(entries, navController)
    }
}
