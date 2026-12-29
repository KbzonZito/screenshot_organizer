package dev.martinvergara.capturas.index

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Every schema change after a release needs its migration here, plus a case in MigrationTest.
 * The index keeps what can't be rebuilt from the photos (hand-picked categories, notes,
 * kept/temporary), so it is never wiped on upgrade.
 */
object Migrations {
    /** 0.3: stored duplicate groups, and an index that serves each category already sorted by date. */
    private val V1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE screenshots ADD COLUMN dupGroup INTEGER")
            db.execSQL("DROP INDEX IF EXISTS index_screenshots_category")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_screenshots_category_dateTaken ON screenshots (category, dateTaken)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_screenshots_dupGroup ON screenshots (dupGroup)")
        }
    }

    /** 0.6: vault, reminders, expenses and saved links. */
    private val V2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE screenshots ADD COLUMN vaulted INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE screenshots ADD COLUMN remindAt INTEGER")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS expenses (screenshotId INTEGER NOT NULL, merchant TEXT NOT NULL, cents INTEGER NOT NULL, " +
                    "currency TEXT NOT NULL, at INTEGER NOT NULL, manual INTEGER NOT NULL, excluded INTEGER NOT NULL, PRIMARY KEY(screenshotId), " +
                    "FOREIGN KEY(screenshotId) REFERENCES screenshots(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS links (url TEXT NOT NULL, display TEXT NOT NULL, sourceApp TEXT, takenAt INTEGER NOT NULL, " +
                    "savedAt INTEGER NOT NULL, sentAt INTEGER, PRIMARY KEY(url))",
            )
        }
    }

    val ALL: Array<Migration> = arrayOf(V1_2, V2_3)
}
