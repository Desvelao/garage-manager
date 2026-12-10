package app.garage_manager.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Version 2: a document can have several files. Each document's single file moves from the `documents` columns
 * into one `document_files` row (position 0, id `<document id>-0`). The files are staged in a temporary table
 * because dropping `documents` would otherwise cascade into `document_files`.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TEMP TABLE `doc_files_stage` AS SELECT `id` || '-0' AS `id`, `id` AS `document_id`, " +
                "`file_name`, `file_type`, `size_bytes`, `sha256`, 0 AS `position` FROM `documents`",
        )
        db.execSQL(
            "CREATE TABLE `documents_new` (`id` TEXT NOT NULL, `vehicle_id` TEXT NOT NULL, `category` TEXT NOT NULL, " +
                "`name` TEXT NOT NULL, `issue_date` INTEGER, `expiry_date` INTEGER, `issuer` TEXT, `tags` TEXT, " +
                "`notes` TEXT, `owner_type` TEXT, `owner_id` TEXT, `created_at` INTEGER NOT NULL, " +
                "`updated_at` INTEGER NOT NULL, `deleted_at` INTEGER, `version` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`), FOREIGN KEY(`vehicle_id`) REFERENCES `vehicles`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        db.execSQL(
            "INSERT INTO `documents_new` (`id`, `vehicle_id`, `category`, `name`, `issue_date`, `expiry_date`, " +
                "`issuer`, `tags`, `notes`, `owner_type`, `owner_id`, `created_at`, `updated_at`, `deleted_at`, `version`) " +
                "SELECT `id`, `vehicle_id`, `category`, `name`, `issue_date`, `expiry_date`, `issuer`, `tags`, " +
                "`notes`, `owner_type`, `owner_id`, `created_at`, `updated_at`, `deleted_at`, `version` FROM `documents`",
        )
        db.execSQL("DROP TABLE `documents`")
        db.execSQL("ALTER TABLE `documents_new` RENAME TO `documents`")
        db.execSQL("CREATE INDEX `index_documents_vehicle_id_category` ON `documents` (`vehicle_id`, `category`)")
        db.execSQL("CREATE INDEX `index_documents_owner_type_owner_id` ON `documents` (`owner_type`, `owner_id`)")
        db.execSQL(
            "CREATE TABLE `document_files` (`id` TEXT NOT NULL, `document_id` TEXT NOT NULL, `file_name` TEXT NOT NULL, " +
                "`file_type` TEXT NOT NULL, `size_bytes` INTEGER NOT NULL, `sha256` TEXT NOT NULL, " +
                "`position` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`document_id`) REFERENCES `documents`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        db.execSQL("CREATE INDEX `index_document_files_document_id` ON `document_files` (`document_id`)")
        db.execSQL("CREATE INDEX `index_document_files_sha256` ON `document_files` (`sha256`)")
        db.execSQL(
            "INSERT INTO `document_files` (`id`, `document_id`, `file_name`, `file_type`, `size_bytes`, `sha256`, `position`) " +
                "SELECT `id`, `document_id`, `file_name`, `file_type`, `size_bytes`, `sha256`, `position` FROM `doc_files_stage`",
        )
        db.execSQL("DROP TABLE `doc_files_stage`")
    }
}
