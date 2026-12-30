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

    /** 0.7: collections, saved searches, albums, and what Shoebox AI writes (searchable too). */
    private val V3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE screenshots ADD COLUMN moved INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE screenshots ADD COLUMN title TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE screenshots ADD COLUMN summary TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE screenshots ADD COLUMN aiState INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE found ADD COLUMN title TEXT")
            db.execSQL("ALTER TABLE found ADD COLUMN place TEXT")
            db.execSQL("ALTER TABLE found ADD COLUMN until INTEGER")
            db.execSQL("ALTER TABLE found ADD COLUMN ai INTEGER NOT NULL DEFAULT 0")
            // The text index gains two columns: made again from the table. Room puts its triggers back afterwards
            db.execSQL("DROP TABLE IF EXISTS screenshots_fts")
            db.execSQL(
                "CREATE VIRTUAL TABLE IF NOT EXISTS `screenshots_fts` USING FTS4(`text` TEXT NOT NULL, `note` TEXT NOT NULL, `sourceApp` TEXT, " +
                    "`labels` TEXT NOT NULL, `displayName` TEXT NOT NULL, `title` TEXT NOT NULL, `summary` TEXT NOT NULL, " +
                    "tokenize=unicode61 `remove_diacritics=2`, content=`screenshots`)",
            )
            db.execSQL("INSERT INTO screenshots_fts(screenshots_fts) VALUES ('rebuild')")
            db.execSQL("CREATE TABLE IF NOT EXISTS collections (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, createdAt INTEGER NOT NULL)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS collection_items (collectionId INTEGER NOT NULL, screenshotId INTEGER NOT NULL, " +
                    "PRIMARY KEY(collectionId, screenshotId), " +
                    "FOREIGN KEY(collectionId) REFERENCES collections(id) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                    "FOREIGN KEY(screenshotId) REFERENCES screenshots(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_collection_items_screenshotId ON collection_items (screenshotId)")
            db.execSQL("CREATE TABLE IF NOT EXISTS saved_searches (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, filter TEXT NOT NULL, createdAt INTEGER NOT NULL)")
        }
    }

    val ALL: Array<Migration> = arrayOf(V1_2, V2_3, V3_4)
}
