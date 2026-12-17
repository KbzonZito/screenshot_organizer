package dev.martinvergara.capturas.index

import androidx.room.migration.Migration

/**
 * Every schema change after a release needs its migration here, plus a case in MigrationTest.
 * The index keeps what can't be rebuilt from the photos (hand-picked categories, notes,
 * kept/temporary), so it is never wiped on upgrade.
 */
object Migrations {
    val ALL: Array<Migration> = arrayOf()
}
