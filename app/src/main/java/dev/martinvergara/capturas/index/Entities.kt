package dev.martinvergara.capturas.index

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.FtsOptions
import androidx.room.Index
import androidx.room.PrimaryKey

/** Where a screenshot is in the analysis queue. */
object Analysis {
    const val PENDING = 0
    const val DONE = 1
    const val FAILED = 2
}

/** What happens to a screenshot over time. */
object Keep {
    const val NONE = 0
    /** Goes to the system trash at [Screenshot.expiresAt] unless kept. */
    const val TEMPORARY = 1
    /** Never goes to the trash on its own; wins over every rule. */
    const val KEPT = 2
}

/**
 * One screenshot of the device, keyed by its MediaStore id. Media fields come from MediaStore and
 * are refreshed on every sync; the rest is ours (analysis and what the user decided) and survives it.
 */
@Entity(
    tableName = "screenshots",
    indices = [
        Index("dateTaken"), Index("category", "dateTaken"), Index("sourceApp"), Index("analysisState"),
        Index("keepState"), Index("dHash"), Index("dupGroup"),
    ],
)
data class Screenshot(
    @PrimaryKey val id: Long,
    val displayName: String,
    val relativePath: String,
    val dateTaken: Long,
    val size: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val generation: Long,
    /** Visible name of the app the screenshot was taken in, from the One UI file name. */
    val sourceApp: String? = null,
    val sourcePackage: String? = null,
    val analysisState: Int = Analysis.PENDING,
    val text: String = "",
    /** OCR lines with their boxes, as JSON (see [OcrLine]). */
    val lines: String = "",
    /** Image labels (English, from ML Kit), space separated. */
    val labels: String = "",
    val dHash: Long? = null,
    /** Screenshots that look the same share this (the lowest id among them); null when there is no other. */
    val dupGroup: Long? = null,
    /** [dev.martinvergara.capturas.model.CategoryKey] value; null until classified. */
    val category: String? = null,
    val categoryConfidence: Float = 0f,
    val categoryManual: Boolean = false,
    val hasLink: Boolean = false,
    val hasDate: Boolean = false,
    val hasPlace: Boolean = false,
    val keepState: Int = Keep.NONE,
    val expiresAt: Long? = null,
    val note: String = "",
    /** Seen in "Just in": accepted or corrected by the user. */
    val reviewed: Boolean = false,
    val indexedAt: Long = System.currentTimeMillis(),
    /** In the vault: only shown there, after unlocking. The file itself stays where it was. */
    @ColumnInfo(defaultValue = "0") val vaulted: Boolean = false,
    /** When to bring it back with a notification (see Reminders). */
    val remindAt: Long? = null,
    /** Moved to an album from here: still in the index, even though it left the screenshot folders. */
    @ColumnInfo(defaultValue = "0") val moved: Boolean = false,
    /** Written by Shoebox AI, when that companion app is installed and on. */
    @ColumnInfo(defaultValue = "''") val title: String = "",
    @ColumnInfo(defaultValue = "''") val summary: String = "",
    /** [Ai] value. */
    @ColumnInfo(defaultValue = "0") val aiState: Int = Ai.NONE,
)

/** Whether Shoebox AI has read a screenshot. */
object Ai {
    const val NONE = 0
    const val DONE = 1
    /** Sent in a batch, waiting for the answer. */
    const val SENT = 2
    /** The user said this one never goes to the AI. */
    const val NEVER = 3
}

/** MediaStore part of [Screenshot], for refreshing a row without touching the user's data. */
data class MediaFields(
    val id: Long,
    val displayName: String,
    val relativePath: String,
    val dateTaken: Long,
    val size: Long,
    val width: Int,
    val height: Int,
    val mimeType: String,
    val generation: Long,
    val sourceApp: String?,
    val sourcePackage: String?,
)

/** What reading a screenshot fills in. Leaves out everything the user may have decided meanwhile. */
data class AnalysisFields(
    val id: Long,
    val analysisState: Int,
    val text: String,
    val lines: String,
    val labels: String,
    val dHash: Long?,
    val hasLink: Boolean,
    val hasDate: Boolean,
    val hasPlace: Boolean,
)

