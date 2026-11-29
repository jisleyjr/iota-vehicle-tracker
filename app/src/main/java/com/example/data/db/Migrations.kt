package com.example.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Copies service history forward. Existing rows keep their cost, odometer, date, and hours.
 * `whatWasDone` becomes `title`, and `type` is `OTHER` so the upgrade does not guess a category.
 * `tireSetId` is a plain nullable column (no foreign key) so deleting a vehicle can still cascade
 * service rows and tire sets without a restrict cycle.
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `tire_sets` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `vehicleId` INTEGER NOT NULL,
                `name` TEXT NOT NULL,
                `brand` TEXT,
                `size` TEXT,
                `purchaseDate` INTEGER,
                FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_tire_sets_vehicleId` ON `tire_sets` (`vehicleId`)"
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `maintenance_new` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `vehicleId` INTEGER NOT NULL,
                `title` TEXT NOT NULL,
                `cost` REAL NOT NULL,
                `odometer` REAL NOT NULL,
                `date` INTEGER NOT NULL,
                `hours` REAL,
                `type` TEXT NOT NULL,
                `description` TEXT,
                `tireSetId` INTEGER,
                FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT INTO `maintenance_new` (
                `id`, `vehicleId`, `title`, `cost`, `odometer`, `date`, `hours`, `type`, `description`, `tireSetId`
            )
            SELECT `id`, `vehicleId`, `whatWasDone`, `cost`, `odometer`, `date`, `hours`, 'OTHER', NULL, NULL
            FROM `maintenance`
            """.trimIndent()
        )
        db.execSQL("DROP TABLE `maintenance`")
        db.execSQL("ALTER TABLE `maintenance_new` RENAME TO `maintenance`")
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_maintenance_vehicleId` ON `maintenance` (`vehicleId`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_maintenance_tireSetId` ON `maintenance` (`tireSetId`)"
        )
    }
}

/**
 * Adds payment logging. Existing vehicles stay visible (`paymentsHidden` defaults to 0) and gain
 * empty `payments` and `recurring_payments` tables. Vehicle foreign keys cascade on delete.
 * The CREATE statements match the exported Room schema, including the trailing space Room emits
 * before the closing parenthesis of a foreign key.
 */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "ALTER TABLE `vehicles` ADD COLUMN `paymentsHidden` INTEGER NOT NULL DEFAULT 0"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `payments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `vehicleId` INTEGER NOT NULL, `type` TEXT NOT NULL, `amount` REAL NOT NULL, `date` INTEGER NOT NULL, `note` TEXT, `recurringId` INTEGER, `originalDueDate` INTEGER, `transferId` TEXT NOT NULL, FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_payments_vehicleId` ON `payments` (`vehicleId`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_payments_recurringId` ON `payments` (`recurringId`)"
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_payments_transferId` ON `payments` (`transferId`)"
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_payments_recurringId_originalDueDate` ON `payments` (`recurringId`, `originalDueDate`)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `recurring_payments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `vehicleId` INTEGER NOT NULL, `type` TEXT NOT NULL, `amount` REAL NOT NULL, `frequency` TEXT NOT NULL, `dayOfMonth` INTEGER NOT NULL, `startDate` INTEGER NOT NULL, `nextDueDate` INTEGER NOT NULL, `active` INTEGER NOT NULL, `note` TEXT, `transferId` TEXT NOT NULL, FOREIGN KEY(`vehicleId`) REFERENCES `vehicles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_recurring_payments_vehicleId` ON `recurring_payments` (`vehicleId`)"
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_recurring_payments_transferId` ON `recurring_payments` (`transferId`)"
        )
    }
}
