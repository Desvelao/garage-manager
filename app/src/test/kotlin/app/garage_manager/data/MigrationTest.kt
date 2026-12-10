package app.garage_manager.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import app.garage_manager.data.local.GarageDatabase
import app.garage_manager.data.local.MIGRATION_1_2
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Checks real databases built from the exported schemas (app/schemas). The schema was reset to version 1 before the
 * first release; for every later version add a test here that creates the previous version, fills it, runs the
 * migration and checks no data is lost.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MigrationTest {
    private val dbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), GarageDatabase::class.java)

    @Test
    fun version1MatchesTheExportedSchema() {
        helper.createDatabase(dbName, 1).use { db ->
            db.execSQL(
                "INSERT INTO vehicles (id, nickname, type, status, created_at, updated_at, version) " +
                    "VALUES ('v1', 'Ibiza', 'CAR', 'ACTIVE', 1, 1, 1)",
            )
            db.execSQL(
                "INSERT INTO documents (id, vehicle_id, category, name, file_name, file_type, size_bytes, sha256, " +
                    "created_at, updated_at, version) VALUES ('d1', 'v1', 'ITV', 'ITV 2026', 'd1.pdf', 'PDF', 10, 'x', 1, 1, 1)",
            )
        }
        // Validates the database against 1.json (tables, columns, indices, foreign keys) and fails on any mismatch.
        helper.runMigrationsAndValidate(dbName, 1, true).use { db ->
            db.query("SELECT name FROM documents WHERE id = 'd1'").use {
                it.moveToFirst()
                assertEquals("ITV 2026", it.getString(0))
            }
        }
    }

    @Test
    fun version1To2MovesEachDocumentsFileIntoDocumentFiles() {
        helper.createDatabase(dbName, 1).use { db ->
            db.execSQL(
                "INSERT INTO vehicles (id, nickname, type, status, created_at, updated_at, version) " +
                    "VALUES ('v1', 'Ibiza', 'CAR', 'ACTIVE', 1, 1, 1)",
            )
            db.execSQL(
                "INSERT INTO documents (id, vehicle_id, category, name, file_name, file_type, size_bytes, sha256, " +
                    "created_at, updated_at, version) VALUES ('d1', 'v1', 'ITV', 'ITV 2026', 'd1.pdf', 'PDF', 10, 'x', 1, 1, 1)",
            )
            db.execSQL(
                "INSERT INTO documents (id, vehicle_id, category, name, file_name, file_type, size_bytes, sha256, " +
                    "created_at, updated_at, deleted_at, version) VALUES ('d2', 'v1', 'OTHER', 'Old', 'd2.png', 'PNG', 20, 'y', 1, 1, 5, 2)",
            )
        }
        helper.runMigrationsAndValidate(dbName, 2, true, MIGRATION_1_2).use { db ->
            db.query("SELECT id, name, deleted_at, version FROM documents ORDER BY id").use {
                assertEquals(2, it.count)
                it.moveToFirst()
                assertEquals("ITV 2026", it.getString(1))
                it.moveToNext()
                assertEquals(5L, it.getLong(2))
                assertEquals(2L, it.getLong(3))
            }
            db.query("SELECT id, document_id, file_name, file_type, size_bytes, sha256, position FROM document_files ORDER BY id").use {
                assertEquals(2, it.count)
                it.moveToFirst()
                assertEquals("d1-0", it.getString(0))
                assertEquals("d1", it.getString(1))
                assertEquals("d1.pdf", it.getString(2))
                assertEquals("PDF", it.getString(3))
                assertEquals(10L, it.getLong(4))
                assertEquals("x", it.getString(5))
                assertEquals(0, it.getInt(6))
                it.moveToNext()
                assertEquals("d2.png", it.getString(2))
            }
        }
    }
}
