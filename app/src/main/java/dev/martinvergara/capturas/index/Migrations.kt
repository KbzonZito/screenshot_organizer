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

    val ALL: Array<Migration> = arrayOf(V1_2)
}
