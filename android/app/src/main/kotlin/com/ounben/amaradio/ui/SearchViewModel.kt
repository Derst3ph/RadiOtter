package com.ounben.amaradio.ui

import java.util.Locale
import androidx.preference.PreferenceManager
import android.content.res.Resources
import com.ounben.amaradio.Utils
import com.ounben.amaradio.R
import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ounben.amaradio.AMARadioApp
import com.ounben.amaradio.database.AMARadioDatabase
import com.ounben.amaradio.database.toDataStation
import com.ounben.amaradio.station.DataRadioStation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The genres offered in the search. The tags are how the station directory spells them. */
enum class Genre(val label: Int, vararg val tags: String) {
    Rock(R.string.genre_rock, "rock"),
    Pop(R.string.genre_pop, "pop"),
    Techno(R.string.genre_techno, "techno"),
    Dance(R.string.genre_dance, "dance"),
    Schlager(R.string.genre_schlager, "schlager"),
    HipHop(R.string.genre_hiphop, "hip hop", "hiphop", "hip-hop"),
    Oldies(R.string.genre_oldies, "oldies"),
    Classical(R.string.genre_classical, "classical", "klassik"),
    Jazz(R.string.genre_jazz, "jazz")
}

class SearchViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private const val TAG = "SearchViewModel"
        private const val TOP_COUNT = 10
        private const val MAX_TAGS = 10
    }

    data class SearchUiState(
        val results: List<DataRadioStation> = emptyList(),
        val favoriteIds: Set<String> = emptySet(),
        val isSearching: Boolean = false,
        val error: String? = null
    )

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private val app = application as AMARadioApp
    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            try {
                app.favouriteManager.stationsFlow.collect { favorites ->
                    try {
                        val ids = favorites.map { it.StationUuid }.toSet()
                        _uiState.update { it.copy(favoriteIds = ids) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        Log.w(TAG, "Failed to update favorite IDs in SearchViewModel", t)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "Favorites flow collection failed", t)
            }
        }
    }

    /** The chosen app language as the station directory names it, e.g. "german". */
    private fun listenerLanguage(): String {
        val code = PreferenceManager.getDefaultSharedPreferences(app).getString("settings_language", "system")
        val locale = if (code == null || code == "system") {
            Resources.getSystem().configuration.locales[0]
        } else {
            Locale.forLanguageTag(code.replace("-r", "-").replace('_', '-'))
        }
        return locale.getDisplayLanguage(Locale.ENGLISH).lowercase(Locale.ROOT)
    }

    /** Broadcasters spell their channels differently: "Sunshine Live", "Sunshine-Live", "SunshineLive". */
    private suspend fun liveNameSearch(query: String): List<DataRadioStation> = withContext(Dispatchers.IO) {
        val words = query.split(Regex("[\\s_-]+")).filter { it.isNotBlank() }
        val spellings = listOf(query, words.joinToString(" "), words.joinToString("-"), words.joinToString(""))
        spellings.distinct().filter { it.length >= 2 }.flatMap { name ->
            val params = mapOf(
                "name" to name, "order" to "clickcount", "reverse" to "true",
                "limit" to "500", "hidebroken" to "true"
            )
            DataRadioStation.DecodeJson(
                Utils.downloadFeedRelative(app.httpClient, app, "json/stations/search", true, params)
            ).orEmpty()
        }
    }

    /** First the ten most played stations in the listener's language, then the rest. */
    private suspend fun genreSearch(genre: Genre, query: String): List<DataRadioStation> = withContext(Dispatchers.IO) {
        // A genre alone lists the own country; together with a name, all countries.
        val country = if (query.isEmpty()) Utils.getCountryCode(app) ?: "DE" else null
        val inLanguage = genreStations(genre, query, null, listenerLanguage())
        val others = genreStations(genre, query, country, null)
        val top = inLanguage.distinctBy { it.Name.trim().lowercase() }.take(TOP_COUNT)
        (top + others).distinctBy { it.StationUuid }
    }

    /** Live from the directory; the stored list only helps out without a connection. */
    private suspend fun genreStations(genre: Genre, query: String, country: String?, language: String?): List<DataRadioStation> {
        val live = genre.tags.mapNotNull { tag ->
            val params = buildMap {
                put("tag", tag)
                if (query.isNotEmpty()) put("name", query)
                if (country != null) put("countrycode", country)
                if (language != null) put("language", language)
                put("order", "clickcount")
                put("reverse", "true")
                put("limit", "100")
                put("hidebroken", "true")
            }
            DataRadioStation.DecodeJson(
                Utils.downloadFeedRelative(app.httpClient, app, "json/stations/search", true, params)
            )
        }
        val found = if (live.isNotEmpty()) live.flatten() else {
            val words = query.split(Regex("\\s+")).filter { it.isNotBlank() }
            val tags = genre.tags.map { it.replace(" ", "").replace("-", "") }.distinct()
            AMARadioDatabase.getDatabase(app).stationDao().searchByGenre(
                tags.first(), tags.last(), country,
                words.getOrNull(0), words.getOrNull(1), words.getOrNull(2), language
            ).map { it.toDataStation() }
        }
        // Stations listing dozens of genres only want to show up everywhere.
        return found
            .filter { query.isNotEmpty() || it.TagsAll.split(',').size <= MAX_TAGS }
            .sortedByDescending { it.ClickCount }
    }

    fun search(query: String, genre: Genre? = null) {
        searchJob?.cancel()

        val cleanedQuery = query.trim()
        if (cleanedQuery.length < 2 && genre == null) {
            _uiState.update { it.copy(results = emptyList(), isSearching = false, error = null) }
            return
        }

        // A tapped genre shows the spinner at once instead of "no results".
        if (genre != null) _uiState.update { it.copy(results = emptyList(), isSearching = true, error = null) }

        searchJob = viewModelScope.launch {
            try {
                delay(300)
                _uiState.update { it.copy(isSearching = true, error = null) }

                val queryWords = cleanedQuery.split(Regex("\\s+")).filter { it.isNotBlank() }

                // Names show the stored list at once and are then completed from the directory, which
                // has newer stations. Genres only ask the directory, like the PC app does.
                val localResults = if (genre != null) emptyList() else withContext(Dispatchers.IO) {
                    val dao = AMARadioDatabase.getDatabase(app).stationDao()
                    if (queryWords.size > 1) {
                        dao.searchStationsMulti(
                            queryWords.getOrNull(0),
                            queryWords.getOrNull(1),
                            queryWords.getOrNull(2)
                        )
                    } else {
                        dao.searchStations(cleanedQuery)
                    }
                }
                val genreResults = genre?.let { genreSearch(it, cleanedQuery) }

                val prioritized = genreResults ?: withContext(Dispatchers.Default) {
                    val decoded = localResults.map { it.toDataStation() }
                    decoded.sortedWith(compareByDescending<DataRadioStation> { station ->
                        SearchUtils.calculateMultiWordScore(station.Name, queryWords)
                    }.thenByDescending { it.ClickCount })
                }

                _uiState.update { it.copy(results = prioritized, isSearching = false) }

                if (genre == null) {
                    val live = liveNameSearch(cleanedQuery)
                    if (live.isNotEmpty()) {
                        val all = withContext(Dispatchers.Default) {
                            (live + prioritized).distinctBy { it.StationUuid }
                                .sortedWith(compareByDescending<DataRadioStation> { station ->
                                    SearchUtils.calculateMultiWordScore(station.Name, queryWords)
                                }.thenByDescending { it.ClickCount })
                        }
                        _uiState.update { it.copy(results = all) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "Offline search failed for query='$cleanedQuery'", t)
                _uiState.update {
                    it.copy(
                        results = emptyList(),
                        isSearching = false,
                        error = t.localizedMessage ?: "Search failed"
                    )
                }
            }
        }
    }

    fun clearResults() {
        searchJob?.cancel()
        _uiState.update { it.copy(results = emptyList(), isSearching = false, error = null) }
    }
}
