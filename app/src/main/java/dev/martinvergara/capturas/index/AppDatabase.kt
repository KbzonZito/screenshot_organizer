package dev.martinvergara.capturas.index

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [Screenshot::class, ScreenshotFts::class, Found::class, CustomCategory::class, CategoryPrefs::class, Rule::class, Expense::class, SavedLink::class, Collection::class, CollectionItem::class, SavedSearch::class],
    version = 4,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun screenshots(): ScreenshotDao
    abstract fun categories(): CategoryDao
    abstract fun expenses(): ExpenseDao
    abstract fun links(): LinkDao
    abstract fun collections(): CollectionDao
    abstract fun searches(): SearchDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "index.db")
                // Schema changes need a migration (see Migrations): the index holds user decisions
                // (categories, notes, kept/temporary) that cannot be rebuilt from MediaStore.
                .addMigrations(*Migrations.ALL)
                .build()
    }
}
