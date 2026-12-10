package app.garage_manager.ui.share

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.garage_manager.core.model.DocumentCategory
import app.garage_manager.core.model.VehicleSummary
import app.garage_manager.core.repository.VehicleRepository
import app.garage_manager.core.share.IncomingShareRules
import app.garage_manager.share.IncomingShareHolder
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class ShareTargetViewModel @Inject constructor(
    repository: VehicleRepository,
    private val holder: IncomingShareHolder,
) : ViewModel() {
    val incoming = holder.incoming

    /** Null until the garage is read; then every vehicle (active, sold or archived). */
    val vehicles: StateFlow<List<VehicleSummary>?> = repository.observeVehicles()
        .map<List<VehicleSummary>, List<VehicleSummary>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun dismiss() = holder.dismiss()
    fun claimFiles(uris: List<Uri>, category: DocumentCategory?) = holder.claimFiles(uris, category)
    fun claimText(parts: IncomingShareRules.TextParts) = holder.claimText(parts)
    fun claimBackup(uri: Uri) = holder.claimBackup(uri)
}
