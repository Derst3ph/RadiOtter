package com.ounben.amaradio.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ListItemDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.Button
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ounben.amaradio.R
import com.ounben.amaradio.local.LocalMusic
import com.ounben.amaradio.station.DataRadioStation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun LocalMusicScreen(onTrackClick: (DataRadioStation) -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(LocalMusic.hasPermission(context)) }
    var tracks by remember { mutableStateOf<List<DataRadioStation>?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
    }

    LaunchedEffect(granted) {
        if (granted) tracks = withContext(Dispatchers.IO) { LocalMusic.load(context) }
    }

    val list = tracks
    when {
        !granted -> Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(stringResource(R.string.local_music_permission), textAlign = TextAlign.Center)
            Button(
                onClick = { launcher.launch(LocalMusic.permission) },
                modifier = Modifier.padding(top = 16.dp)
            ) {
                Text(stringResource(R.string.local_music_allow))
            }
        }
        list != null && list.isEmpty() -> Text(
            stringResource(R.string.local_music_empty),
            modifier = Modifier.padding(24.dp)
        )
        list != null -> LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(list, key = { it.StationUuid }) { track ->
                ListItem(
                    headlineContent = { Text(track.Name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = LocalMusic.artist(track.StationUuid).takeIf { it.isNotBlank() }
                        ?.let { artist -> { Text(artist, maxLines = 1) } },
                    modifier = Modifier
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .glass(RoundedCornerShape(20.dp))
                        .clickable { onTrackClick(track) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent)
                )
            }
        }
    }
}
