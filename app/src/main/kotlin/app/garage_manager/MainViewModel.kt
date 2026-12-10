package app.garage_manager

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.garage_manager.core.settings.ThemeMode
import app.garage_manager.core.settings.UnitSystem
import app.garage_manager.data.files.DocumentStore
import app.garage_manager.data.local.DocumentDao
import kotlinx.coroutines.Dispatchers
import app.garage_manager.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class MainViewModel @Inject constructor(
    private val settings: SettingsRepository,
    store: DocumentStore,
    documents: DocumentDao,
) : ViewModel() {

    init {
        // Files left by an editor closed before saving, or by an interrupted restore.
        viewModelScope.launch(Dispatchers.IO) { store.deleteOrphans(documents.liveFileNames().toSet()) }
    }

    /** Null until the stored preference has been read, so the first frame never shows the wrong theme. */
    val themeMode: StateFlow<ThemeMode?> = settings.themeMode.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Null until read, like [themeMode]. */
    val unitSystem: StateFlow<UnitSystem?> = settings.unitSystem.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settings.setThemeMode(mode) }
    }
}
