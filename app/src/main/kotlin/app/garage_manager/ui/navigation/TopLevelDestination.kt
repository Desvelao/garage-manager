package app.garage_manager.ui.navigation

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import app.garage_manager.R

/** The bottom navigation tabs, in display order. The first one is the start destination. */
enum class TopLevelDestination(val route: String, @StringRes val label: Int, @DrawableRes val icon: Int) {
    HOME("home", R.string.nav_home, R.drawable.ic_nav_home),
    GARAGE("garage", R.string.nav_garage, R.drawable.ic_nav_garage),
    SERVICE("service", R.string.nav_service, R.drawable.ic_nav_service),
    STATISTICS("statistics", R.string.nav_statistics, R.drawable.ic_nav_statistics),
    SETTINGS("settings", R.string.nav_settings, R.drawable.ic_nav_settings),
}
