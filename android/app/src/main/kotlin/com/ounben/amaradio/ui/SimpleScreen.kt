package com.ounben.amaradio.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.preference.PreferenceManager
import com.ounben.amaradio.AMARadioApp
import com.ounben.amaradio.InMemoryStationQueue
import com.ounben.amaradio.StationSaveManager
import com.ounben.amaradio.R
import com.ounben.amaradio.Utils
import com.ounben.amaradio.local.LocalMusic
import com.ounben.amaradio.players.PlayState
import com.ounben.amaradio.service.PlaybackSource
import com.ounben.amaradio.service.PlayerServiceUtil
import com.ounben.amaradio.station.DataRadioStation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class Page { List, Player }

/** The whole app: stations, favourites, own music, a now playing page and the settings. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimpleScreen() {
    val context = LocalContext.current
    val app = context.applicationContext as AMARadioApp
    val mainViewModel: MainViewModel = viewModel()
    val playerViewModel: PlayerViewModel = viewModel()
    val searchViewModel: SearchViewModel = viewModel()
    val stationsViewModel: StationsViewModel = viewModel(key = "local_stations")

    val mainState by mainViewModel.uiState.collectAsStateWithLifecycle()
    val player by playerViewModel.uiState.collectAsStateWithLifecycle()
    val search by searchViewModel.uiState.collectAsStateWithLifecycle()
    val stations by stationsViewModel.uiState.collectAsStateWithLifecycle()
    val favourites by app.favouriteManager.stationsFlow.collectAsStateWithLifecycle()
    val warning by playerViewModel.warningMessage.collectAsStateWithLifecycle()

    var page by rememberSaveable { mutableStateOf(Page.List) }
    var tab by rememberSaveable { mutableIntStateOf(0) }

    // Keeps each list's scroll position while another tab or page is shown.
    val listStates = rememberSaveableStateHolder()

    LaunchedEffect(warning) {
        warning?.let {
            showAppToast(context, it, Toast.LENGTH_LONG)
            playerViewModel.clearWarning()
        }
    }
    val countryCode = Utils.getCountryCode(context) ?: "DE"
    LaunchedEffect(countryCode) {
        stationsViewModel.loadStations("json/stations/bycountrycodeexact/$countryCode?order=clickcount&reverse=true")
    }

    var genre by rememberSaveable { mutableStateOf<Genre?>(null) }

    // The genre filter stays when the search is closed: it then applies to the station list.
    fun closeSearch() {
        mainViewModel.setSearchActive(false)
        searchViewModel.clearResults()
        genre?.let { searchViewModel.search("", it) }
    }

    LaunchedEffect(Unit) {
        if (genre != null && !mainState.isSearching) searchViewModel.search("", genre)
    }

    fun toggleFavourite(station: DataRadioStation) {
        if (app.favouriteManager.has(station.StationUuid)) app.favouriteManager.remove(station.StationUuid)
        else app.favouriteManager.add(station)
    }

    fun play(station: DataRadioStation) {
        // Files on the phone must not depend on a network connection.
        if (LocalMusic.isLocal(station)) PlayerServiceUtil.play(station) else playerViewModel.play(station)
        page = Page.Player
    }

    var choosingLanguage by rememberSaveable { mutableStateOf(false) }
    if (choosingLanguage) LanguageDialog(viewModel()) { choosingLanguage = false }

    BackHandler(enabled = page != Page.List || mainState.isSearching) {
        when {
            page != Page.List -> page = Page.List
            else -> closeSearch()
        }
    }

    Box(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        when (page) {
            Page.List -> Column(Modifier.fillMaxSize()) {
                TopRow(
                    searching = mainState.isSearching,
                    query = mainState.searchQuery,
                    onQuery = {
                        mainViewModel.setSearchQuery(it)
                        searchViewModel.search(it, genre)
                    },
                    onSearch = {
                        mainViewModel.setSearchActive(true)
                        if (mainState.searchQuery.isNotEmpty()) searchViewModel.search(mainState.searchQuery, genre)
                    },
                    onCloseSearch = ::closeSearch,
                    onLanguage = { choosingLanguage = true }
                )

                if (!mainState.isSearching) {
                    Tabs(
                        titles = listOf(
                            stringResource(R.string.nav_item_stations),
                            stringResource(R.string.nav_item_starred),
                            stringResource(R.string.local_music_title)
                        ),
                        selected = tab,
                        onSelect = { tab = it }
                    )
                }

                if (mainState.isSearching || tab == 0) {
                    GenreChips(genre) {
                        genre = it
                        val query = if (mainState.isSearching) mainState.searchQuery else ""
                        if (it == null && query.isEmpty()) searchViewModel.clearResults()
                        else searchViewModel.search(query, it)
                    }
                }

                Box(Modifier.weight(1f).fillMaxWidth()) {
                    // A new search starts at the top.
                    val listKey = if (mainState.isSearching) "search:${genre}:${mainState.searchQuery}" else "tab:$tab:${genre.takeIf { tab == 0 }}"
                    listStates.SaveableStateProvider(listKey) {
                        when {
                            mainState.isSearching -> Stations(
                                list = search.results,
                                loading = search.isSearching,
                                empty = if (mainState.searchQuery.isEmpty() && genre == null) "" else stringResource(R.string.searchpreference_no_results),
                                playingId = player.currentStation?.StationUuid,
                                favouriteIds = favourites.map { it.StationUuid }.toSet(),
                                onPlay = ::play,
                                onFavourite = ::toggleFavourite
                            )
                            tab == 0 && genre != null -> Stations(
                                list = search.results,
                                loading = search.isSearching,
                                empty = stringResource(R.string.searchpreference_no_results),
                                playingId = player.currentStation?.StationUuid,
                                favouriteIds = favourites.map { it.StationUuid }.toSet(),
                                onPlay = ::play,
                                onFavourite = ::toggleFavourite
                            )
                            tab == 0 -> Stations(
                                list = stations.filteredStations,
                                loading = stations.isLoading,
                                empty = stations.error ?: stringResource(R.string.searchpreference_no_results),
                                playingId = player.currentStation?.StationUuid,
                                favouriteIds = favourites.map { it.StationUuid }.toSet(),
                                onPlay = ::play,
                                onFavourite = ::toggleFavourite,
                                source = PlaybackSource.SOURCE_FILTER,
                                filterId = PlaybackSource.FILTER_ID_LOCAL
                            )
                            tab == 1 -> Stations(
                                list = favourites,
                                loading = false,
                                empty = "Tippe bei einem Sender auf den Stern.",
                                playingId = player.currentStation?.StationUuid,
                                favouriteIds = favourites.map { it.StationUuid }.toSet(),
                                onPlay = ::play,
                                onFavourite = ::toggleFavourite,
                                sharedQueue = app.favouriteManager
                            )
                            else -> LocalMusicScreen(onTrackClick = ::play)
                        }
                    }
                }

                player.currentStation?.let { station ->
                    MiniBar(
                        station = station,
                        playing = player.playState == PlayState.Playing || player.playState == PlayState.PrePlaying,
                        onOpen = { page = Page.Player },
                        onToggle = { if (LocalMusic.isLocal(station) && !PlayerServiceUtil.isPlaying()) PlayerServiceUtil.play(station) else playerViewModel.togglePlayPause() }
                    )
                }
            }

            Page.Player -> {
                val station = player.currentStation
                if (station == null) {
                    page = Page.List
                } else {
                    NowPlaying(
                        station = station,
                        state = player,
                        onBack = { page = Page.List },
                        onToggle = { if (LocalMusic.isLocal(station) && !PlayerServiceUtil.isPlaying()) PlayerServiceUtil.play(station) else playerViewModel.togglePlayPause() },
                        onPrevious = { playerViewModel.skipToPrevious() },
                        onNext = { playerViewModel.skipToNext() },
                        onFavourite = { playerViewModel.toggleFavorite() }
                    )
                }
            }

        }
    }
}

/** Dims bright logos and accents in dark mode so they do not dazzle at night. */
@Composable
private fun Modifier.nightDim(corner: Dp = 0.dp): Modifier {
    val dark = MaterialTheme.colorScheme.onBackground.luminance() > 0.5f
    val clipped = if (corner > 0.dp) clip(RoundedCornerShape(corner)) else this
    return if (!dark) clipped else clipped.drawWithContent {
        drawContent()
        drawRect(Color.Black.copy(alpha = 0.45f))
    }
}

