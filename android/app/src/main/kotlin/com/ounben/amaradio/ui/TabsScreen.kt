package com.ounben.amaradio.ui

import androidx.compose.ui.draw.clip
import android.content.Context
import android.telephony.TelephonyManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ounben.amaradio.AMARadioApp
import com.ounben.amaradio.R
import com.ounben.amaradio.Utils
import com.ounben.amaradio.service.PlayerServiceUtil
import com.ounben.amaradio.station.DataRadioStation
import kotlinx.coroutines.launch
import java.util.Locale

private sealed class MainTab {
    object Local : MainTab()
    object Music : MainTab()
    data class Filter(val index: Int, val id: String, val label: String) : MainTab()
}

@Composable
fun TabsScreen(
    initialTab: Int = 0,
    onStationClick: (DataRadioStation) -> Unit,
    onCategoryClick: (String) -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as AMARadioApp
    val countryCode = Utils.getCountryCode(context) ?: "DE"
    val filterViewModel: FilterViewModel = viewModel()
    val filterState by filterViewModel.uiState.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()

    // Build Dynamic Tab List (Guaranteed non-empty: at least Local tab exists)
    val tabs = remember(countryCode, filterState.tabs) {
        mutableListOf<MainTab>().apply {
            add(MainTab.Local)
            filterState.tabs.forEachIndexed { index, tab ->
                add(MainTab.Filter(index, tab.id, tab.label))
            }
            add(MainTab.Music)
        }
    }

    val pagerState = rememberPagerState(
        initialPage = if (tabs.isEmpty()) 0 else initialTab.coerceIn(0, tabs.size - 1),
        pageCount = { tabs.size }
    )

    // Sync Pager -> ViewModel
    LaunchedEffect(pagerState.currentPage, tabs) {
        val currentTab = tabs.getOrNull(pagerState.currentPage)
        if (currentTab is MainTab.Filter) {
            filterViewModel.selectTab(currentTab.index)
        }
    }

    // Auto-scroll to new tab when added
    var lastTabCount by remember { mutableIntStateOf(tabs.size) }
    LaunchedEffect(tabs.size) {
        if (tabs.size > lastTabCount) {
            pagerState.animateScrollToPage(tabs.size - 2)
        }
        lastTabCount = tabs.size
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .height(48.dp)
                .glass(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (tabs.isNotEmpty()) {
                val safeSelectedIndex = remember(pagerState.currentPage, tabs.size) {
                    pagerState.currentPage.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
                }

                SecondaryScrollableTabRow(
                    selectedTabIndex = safeSelectedIndex,
                    modifier = Modifier.weight(1f).height(48.dp),
                    edgePadding = 4.dp,
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                    indicator = {},
                    divider = {}
                ) {
                    tabs.forEachIndexed { index, tab ->
                        Tab(
                            selected = pagerState.currentPage == index,
                            selectedContentColor = Color.White,
                            unselectedContentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .padding(vertical = 5.dp)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(19.dp))
                                .then(if (pagerState.currentPage == index) Modifier.background(AccentBrush) else Modifier),
                            onClick = {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(index)
                                }
                            },
                            text = { 
                                val manualCountry = try {
                                    val sp = androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
                                    sp.getString("settings_manual_country_code", "SYSTEM") ?: "SYSTEM"
                                } catch (_: Throwable) {
                                    "SYSTEM"
                                }
                                val title = when (tab) {
                                    is MainTab.Local -> {
                                        if (manualCountry.isNotEmpty() && manualCountry != "SYSTEM") {
                                            val flag = com.ounben.amaradio.utils.EmojiUtils.getFlagEmoji(manualCountry.uppercase(Locale.ROOT)) ?: ""
                                            if (flag.isNotEmpty()) "$flag ${manualCountry.uppercase(Locale.ROOT)}" else manualCountry.uppercase(Locale.ROOT)
                                        } else {
                                            stringResource(R.string.action_local)
                                        }
                                    }
                                    is MainTab.Filter -> tab.label.ifBlank { "..." }
                                    is MainTab.Music -> stringResource(R.string.local_music_title)
                                }
                                
                                Text(
                                    text = title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            if (filterState.tabs.size < 5) {
                IconButton(
                    onClick = { filterViewModel.addTab() },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.accessibility_add_filter),
                        tint = AmaradioAmber
                    )
                }
            }
        }

        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            beyondViewportPageCount = 0,
            verticalAlignment = Alignment.Top,
            key = { index -> 
                val tab = tabs.getOrNull(index)
                when (tab) {
                    is MainTab.Local -> "local"
                    is MainTab.Filter -> "filter_${tab.id}"
                    is MainTab.Music -> "music"
                    null -> "empty_$index"
                }
            }
        ) { pageIndex ->
            if (pageIndex >= tabs.size) return@HorizontalPager

            CompositionLocalProvider(LocalScrollNavigationActive provides (pagerState.currentPage == pageIndex)) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    when (val tab = tabs[pageIndex]) {
                        is MainTab.Music -> {
                            LocalMusicScreen(onTrackClick = { PlayerServiceUtil.play(it) })
                        }
                        is MainTab.Local -> {
                            val stationsViewModel: StationsViewModel = viewModel(key = "local_stations")
                            StationsScreen(
                                viewModel = stationsViewModel,
                                url = "json/stations/bycountrycodeexact/$countryCode?order=clickcount&reverse=true",
                                onStationClick = onStationClick,
                                onFavoriteClick = { station ->
                                    if (app.favouriteManager.has(station.StationUuid)) app.favouriteManager.remove(station.StationUuid)
                                    else app.favouriteManager.add(station)
                                },
                                queueSource = com.ounben.amaradio.service.PlaybackSource.SOURCE_FILTER,
                                queueFilterId = com.ounben.amaradio.service.PlaybackSource.FILTER_ID_LOCAL
                            )
                        }
                        is MainTab.Filter -> {
                            FilterScreen(
                                viewModel = filterViewModel,
                                tabIndex = tab.index,
                                onStationClick = onStationClick,
                                onFavoriteClick = { station ->
                                    if (app.favouriteManager.has(station.StationUuid)) app.favouriteManager.remove(station.StationUuid)
                                    else app.favouriteManager.add(station)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
