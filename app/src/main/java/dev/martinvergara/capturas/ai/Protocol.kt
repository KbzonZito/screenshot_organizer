package dev.martinvergara.capturas.ai

import kotlinx.serialization.Serializable

// What Shoebox and Shoebox AI say to each other. The same file is in both projects: a change here
// goes there too, and PROTOCOL goes up when an older one could not understand it.
const val PROTOCOL = 1

/** Methods of the provider in Shoebox AI. */
object Call {
    const val STATUS = "status"
    const val RUN = "run"
    const val ESTIMATE = "estimate"
    const val BATCH_START = "batch_start"
    const val BATCH_RESULTS = "batch_results"

    /** Extras: the request and its picture as open files, since a call can only carry about 1 MB. */
    const val BODY = "body"
    const val IMAGE = "image"
}

/** What can be turned on in Shoebox AI, one by one. Stored by name. */
enum class Function { Titles, Sort, Receipts, Events, Ask, Describe, Format, Translate, Collections }

/** Why there is no answer. */
enum class Problem { Off, NoKey, BadKey, Cap, Offline, Busy, Credit, Refused, Unreadable, Failed }

/** Amounts of money in millionths of a dollar. */
@Serializable
data class Status(
    val protocol: Int = PROTOCOL,
    val ready: Boolean = false,
    val on: List<String> = emptyList(),
    val spent: Long = 0,
    val cap: Long = 0,
    /** Screenshots of a batch still waiting. */
    val waiting: Int = 0,
) {
    fun has(f: Function) = ready && f.name in on
}

@Serializable
data class Item(
    val id: Long,
    val app: String? = null,
    /** When it was taken, "2026-12-29T18:30". */
    val at: String,
    val text: String = "",
    /** Which of [Function.Titles], Sort, Receipts and Events are wanted for this one. */
    val want: List<String> = emptyList(),
)

@Serializable
data class CategoryOption(val key: String, val name: String)

@Serializable
data class Request(
    val function: String,
    /** Language of the answer, "es" or "en". */
    val language: String,
    val items: List<Item> = emptyList(),
    val categories: List<CategoryOption> = emptyList(),
    val question: String = "",
)

@Serializable
data class Reply(
    val problem: String? = null,
    val reads: List<Read> = emptyList(),
    val text: String = "",
    /** Ids of the screenshots an answer came from. */
    val sources: List<Long> = emptyList(),
    val groups: List<Group> = emptyList(),
    /** For estimates and what was spent. */
    val cost: Long = 0,
    /** Batches: "none", "waiting", "more" (ask again for the rest) or "done". */
    val batch: String = "",
)

@Serializable
data class Read(
    val id: Long,
    val title: String = "",
    val summary: String = "",
    val category: String? = null,
    val receipt: ReadReceipt? = null,
    val events: List<ReadEvent> = emptyList(),
)

/** [total] with a point for decimals and no thousands: "12990" or "12.50". */
@Serializable
data class ReadReceipt(val merchant: String, val total: String, val currency: String, val date: String? = null)

/** Dates as "2026-12-29", with "T18:30" when there is a time. */
@Serializable
data class ReadEvent(val title: String, val place: String? = null, val start: String, val end: String? = null)

@Serializable
data class Group(val name: String, val ids: List<Long>)