@Composable
private fun RoundIcon(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
        Icon(icon, contentDescription = description)
    }
}

@Composable
private fun TopRow(
    searching: Boolean,
    query: String,
    onQuery: (String) -> Unit,
    onSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onLanguage: () -> Unit
) {
    val context = LocalContext.current
    val dark = MaterialTheme.colorScheme.onBackground.luminance() > 0.5f
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = 64.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (searching) {
            RoundIcon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.accessibility_search_back), onCloseSearch)
            val focus = remember { FocusRequester() }
            LaunchedEffect(Unit) { focus.requestFocus() }
            TextField(
                value = query,
                onValueChange = onQuery,
                placeholder = { Text(stringResource(R.string.searchpreference_search)) },
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent
                ),
                modifier = Modifier.weight(1f).focusRequester(focus)
            )
        } else {
            Wordmark(Modifier.weight(1f).padding(start = 8.dp))
            RoundIcon(Icons.Default.Search, stringResource(R.string.action_search), onSearch)
            RoundIcon(
                if (dark) Icons.Default.LightMode else Icons.Default.DarkMode,
                if (dark) "Helles Design" else "Dunkles Design"
            ) {
                // ActivityMain recreates itself when this preference changes.
                PreferenceManager.getDefaultSharedPreferences(context)
                    .edit().putString("theme_name", if (dark) "light" else "dark").apply()
            }
            RoundIcon(Icons.Default.Language, stringResource(R.string.settings_language), onLanguage)
        }
    }
}

