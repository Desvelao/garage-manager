package app.garage_manager

import javax.inject.Inject
import app.garage_manager.share.IncomingShareParser
import app.garage_manager.share.IncomingShareHolder
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.content.Intent
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.garage_manager.notify.Notifications
import app.garage_manager.ui.format.LocalUnitSystem
import app.garage_manager.ui.navigation.GarageApp
import app.garage_manager.ui.theme.AppTheme
import app.garage_manager.ui.theme.isDarkNow
import dagger.hilt.android.AndroidEntryPoint

// AppCompatActivity (not ComponentActivity) so the per-app language also applies on Android 12 and older.
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    private val viewModel: MainViewModel by viewModels()

    @Inject lateinit var incomingShares: IncomingShareHolder

    /** Set when the activity was opened from a due-date notification; cleared once the Service tab is shown. */
    private var openService by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            openService = intent.getBooleanExtra(Notifications.EXTRA_OPEN_SERVICE, false)
            receiveShare(intent)
        }
        // A recreation (a language change) keeps the view model: paint the window in the app's own theme while Compose
        // starts, not the system's, which can be the other one.
        viewModel.themeMode.value?.let { mode ->
            val systemDark = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            window.setBackgroundDrawable(
                ColorDrawable(getColor(if (mode.isDark(systemDark)) R.color.window_background_dark else R.color.window_background_light)),
            )
        }
        enableEdgeToEdge()
        setContent {
            // Until the stored mode is read, draw nothing: the window background (values/ and values-night/) shows.
            val mode = viewModel.themeMode.collectAsStateWithLifecycle().value ?: return@setContent
            val units = viewModel.unitSystem.collectAsStateWithLifecycle().value ?: return@setContent
            val dark = mode.isDarkNow()
            // System bar icons follow the app's theme, not only the system's.
            DisposableEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }
            AppTheme(mode) {
                // The surface fills the whole window (including behind the system bars); the Scaffold insets content.
                Surface(Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalUnitSystem provides units) {
                        GarageApp(openServiceRequest = openService, onServiceOpened = { openService = false })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(Notifications.EXTRA_OPEN_SERVICE, false)) openService = true
        receiveShare(intent)
    }

    /** Content shared into the app (or a backup opened with it) waits in the holder for the user to choose what to do. */
    private fun receiveShare(intent: Intent) {
        // Reopened from the recents list: the one-time read permission of the shared content is gone.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        IncomingShareParser.parse(intent)?.let { incomingShares.offer(it) }
    }
}
