package dev.martinvergara.capturas.index

import androidx.sqlite.db.SimpleSQLiteQuery

/**
 * One list of screenshots. The grid pages through [thumbs], the detail swipes through [ids] and
 * the header shows [count]: all three come from the same conditions and order.
 */
data class ThumbQuery(
    private val where: String? = null,
    private val args: List<Any> = emptyList(),
    /** Always ends in id, so pages neither repeat nor skip rows taken at the same moment. */
    private val order: String = BY_DATE,
    private val orderArgs: List<Any> = emptyList(),
    /** What is in the vault is only listed by [VAULT]; every other list leaves it out. */
    private val vaulted: Boolean = false,
) {
    val byDate get() = order == BY_DATE

    fun thumbs() = select(THUMB, sorted = true)
    fun ids() = select("id", sorted = true)
    fun count() = select("COUNT(*)", sorted = false)

    private fun select(columns: String, sorted: Boolean) = SimpleSQLiteQuery(
        "SELECT $columns FROM screenshots" + " WHERE vaulted = ${if (vaulted) 1 else 0}" + (where?.let { " AND ($it)" } ?: "") + (if (sorted) " ORDER BY $order" else ""),
        (if (sorted) args + orderArgs else args).toTypedArray(),
    )

    companion object {
        const val BY_DATE = "dateTaken DESC, id DESC"
        val ALL = ThumbQuery()
        val TEMPORARY = ThumbQuery("keepState = ${Keep.TEMPORARY}", order = "expiresAt ASC, id ASC")
        val VAULT = ThumbQuery(vaulted = true)
        fun collection(id: Long) = ThumbQuery("id IN (SELECT screenshotId FROM collection_items WHERE collectionId = ?)", listOf(id))
        fun category(key: String) = ThumbQuery("category = ?", listOf(key))
    }
}