/** Searchable text of each screenshot, kept in sync with [Screenshot] by Room's triggers. */
@Fts4(
    contentEntity = Screenshot::class,
    tokenizer = FtsOptions.TOKENIZER_UNICODE61,
    tokenizerArgs = ["remove_diacritics=2"],
)
@Entity(tableName = "screenshots_fts")
data class ScreenshotFts(
    val text: String,
    val note: String,
    val sourceApp: String?,
    val labels: String,
    val displayName: String,
    val title: String,
    val summary: String,
)

/** Something found in the text: a link, date, place, amount, phone or email. */
@Entity(
    tableName = "found",
    foreignKeys = [ForeignKey(Screenshot::class, ["id"], ["screenshotId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("screenshotId"), Index("type")],
)
data class Found(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val screenshotId: Long,
    /** [dev.martinvergara.capturas.analysis.FoundType] name. */
    val type: String,
    /** Normalized value: full URL, E.164-ish phone, ISO amount, address text. */
    val value: String,
    /** Text as it appears in the screenshot. */
    val display: String,
    /** For dates: epoch millis of the start. */
    val at: Long? = null,
    /** For dates: no time given. */
    val allDay: Boolean = false,
    /** For dates found by Shoebox AI: what happens then, where, and until when. */
    val title: String? = null,
    val place: String? = null,
    val until: Long? = null,
    @ColumnInfo(defaultValue = "0") val ai: Boolean = false,
)

/** What a receipt says was paid. Read from the text until the user corrects it ([manual]). */
@Entity(
    tableName = "expenses",
    foreignKeys = [ForeignKey(Screenshot::class, ["id"], ["screenshotId"], onDelete = ForeignKey.CASCADE)],
)
data class Expense(
    @PrimaryKey val screenshotId: Long,
    val merchant: String,
    /** Hundredths, so adding up never drifts. */
    val cents: Long,
    /** Symbol or code as shown: "$", "USD", "EUR", "GBP". */
    val currency: String,
    val at: Long,
    val manual: Boolean = false,
    /** The user said this is not an expense. Kept, so reading it again doesn't bring it back. */
    val excluded: Boolean = false,
)

/** A link the user chose to save. Outlives its screenshot. */
@Entity(tableName = "links")
data class SavedLink(
    @PrimaryKey val url: String,
    val display: String,
    val sourceApp: String?,
    val takenAt: Long,
    val savedAt: Long = System.currentTimeMillis(),
    /** When it was written to the Obsidian note; null if it wasn't. */
    val sentAt: Long? = null,
)

@Entity(tableName = "custom_categories")
data class CustomCategory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** [dev.martinvergara.capturas.model.CategoryIcon] name. */
    val icon: String,
)

/** Per-category preferences, for base and custom categories alike. */
@Entity(tableName = "category_prefs")
data class CategoryPrefs(
    @PrimaryKey val category: String,
    /** New screenshots of this category become temporary for this many days; null = never. */
    val temporaryDays: Int?,
)

/** "Whenever [field] contains [value], the category is [category]". Created by the user or from a correction. */
@Entity(tableName = "rules")
data class Rule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** "app" or "text". */
    val field: String,
    val value: String,
    val category: String,
    @ColumnInfo(defaultValue = "1") val enabled: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Screenshots put together by the user, whatever their category: a trip, a purchase, a project. */
@Entity(tableName = "collections")
data class Collection(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "collection_items",
    primaryKeys = ["collectionId", "screenshotId"],
    foreignKeys = [
        ForeignKey(Collection::class, ["id"], ["collectionId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Screenshot::class, ["id"], ["screenshotId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("screenshotId")],
)
data class CollectionItem(val collectionId: Long, val screenshotId: Long)

/** A search worth keeping, with its filters ([SearchFilter] as JSON). */
@Entity(tableName = "saved_searches")
data class SavedSearch(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val filter: String,
    val createdAt: Long = System.currentTimeMillis(),
)
