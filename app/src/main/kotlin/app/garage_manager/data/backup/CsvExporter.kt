package app.garage_manager.data.backup

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import app.garage_manager.core.csv.CsvExport
import app.garage_manager.data.repository.GarageDataSource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.OutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** The CSV exports, written in UTF-8 with a byte-order mark so spreadsheet apps detect the encoding. */
@Singleton
class CsvExporter @Inject constructor(
    private val data: GarageDataSource,
    @ApplicationContext private val context: Context,
) {

    private companion object {
        /** U+FEFF at the start tells spreadsheet apps the file is UTF-8. */
        const val BYTE_ORDER_MARK = 0xFEFF
        const val SHARE_DIR = "share"
    }

    enum class Kind(val fileName: String) { COSTS("costs.csv"), FUEL("fuel.csv"), SERVICES("services.csv") }

    /**
     * Writes one export into the cache's share folder (emptied first, so only the latest stays) and returns a URI
     * another app can read once the read permission is granted on the intent.
     */
    suspend fun writeForSharing(kind: Kind, stamp: String, vehicleId: String? = null): Uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, SHARE_DIR).apply { deleteRecursively(); mkdirs() }
        val file = File(dir, "${kind.fileName.substringBefore('.')}-$stamp.csv")
        file.outputStream().use { write(kind, it, vehicleId) }
        FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    /** Writes one export for [vehicleId], or for every vehicle when it is null. */
    suspend fun write(kind: Kind, out: OutputStream, vehicleId: String? = null) = withContext(Dispatchers.IO) {
        val all = data.observe().first()
        val garage = vehicleId?.let { all.forVehicle(it) } ?: all
        val names = garage.vehicles.associate { it.vehicle.id to it.vehicle.nickname }
        val writer = out.bufferedWriter(Charsets.UTF_8)
        writer.write(BYTE_ORDER_MARK)
        when (kind) {
            Kind.COSTS -> CsvExport.costs(writer, garage.costs(), names)
            Kind.FUEL -> CsvExport.fuel(writer, garage.fuel, names)
            Kind.SERVICES -> CsvExport.services(writer, garage.maintenance, names)
        }
        writer.flush()
    }
}