/** The RadiOtter logo, in the variant that fits the theme. */
@Composable
private fun Wordmark(modifier: Modifier) {
    val dark = MaterialTheme.colorScheme.onBackground.luminance() > 0.5f
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        Image(
            painterResource(if (dark) R.drawable.radiotter_logo_dark else R.drawable.radiotter_logo_light),
            contentDescription = stringResource(R.string.app_name),
            // Dimmed in the dark, so it does not dazzle at night.
            alpha = if (dark) 0.75f else 1f,
            modifier = Modifier.height(32.dp)
        )
    }
}

/** One genre at a time; tapping the chosen one again removes the filter. */
@Composable
private fun GenreChips(selected: Genre?, onSelect: (Genre?) -> Unit) {
    val focus = LocalFocusManager.current
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Genre.entries.forEach { entry ->
            val chosen = entry == selected
            Text(
                stringResource(entry.label),
                color = if (chosen) Color.White else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .glass(RoundedCornerShape(20.dp))
                    .clip(RoundedCornerShape(20.dp))
                    .then(if (chosen) Modifier.nightDim().background(AccentBrush) else Modifier)
                    .clickable {
                        // The keyboard would cover the results.
                        focus.clearFocus()
                        onSelect(if (chosen) null else entry)
                    }
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun Tabs(titles: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)
            .glass(RoundedCornerShape(26.dp)).padding(4.dp)
    ) {
        titles.forEachIndexed { index, title ->
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(22.dp))
                    .then(if (index == selected) Modifier.nightDim().background(AccentBrush) else Modifier)
                    .clickable { onSelect(index) }
            ) {
                Text(
                    title,
                    maxLines = 1,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (index == selected) Color.White else MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun Stations(
    list: List<DataRadioStation>,
    loading: Boolean,
    empty: String,
    playingId: String?,
    favouriteIds: Set<String>,
    onPlay: (DataRadioStation) -> Unit,
    onFavourite: (DataRadioStation) -> Unit,
    sharedQueue: StationSaveManager? = null,
    source: String? = null,
    filterId: String? = null
) {
    val context = LocalContext.current
    // Previous/next on the player follow the list the station was picked from.
    val queue = sharedQueue ?: remember(list) {
        InMemoryStationQueue(context, list, source = source, filterId = filterId)
    }
    if (list.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
            if (loading) CircularProgressIndicator() else Text(empty, textAlign = TextAlign.Center)
        }
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
        items(list, key = { it.StationUuid }) { station ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    .glass(RoundedCornerShape(20.dp), highlighted = station.StationUuid == playingId)
                    .clickable {
                        station.queue = queue
                        onPlay(station)
                    }
                    .padding(10.dp)
            ) {
                StationIcon(station.Name, station.StationUuid, station.IconUrl, Modifier.size(52.dp).nightDim(14.dp), 14.dp)
                Text(
                    station.Name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 14.dp)
                )
                val favourite = station.StationUuid in favouriteIds
                RoundIcon(
                    if (favourite) Icons.Default.Star else Icons.Default.StarBorder,
                    stringResource(if (favourite) R.string.action_starred_remove else R.string.action_starred_add)
                ) { onFavourite(station) }
            }
        }
    }
}

@Composable
private fun Cover(station: DataRadioStation, size: Dp, corner: Dp) {
    val context = LocalContext.current
    if (!LocalMusic.isLocal(station)) {
        StationIcon(station.Name, station.StationUuid, station.IconUrl, Modifier.size(size).nightDim(corner), corner)
        return
    }
    val art by produceState<android.graphics.Bitmap?>(null, station.StationUuid) {
        value = null
        value = withContext(Dispatchers.IO) { LocalMusic.artwork(context, station.StationUuid, 800) }
    }
    val bitmap = art
    if (bitmap != null) {
        Image(
            bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).nightDim(corner)
        )
    } else {
        Box(Modifier.size(size).nightDim(corner).background(AccentBrush), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(size / 2))
        }
    }
}

