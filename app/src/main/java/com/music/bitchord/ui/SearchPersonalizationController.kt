package com.music.bitchord.ui

import com.music.bitchord.data.YtMusicRepository.SearchPage
import com.music.bitchord.data.model.SearchFilter
import com.music.bitchord.data.model.SearchResult
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.stats.ListeningStats
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Search state is owned by the ViewModel's main thread. Only ranking and I/O leave it. */
internal class SearchPersonalizationController(
    private val scope: CoroutineScope,
    private val fetch: suspend (String, SearchFilter, List<SearchResult>?, Boolean) -> Candidates,
    private val next: suspend (String, SearchFilter) -> SearchPage?,
    private val playCounts: suspend () -> Map<String, Int>,
    private val prefetch: (List<SearchResult>) -> Unit,
    private val rankingDispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    data class Candidates(
        val rows: List<SearchResult>,
        val continuation: String? = null,
        val before: List<SearchResult> = emptyList(),
        val after: List<SearchResult> = emptyList(),
        val cacheable: Boolean = true,
        val emptyMessage: String,
    )

    private data class Key(val query: String, val filter: SearchFilter)
    private class Request(val key: Key, val revision: Long, var token: String? = null)
    private var current: Request? = null
    private var searchJob: Job? = null
    private var pageJob: Job? = null
    private val cache = object : LinkedHashMap<Key, SearchPage>(100, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Key, SearchPage>?) = size > 100
    }
    private val _results = MutableStateFlow<UiState<List<SearchResult>>?>(null)
    val results = _results.asStateFlow()
    private val _loadingMore = MutableStateFlow(false)
    val loadingMore = _loadingMore.asStateFlow()
    private val policy = ListeningStats.personalizationRevision
    private var cacheRevision = policy.value

    init {
        // Observe the revision, not just the Boolean. StateFlow can conflate OFF → ON.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            policy.drop(1).collect {
                if (cacheRevision != policy.value) resetAndRefresh()
            }
        }
    }

    fun resetAndRefresh() {
        val submitted = current?.key
        clear(clearCache = true)
        // Only refresh a submitted search. Never transmit unsubmitted edits or an add-on query.
        if (submitted != null) search(submitted.query, submitted.filter, policyRefresh = true)
    }

    fun clear(clearCache: Boolean = false) {
        current = null
        searchJob?.cancel()
        pageJob?.cancel()
        _loadingMore.value = false
        _results.value = null
        if (clearCache) {
            cache.clear()
            cacheRevision = policy.value
        }
    }

    private fun owns(request: Request) = current === request && request.revision == policy.value

    fun search(query: String, filter: SearchFilter, refresh: Boolean = false, policyRefresh: Boolean = false) {
        clear(clearCache = cacheRevision != policy.value)
        val key = Key(query, filter)
        val request = Request(key, policy.value)
        current = request
        val exact = cache[key]
        val cached = exact ?: cache.entries
            .filter { it.key.filter == filter && query.startsWith(it.key.query, ignoreCase = true) }
            .maxByOrNull { it.key.query.length }?.value
        _results.value = cached?.let { UiState.Success(it.rows) } ?: UiState.Loading
        if (exact != null && !refresh) {
            request.token = exact.continuation
            return
        }

        searchJob = scope.launch {
            val page = fetch(query, filter, exact?.rows, policyRefresh)
            if (!owns(request)) return@launch
            val plays = if (ListeningStats.personalizationEnabled.value && page.rows.isNotEmpty()) {
                playCounts()
            } else emptyMap()
            if (!owns(request)) return@launch
            val rows = withContext(rankingDispatcher) {
                val ranked = rankSearchRows(query, page.rows, plays, showTopCard = filter == SearchFilter.ALL)
                distinctSearchRows(page.before + ranked + page.after)
            }
            if (!owns(request)) return@launch
            if (rows.isEmpty()) {
                _results.value = UiState.Error(page.emptyMessage)
                return@launch
            }
            if (page.cacheable) cache[key] = SearchPage(rows, page.continuation)
            request.token = page.continuation
            _results.value = UiState.Success(rows)
            prefetch(rows)
        }
    }

    fun loadMore() {
        val request = current ?: return
        val token = request.token ?: return
        if (!owns(request) || _loadingMore.value) return
        _loadingMore.value = true
        pageJob = scope.launch {
            try {
                val page = next(token, request.key.filter) ?: return@launch
                if (!owns(request)) return@launch
                val appended = withContext(rankingDispatcher) {
                    rankSearchRows(request.key.query, page.rows, showTopCard = false)
                }
                if (!owns(request)) return@launch
                val previous = (_results.value as? UiState.Success)?.data.orEmpty()
                val merged = distinctSearchRows(previous + appended)
                cache[request.key] = SearchPage(merged, page.continuation)
                request.token = page.continuation
                _results.value = UiState.Success(merged)
            } finally {
                if (owns(request)) _loadingMore.value = false
            }
        }
    }
}
