package com.example.batterystorage.rgr.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Окрема база даних РГР. Відокремлена від battery_database практичних робіт,
 * щоб не змінювати їхню схему і не писати міграцію.
 */
@Database(
    entities = [
        StorageUnitEntity::class,
        TelemetryEntity::class,
        SystemSampleEntity::class,
        AlarmEntity::class,
        ControlCommandEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class EssDatabase : RoomDatabase() {
    abstract fun unitDao(): StorageUnitDao
    abstract fun telemetryDao(): TelemetryDao
    abstract fun sampleDao(): SystemSampleDao
    abstract fun alarmDao(): AlarmDao
    abstract fun commandDao(): ControlCommandDao

    companion object {
        /** Ім'я бази основного об'єкта лишається тим самим, щоб зберегти накопичену історію. */
        const val PRIMARY_NAME = "ess_database"

        fun nameForSite(siteId: Int, primary: Boolean) = if (primary) PRIMARY_NAME else "ess_site_$siteId"

        /** Версія 2: нова колонка теплоємності стійки (значення за замовчуванням — як у версії 1). */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE storage_units ADD COLUMN heatCapacityJPerK REAL NOT NULL DEFAULT 1000000.0")
            }
        }

        private val instances = mutableMapOf<String, EssDatabase>()

        /** Окрема база для кожного об'єкта: дані різних СНЕ не змішуються. */
        fun get(context: Context, name: String = PRIMARY_NAME): EssDatabase = synchronized(instances) {
            instances.getOrPut(name) {
                Room.databaseBuilder(context.applicationContext, EssDatabase::class.java, name)
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
            }
        }
    }
}
