package dev.martinvergara.capturas

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import dev.martinvergara.capturas.index.AppDatabase
import dev.martinvergara.capturas.index.Migrations
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Guards installed copies: a released schema may never change, and every released version must
 * open with the current app (through its migrations) without losing data.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MigrationTest {
    private val dbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    /** Schemas of published versions, frozen when each version ships. */
    private val released: Map<Int, String> =
        File(javaClass.classLoader!!.getResource("released-schemas")!!.toURI()).listFiles()!!
            .associate { it.nameWithoutExtension.toInt() to identityHash(it.readText()) }

    private fun identityHash(json: String) = JSONObject(json).getJSONObject("database").getString("identityHash")

    @Test
    fun releasedSchemasNeverChange() {
        val exported = File("schemas/dev.martinvergara.capturas.index.AppDatabase")
        released.forEach { (version, hash) ->
            val current = File(exported, "$version.json")
            assertTrue("Missing exported schema $version", current.exists())
            assertEquals(
                "Schema $version was already released: bump the version and add a migration instead of changing it",
                hash, identityHash(current.readText()),
            )
        }
    }

    @Test
    fun everyReleasedVersionOpensWithTheCurrentApp() {
        released.keys.sorted().forEach { version ->
            helper.createDatabase(dbName, version).apply {
                execSQL(
                    "INSERT INTO screenshots (id, displayName, relativePath, dateTaken, size, width, height, mimeType, " +
                        "generation, analysisState, text, lines, labels, categoryManual, categoryConfidence, hasLink, hasDate, " +
                        "hasPlace, keepState, note, reviewed, indexedAt) VALUES (1, 'a.jpg', 'DCIM/Screenshots/', 1, 10, 1080, 2340, 'image/jpeg', " +
                        "1, 1, 'hola', '[]', '', 1, 0, 0, 0, 0, 2, 'nota', 0, 1)",
                )
                close()
            }
            val db = Room.databaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java, dbName)
                .addMigrations(*Migrations.ALL)
                .allowMainThreadQueries()
                .build()
            db.openHelper.writableDatabase.query("SELECT note, keepState FROM screenshots WHERE id = 1").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("nota", c.getString(0))
                assertEquals(2, c.getInt(1))
            }
            // Still found by its text after the search table is made again
            db.openHelper.writableDatabase.query("SELECT rowid FROM screenshots_fts WHERE screenshots_fts MATCH 'hola*'").use { c -> assertTrue("v$version", c.moveToFirst()) }
            db.close()
            ApplicationProvider.getApplicationContext<android.content.Context>().deleteDatabase(dbName)
        }
    }
}
