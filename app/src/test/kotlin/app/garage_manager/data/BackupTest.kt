package app.garage_manager.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.garage_manager.core.model.Document
import app.garage_manager.core.model.DocumentFile
import app.garage_manager.core.model.DocumentCategory
import app.garage_manager.core.model.Expense
import app.garage_manager.core.model.ExpenseCategory
import app.garage_manager.core.model.MaintenanceCategory
import app.garage_manager.core.model.Money
import app.garage_manager.core.model.OdometerReading
import app.garage_manager.core.model.OdometerSource
import app.garage_manager.core.model.Vehicle
import app.garage_manager.core.model.VehicleType
import app.garage_manager.data.backup.BackupException
import app.garage_manager.data.backup.BackupFile
import app.garage_manager.data.backup.BackupRepository
import app.garage_manager.data.backup.BPolicy
import app.garage_manager.data.backup.BRule
import app.garage_manager.data.files.DocumentStore
import app.garage_manager.data.local.GarageDatabase
import app.garage_manager.data.local.MaintenanceRuleEntity
import app.garage_manager.data.repository.RoomDocumentRepository
import app.garage_manager.data.repository.RoomExpenseRepository
import app.garage_manager.data.repository.RoomVehicleRepository
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: GarageDatabase
    private lateinit var store: DocumentStore
    private lateinit var backup: BackupRepository
    private lateinit var vehicles: RoomVehicleRepository
    private lateinit var expenses: RoomExpenseRepository
    private lateinit var documents: RoomDocumentRepository
    private val t0 = Instant.parse("2026-12-01T10:00:00Z")
    private val clock = Clock.fixed(Instant.parse("2026-12-04T10:00:00Z"), ZoneOffset.UTC)
    private val counter = AtomicInteger()

    @Before
    fun setUp() = runTest {
        db = Room.inMemoryDatabaseBuilder(context, GarageDatabase::class.java).allowMainThreadQueries().build()
        store = DocumentStore(context) { "id-${counter.incrementAndGet()}" }
        store.deleteAll()
        backup = BackupRepository(db, db.backupDao(), db.documentDao(), store, clock)
        vehicles = RoomVehicleRepository(
            db, db.vehicleDao(), db.odometerDao(), db.fuelDao(), db.maintenanceDao(), db.expenseDao(), db.documentDao(),
            db.insuranceDao(), db.reminderDao(),
        )
        expenses = RoomExpenseRepository(db, db.expenseDao())
        documents = RoomDocumentRepository(db, db.documentDao())

        vehicles.create(
            Vehicle(id = "v1", nickname = "Ibiza", type = VehicleType.CAR, createdAt = t0, updatedAt = t0),
            OdometerReading("o1", "v1", java.time.LocalDate.parse("2026-01-01"), 80_000, OdometerSource.INITIAL, createdAt = t0, updatedAt = t0),
        )
        expenses.save(expense("e1", 1_000, t0))
        val file = (store.store("%PDF-1.7 policy".toByteArray().inputStream()) as DocumentStore.ImportResult.Stored).file
        documents.save(
            Document(
                id = "d1", vehicleId = "v1", category = DocumentCategory.INSURANCE, name = "Policy",
                files = listOf(DocumentFile("f1", file.fileName, file.fileType, file.sizeBytes, file.sha256)), createdAt = t0, updatedAt = t0,
            ),
        )
    }

    @After
    fun tearDown() {
        db.close()
        store.deleteAll()
    }

    private fun expense(id: String, cents: Long, at: Instant) = Expense(
        id, "v1", ExpenseCategory.TOLLS, java.time.LocalDate.parse("2026-03-01"), Money(cents), createdAt = t0, updatedAt = at,
    )

    private suspend fun exportToFile(): File {
        val out = ByteArrayOutputStream()
        backup.export(out)
        return File(context.cacheDir, "test-backup.zip").apply { writeBytes(out.toByteArray()) }
    }

    @Test
    fun replaceRestoresRowsAndFiles() = runTest {
        val file = exportToFile()
        val fileName = documents.get("d1")!!.fileName
        vehicles.delete("v1", t0.plusSeconds(60))
        store.delete(fileName)

        val loaded = backup.open(file)
        assertEquals(1, loaded.vehicles)
        assertEquals(1, loaded.documents)
        backup.importReplace(loaded)

        assertEquals("Ibiza", vehicles.getVehicle("v1")?.nickname)
        assertEquals(Money(1_000), expenses.get("e1")?.amount)
        assertTrue(store.exists(fileName))
        assertEquals("%PDF-1.7 policy", store.file(fileName).readText())
    }

    @Test
    fun mergeKeepsTheLaterChange() = runTest {
        val file = exportToFile()
        expenses.save(expense("e1", 2_000, t0.plusSeconds(3600))) // edited here after the backup
        expenses.save(expense("e2", 500, t0))                   // only here
        db.backupDao().deleteExpenses()
        expenses.save(expense("e1", 2_000, t0.plusSeconds(3600)))
        expenses.save(expense("e2", 500, t0))

        backup.importMerge(backup.open(file))

        assertEquals(Money(2_000), expenses.get("e1")?.amount)
        assertEquals(Money(500), expenses.get("e2")?.amount)
    }

    @Test
    fun aDeletionInTheBackupBeatsAnOlderEdit() = runTest {
        expenses.delete("e1", t0.plusSeconds(7200))
        val file = exportToFile()
        db.backupDao().deleteExpenses()
        expenses.save(expense("e1", 3_000, t0.plusSeconds(60)))

        backup.importMerge(backup.open(file))

        assertNull(expenses.get("e1"))
    }

    @Test
    fun aFileWhoseContentDoesNotMatchItsHashIsNotRestored() = runTest {
        val doc = documents.get("d1")!!
        val zip = File(context.cacheDir, "tampered.zip")
        val json = backup.snapshot().let { kotlinx.serialization.json.Json.encodeToString(BackupFile.serializer(), it) }
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry(BackupRepository.JSON_ENTRY)); out.write(json.toByteArray()); out.closeEntry()
            out.putNextEntry(ZipEntry(BackupRepository.documentEntry(doc.fileName))); out.write("%PDF-1.7 changed".toByteArray()); out.closeEntry()
        }
        store.delete(doc.fileName)
        backup.importReplace(backup.open(zip))
        assertFalse(store.exists(doc.fileName))
        assertEquals("Policy", documents.get("d1")?.name)
    }

    @Test
    fun aTamperedCopyNeverReplacesTheGoodFileOnTheDevice() = runTest {
        val doc = documents.get("d1")!!
        val good = store.file(doc.fileName).readBytes()
        val zip = File(context.cacheDir, "tampered-keep.zip")
        val json = backup.snapshot().let { kotlinx.serialization.json.Json.encodeToString(BackupFile.serializer(), it) }
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry(BackupRepository.JSON_ENTRY)); out.write(json.toByteArray()); out.closeEntry()
            out.putNextEntry(ZipEntry(BackupRepository.documentEntry(doc.fileName))); out.write("%PDF-1.7 changed".toByteArray()); out.closeEntry()
        }
        // The local file is still there, with the right content, when the tampered backup is imported.
        backup.importReplace(backup.open(zip))
        assertTrue(store.exists(doc.fileName))
        assertArrayEquals(good, store.file(doc.fileName).readBytes())
        assertFalse(File(store.file(doc.fileName).parentFile, doc.fileName + ".part").exists())
    }

    @Test
    fun mergeNeverLetsTwoDocumentsShareAFile() = runTest {
        val local = documents.get("d1")!!
        val data = backup.snapshot()
        // Another device's document, with its own id, naming the file this device's d1 uses.
        val foreign = data.documents.single().copy(id = "d7", name = "Other", updatedAt = t0.plusSeconds(60).toEpochMilli())
        val zip = File(context.cacheDir, "shared-file.zip")
        val json = kotlinx.serialization.json.Json.encodeToString(BackupFile.serializer(), data.copy(documents = listOf(foreign)))
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry(BackupRepository.JSON_ENTRY)); out.write(json.toByteArray()); out.closeEntry()
        }

        backup.importMerge(backup.open(zip))

        assertNull(documents.get("d7"))
        assertEquals(local, documents.get("d1"))
        assertTrue(store.exists(local.fileName))
    }

    @Test
    fun mergeKeepsOneSchedulePerCategory() = runTest {
        val local = MaintenanceRuleEntity("local", "v1", MaintenanceCategory.ENGINE_OIL, null, 12, null, null, t0, t0, null, 1)
        db.backupDao().upsertMaintenanceRules(listOf(local))
        val ms = t0.toEpochMilli()
        val data = backup.snapshot().copy(
            maintenanceRules = listOf(BRule("other", "v1", "ENGINE_OIL", intervalM = 15_000, createdAt = ms, updatedAt = ms + 60_000)),
        )
        val zip = File(context.cacheDir, "rules.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            out.putNextEntry(ZipEntry(BackupRepository.JSON_ENTRY))
            out.write(kotlinx.serialization.json.Json.encodeToString(BackupFile.serializer(), data).toByteArray())
            out.closeEntry()
        }

        backup.importMerge(backup.open(zip))

        val live = db.backupDao().maintenanceRules().filter { it.deletedAt == null }
        assertEquals(listOf("other"), live.map { it.id })
    }

    @Test
    fun refusesFilesThatAreNotBackups() = runTest {
        val notZip = File(context.cacheDir, "x.zip").apply { writeText("hello") }
        expect(BackupException.Reason.NOT_BACKUP) { backup.open(notZip) }
        expect(BackupException.Reason.NOT_BACKUP) { backup.parse("""{"format":"other","version":1}""") }
        expect(BackupException.Reason.TOO_NEW) { backup.parse("""{"format":"garage-manager-backup","version":99}""") }
    }

    @Test
    fun cleaningDropsRowsThatWouldCorruptData() = runTest {
        val data = backup.snapshot()
        val v = data.vehicles.single()
        val file0 = data.documents.single().files.single()
        val dirty = data.copy(
            vehicles = data.vehicles + v.copy(id = "bad id!") + v.copy(id = "v2", type = "SPACESHIP") + v.copy(id = "v3", updatedAt = Long.MAX_VALUE),
            expenses = data.expenses + data.expenses.single().copy(id = "e9", vehicleId = "missing") +
                data.expenses.single().copy(id = "e8", currency = "XXZ") + data.expenses.single().copy(id = "e7", amountMinor = -5),
            documents = data.documents + data.documents.single().copy(id = "d9", files = listOf(file0.copy(id = "f9", fileName = "../../x.pdf"))) +
                data.documents.single().copy(id = "d8", files = listOf(file0.copy(id = "f8", fileName = "abc-8.png"))), // a PDF file named as a PNG
        )
        val ms = t0.toEpochMilli()
        val rule = BRule("r1", "v1", "ENGINE_OIL", intervalMonths = 12, createdAt = ms, updatedAt = ms)
        val policy = BPolicy("p1", "v1", "Mapfre", startDate = 20_000, expiryDate = 20_365, createdAt = ms, updatedAt = ms)
        val more = dirty.copy(
            vehicles = dirty.vehicles + v.copy(id = "v4", powerHp = -1) + v.copy(id = "v5", engineCapacityCc = 5_000_000),
            policies = listOf(policy, policy.copy(id = "p2", expiryDate = 19_000)),
            maintenanceRules = listOf(
                rule, rule.copy(id = "r2", updatedAt = ms + 1), // a second schedule for the same category: the newer stays
                rule.copy(id = "r3", category = "TIRES"), rule.copy(id = "r4", deletedAt = ms, updatedAt = ms + 5),
            ),
        )
        val clean = BackupRepository.clean(more, clock.millis())
        assertEquals(listOf("p1"), clean.policies.map { it.id })
        assertEquals(listOf("r2", "r3", "r4"), clean.maintenanceRules.map { it.id })
        assertEquals(listOf("v1"), clean.vehicles.map { it.id })
        assertEquals(listOf("e1"), clean.expenses.map { it.id })
        assertEquals(listOf("d1"), clean.documents.map { it.id })
    }

    private suspend fun expect(reason: BackupException.Reason, block: suspend () -> Unit) {
        try {
            block()
            fail("Expected $reason")
        } catch (e: BackupException) {
            assertEquals(reason, e.reason)
        }
    }

    @Test
    fun aDocumentWithSeveralFilesRoundTrips() = runTest {
        val second = (store.store("%PDF-1.7 back side".toByteArray().inputStream()) as DocumentStore.ImportResult.Stored).file
        val first = documents.get("d1")!!
        documents.save(first.copy(files = first.files + DocumentFile("f2", second.fileName, second.fileType, second.sizeBytes, second.sha256)))
        val file = exportToFile()
        store.deleteAll()

        backup.importReplace(backup.open(file))

        val restored = documents.get("d1")!!
        assertEquals(listOf("f1", "f2"), restored.files.map { it.id })
        assertEquals("%PDF-1.7 back side", store.file(second.fileName).readText())
        assertEquals("%PDF-1.7 policy", store.file(first.fileName).readText())
    }

    @Test
    fun aBackupFromBeforeSeveralFilesStillImports() = runTest {
        val doc = backup.snapshot().documents.single()
        // The older format: the single file in the document's own fields, no file list.
        val old = doc.copy(files = emptyList())
        val parsed = backup.parse(kotlinx.serialization.json.Json.encodeToString(BackupFile.serializer(), backup.snapshot().copy(documents = listOf(old))))
        assertEquals(listOf(doc.fileName), parsed.documents.single().files.map { it.fileName })
    }
}
