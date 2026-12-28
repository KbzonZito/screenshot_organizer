package dev.martinvergara.capturas.ui.components

import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.insertSeparators
import androidx.paging.map
import dev.martinvergara.capturas.Graph
import dev.martinvergara.capturas.index.Thumb
import dev.martinvergara.capturas.index.ThumbQuery
import dev.martinvergara.capturas.ui.Navigator
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface GridItem {
    data class Day(val date: LocalDate) : GridItem
    data class Shot(val thumb: Thumb) : GridItem
}

/** A list of screenshots for a [ThumbGrid], loaded by pages while scrolling. Belongs in a ViewModel. */
@OptIn(ExperimentalCoroutinesApi::class)
class ThumbPages(private val query: StateFlow<ThumbQuery?>, private val scope: CoroutineScope) {
    constructor(query: ThumbQuery, scope: CoroutineScope) : this(kotlinx.coroutines.flow.MutableStateFlow(query), scope)

    private val dao = Graph.db.screenshots()

    val items: Flow<PagingData<GridItem>> = query.flatMapLatest { if (it == null) emptyFlow() else pages(it) }.cachedIn(scope)

    /** Null until known, or when there is nothing to look for. */
    val count: StateFlow<Int?> = query.flatMapLatest { if (it == null) flowOf(null) else dao.countOf(it.count()) }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), null)

    private fun pages(query: ThumbQuery): Flow<PagingData<GridItem>> {
        val zone = ZoneId.systemDefault()
        fun GridItem.Shot.day() = Instant.ofEpochMilli(thumb.dateTaken).atZone(zone).toLocalDate()
        return Pager(CONFIG) { dao.pagedThumbs(query.thumbs()) }.flow.map { page ->
            val shots = page.map { GridItem.Shot(it) }
            if (!query.byDate) shots.map { it }
            else shots.insertSeparators { before, after ->
                val day = after?.day()
                if (day == null || day == before?.day()) null else GridItem.Day(day)
            }
        }
    }

    /** Opens the detail, which swipes through the whole list and not only through the loaded pages. */
    fun open(navigator: Navigator, id: Long, listKey: String) {
        val list = query.value ?: return
        scope.launch { navigator.openScreenshot(id, listKey, dao.ids(list.ids())) }
    }

    private companion object {
        // A phone shows 10 to 50 thumbnails at once, depending on the columns
        val CONFIG = PagingConfig(pageSize = 60, prefetchDistance = 90, initialLoadSize = 180, enablePlaceholders = false)
    }
}