@Composable
private fun PlayButton(playing: Boolean, size: Dp, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(size).clip(CircleShape).nightDim().background(AccentBrush).clickable(onClick = onClick)
    ) {
        Icon(
            if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
            contentDescription = stringResource(if (playing) R.string.detail_pause else R.string.detail_play),
            tint = Color.White,
            modifier = Modifier.size(size * 0.55f)
        )
    }
}

@Composable
private fun MiniBar(station: DataRadioStation, playing: Boolean, onOpen: () -> Unit, onToggle: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(12.dp).glass(RoundedCornerShape(30.dp))
            .clickable(onClick = onOpen).padding(10.dp)
    ) {
        Cover(station, 44.dp, 22.dp)
        Text(
            station.Name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 14.dp)
        )
        PlayButton(playing, 48.dp, onToggle)
    }
}

@Composable
private fun NowPlaying(
    station: DataRadioStation,
    state: PlayerViewModel.PlayerUiState,
    onBack: () -> Unit,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onFavourite: () -> Unit
) {
    val local = LocalMusic.isLocal(station)
    val playing = state.playState == PlayState.Playing || state.playState == PlayState.PrePlaying
    val subtitle = if (local) {
        LocalMusic.artist(station.StationUuid)
    } else {
        val live = state.liveInfo
        if (live.artist.isNotBlank() && live.track.isNotBlank()) "${live.artist} – ${live.track}" else live.title
    }

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 8.dp)) {
        // Fits small and landscape screens as well.
        val cover = minOf(maxWidth - 32.dp, maxHeight * 0.45f)
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                RoundIcon(Icons.Default.KeyboardArrowDown, stringResource(R.string.accessibility_close), onBack)
                if (!local) {
                    RoundIcon(
                        if (state.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                        stringResource(if (state.isFavorite) R.string.action_starred_remove else R.string.action_starred_add),
                        onFavourite
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.glass(RoundedCornerShape(36.dp)).padding(16.dp)) {
                Cover(station, cover, 24.dp)
            }
            Spacer(Modifier.height(28.dp))
            Text(
                station.Name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                state.errorMessageResId?.let { stringResource(it) } ?: subtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp)
            )
            Spacer(Modifier.weight(1f))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(32.dp),
                modifier = Modifier.padding(bottom = 24.dp)
            ) {
                IconButton(onClick = onPrevious, modifier = Modifier.size(64.dp)) {
                    Icon(Icons.Default.SkipPrevious, stringResource(R.string.description_btn_skip_to_previous), Modifier.size(42.dp))
                }
                PlayButton(playing, 88.dp, onToggle)
                IconButton(onClick = onNext, modifier = Modifier.size(64.dp)) {
                    Icon(Icons.Default.SkipNext, stringResource(R.string.description_btn_skip_to_next), Modifier.size(42.dp))
                }
            }
        }
    }
}
