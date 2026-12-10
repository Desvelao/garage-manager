package app.garage_manager.ui.navigation

import androidx.lifecycle.Lifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder

/**
 * Navigates only from the screen that is on top and active. A second tap that lands while the first navigation is
 * still animating comes from a screen that is no longer resumed and is ignored, so it cannot open a second copy.
 */
fun NavHostController.navigateOnce(route: String, builder: NavOptionsBuilder.() -> Unit = {}) {
    if (currentBackStackEntry?.lifecycle?.currentState != Lifecycle.State.RESUMED) return
    navigate(route, builder)
}
