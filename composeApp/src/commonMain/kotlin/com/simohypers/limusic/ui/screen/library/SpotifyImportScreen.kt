package com.simohypers.limusic.ui.screen.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.simohypers.limusic.data.spotify.ListKind
import com.simohypers.limusic.data.spotify.ListPreview
import com.simohypers.limusic.data.spotify.Phase
import com.simohypers.limusic.data.spotify.Pick
import com.simohypers.limusic.data.spotify.ReviewRow
import com.simohypers.limusic.data.spotify.Snapshot
import com.simohypers.limusic.data.spotify.SpotifyImport
import com.simohypers.limusic.data.spotify.SpotifyReader
import com.simohypers.limusic.data.spotify.Tier
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.expect.copyToClipboard
import com.simohypers.limusic.expect.openUrl
import com.simohypers.limusic.expect.ui.filePickerResult
import com.simohypers.limusic.ui.component.Chip
import com.simohypers.limusic.ui.component.LimusicLoader
import com.simohypers.limusic.ui.component.RippleIconButton
import com.simohypers.limusic.ui.component.SettingSheet
import com.simohypers.limusic.ui.component.WhereOption
import com.simohypers.limusic.ui.icon.ArrowBackIosNew
import com.simohypers.limusic.ui.icon.Cloud
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.icon.Smartphone
import com.simohypers.limusic.ui.navigation.destination.list.LocalPlaylistDestination
import com.simohypers.limusic.ui.navigation.destination.list.PlaylistDestination
import com.simohypers.limusic.ui.theme.rounded
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.SharedViewModel
import com.simohypers.limusic.viewModel.SpotifyImportViewModel
import kotlinx.coroutines.launch
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.new_playlist_where_device
import limusic.composeapp.generated.resources.new_playlist_where_device_desc
import limusic.composeapp.generated.resources.new_playlist_where_youtube
import limusic.composeapp.generated.resources.new_playlist_where_youtube_desc
import limusic.composeapp.generated.resources.playlist_name
import limusic.composeapp.generated.resources.spotify_import_by
import limusic.composeapp.generated.resources.spotify_import_cancelled_title
import limusic.composeapp.generated.resources.spotify_import_choose_file
import limusic.composeapp.generated.resources.spotify_import_continue
import limusic.composeapp.generated.resources.spotify_import_copied
import limusic.composeapp.generated.resources.spotify_import_copy_missing
import limusic.composeapp.generated.resources.spotify_import_create
import limusic.composeapp.generated.resources.spotify_import_create_many
import limusic.composeapp.generated.resources.spotify_import_creating_progress
import limusic.composeapp.generated.resources.spotify_import_creating_title
import limusic.composeapp.generated.resources.spotify_import_data_desc
import limusic.composeapp.generated.resources.spotify_import_data_title
import limusic.composeapp.generated.resources.spotify_import_desc
import limusic.composeapp.generated.resources.spotify_import_device_only
import limusic.composeapp.generated.resources.spotify_import_done
import limusic.composeapp.generated.resources.spotify_import_done_title
import limusic.composeapp.generated.resources.spotify_import_error_busy
import limusic.composeapp.generated.resources.spotify_import_error_cooldown
import limusic.composeapp.generated.resources.spotify_import_error_csv_columns
import limusic.composeapp.generated.resources.spotify_import_error_empty
import limusic.composeapp.generated.resources.spotify_import_error_gone
import limusic.composeapp.generated.resources.spotify_import_error_not_a_list
import limusic.composeapp.generated.resources.spotify_import_error_not_found
import limusic.composeapp.generated.resources.spotify_import_error_not_spotify
import limusic.composeapp.generated.resources.spotify_import_error_private
import limusic.composeapp.generated.resources.spotify_import_error_signed_out
import limusic.composeapp.generated.resources.spotify_import_error_spotify_changed
import limusic.composeapp.generated.resources.spotify_import_error_unreadable
import limusic.composeapp.generated.resources.spotify_import_eta
import limusic.composeapp.generated.resources.spotify_import_failed_hint
import limusic.composeapp.generated.resources.spotify_import_failed_title
import limusic.composeapp.generated.resources.spotify_import_keep_browsing_hint
import limusic.composeapp.generated.resources.spotify_import_keep_updated
import limusic.composeapp.generated.resources.spotify_import_keep_updated_desc
import limusic.composeapp.generated.resources.spotify_import_left_out
import limusic.composeapp.generated.resources.spotify_import_liked_songs
import limusic.composeapp.generated.resources.spotify_import_liked_songs_playlist
import limusic.composeapp.generated.resources.spotify_import_link_desc
import limusic.composeapp.generated.resources.spotify_import_link_hint
import limusic.composeapp.generated.resources.spotify_import_link_title
import limusic.composeapp.generated.resources.spotify_import_many_lists
import limusic.composeapp.generated.resources.spotify_import_matched
import limusic.composeapp.generated.resources.spotify_import_matching_title
import limusic.composeapp.generated.resources.spotify_import_no_candidates
import limusic.composeapp.generated.resources.spotify_import_not_found
import limusic.composeapp.generated.resources.spotify_import_not_on_ytm
import limusic.composeapp.generated.resources.spotify_import_nothing_here
import limusic.composeapp.generated.resources.spotify_import_open
import limusic.composeapp.generated.resources.spotify_import_pace_hint
import limusic.composeapp.generated.resources.spotify_import_paste_link_hint
import limusic.composeapp.generated.resources.spotify_import_progress
import limusic.composeapp.generated.resources.spotify_import_request_data
import limusic.composeapp.generated.resources.spotify_import_result_missing
import limusic.composeapp.generated.resources.spotify_import_review_desc
import limusic.composeapp.generated.resources.spotify_import_review_title
import limusic.composeapp.generated.resources.spotify_import_search_ytm
import limusic.composeapp.generated.resources.spotify_import_select_all
import limusic.composeapp.generated.resources.spotify_import_select_none
import limusic.composeapp.generated.resources.spotify_import_skip
import limusic.composeapp.generated.resources.spotify_import_songs_count
import limusic.composeapp.generated.resources.spotify_import_start
import limusic.composeapp.generated.resources.spotify_import_start_over
import limusic.composeapp.generated.resources.spotify_import_stop
import limusic.composeapp.generated.resources.spotify_import_tab_check
import limusic.composeapp.generated.resources.spotify_import_tab_matched
import limusic.composeapp.generated.resources.spotify_import_tab_missing
import limusic.composeapp.generated.resources.spotify_import_title
import limusic.composeapp.generated.resources.spotify_import_to_check
import limusic.composeapp.generated.resources.spotify_import_truncated
import limusic.composeapp.generated.resources.spotify_import_try_again
import limusic.composeapp.generated.resources.spotify_import_keep_updated_short
import limusic.composeapp.generated.resources.spotify_import_update
import limusic.composeapp.generated.resources.spotify_import_update_done
import limusic.composeapp.generated.resources.spotify_import_update_none
import limusic.composeapp.generated.resources.spotify_import_waiting
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** A unix second as the local clock time, for "carries on at" and "paused until". */
internal fun clockTime(unix: Long): String =
    Instant.ofEpochSecond(unix).atZone(ZoneId.systemDefault()).toLocalTime().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

/** An import error code as a string resource and its argument; null for a message that isn't a code. */
internal fun spotifyErrorRes(code: String): Pair<StringResource, String?>? =
    when {
        code.startsWith("cooldown:") -> Res.string.spotify_import_error_cooldown to clockTime(code.substringAfter(':').toLongOrNull() ?: 0)
        code == "not_spotify" -> Res.string.spotify_import_error_not_spotify to null
        code == "private" -> Res.string.spotify_import_error_private to null
        code == "not_a_list" -> Res.string.spotify_import_error_not_a_list to null
        code == "empty" -> Res.string.spotify_import_error_empty to null
        code == "unreadable" -> Res.string.spotify_import_error_unreadable to null
        code == "csv_columns" -> Res.string.spotify_import_error_csv_columns to null
        code == "spotify_changed" -> Res.string.spotify_import_error_spotify_changed to null
        code == "busy" -> Res.string.spotify_import_error_busy to null
        code == "gone" -> Res.string.spotify_import_error_gone to null
        code == "not_found" -> Res.string.spotify_import_error_not_found to null
        code == "signed_out" -> Res.string.spotify_import_error_signed_out to null
        else -> null
    }

/** An import error code in words; anything that isn't a code goes through as it came. */
@Composable
internal fun spotifyErrorText(code: String): String {
    val (res, arg) = spotifyErrorRes(code) ?: return code
    return if (arg != null) stringResource(res, arg) else stringResource(res)
}

@Composable
private fun listName(
    kind: ListKind,
    name: String,
) = if (kind == ListKind.LIKED) stringResource(Res.string.spotify_import_liked_songs) else name

@Composable
fun SpotifyImportScreen(
    innerPadding: PaddingValues,
    navController: NavController,
    link: String?,
    viewModel: SpotifyImportViewModel = koinViewModel(),
) {
    val snap by viewModel.state.collectAsStateWithLifecycle()
    val preview by viewModel.preview.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()

    LaunchedEffect(link) { if (!link.isNullOrBlank()) viewModel.openLink(link) }
    LaunchedEffect(snap?.phase) { if (snap?.phase == Phase.REVIEW) viewModel.refreshRows() }

    // A finished update from a playlist's page isn't this screen's business.
    val job = snap?.takeIf { it.update == null || it.running }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).height(64.dp).padding(horizontal = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RippleIconButton(LimusicIcons.ArrowBackIosNew, Modifier.size(32.dp), true, MaterialTheme.colorScheme.onSurface) {
                navController.navigateUp()
            }
            Text(
                stringResource(Res.string.spotify_import_title),
                style = typo().titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
        }
        Box(Modifier.weight(1f).padding(bottom = innerPadding.calculateBottomPadding())) {
            when {
                job != null -> JobView(job, viewModel, navController, error)
                preview != null -> PreviewView(preview!!, busy, error, viewModel)
                else -> SourceView(link, busy, error, viewModel)
            }
        }
    }
}

@Composable
private fun Hint(text: String) = Text(text, style = typo().bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun ErrorLine(code: String?) {
    if (code != null) Text(spotifyErrorText(code), style = typo().bodySmall, color = MaterialTheme.colorScheme.error)
}

@Composable
private fun SourceView(
    link: String?,
    busy: Boolean,
    error: String?,
    viewModel: SpotifyImportViewModel,
) {
    // The link itself, not the sentence the Spotify app's share wraps it in.
    var text by remember {
        mutableStateOf(link?.let { SpotifyReader.parseLink(it) }?.let { (kind, id) -> SpotifyReader.shareUrl(kind, id) }.orEmpty())
    }
    val picker = filePickerResult { uri -> if (uri != null) viewModel.readFile(uri) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Hint(stringResource(Res.string.spotify_import_desc)) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.spotify_import_link_title), style = typo().titleSmall, color = MaterialTheme.colorScheme.onBackground)
                Hint(stringResource(Res.string.spotify_import_link_desc))
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        viewModel.clearError()
                    },
                    label = { Text(stringResource(Res.string.spotify_import_link_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ErrorLine(error)
                Button(onClick = { viewModel.readLink(text) }, enabled = text.isNotBlank() && !busy, modifier = Modifier.fillMaxWidth()) {
                    if (busy) LimusicLoader(Modifier.size(20.dp)) else Text(stringResource(Res.string.spotify_import_continue))
                }
            }
        }
        item {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.spotify_import_data_title), style = typo().titleSmall, color = MaterialTheme.colorScheme.onBackground)
                Hint(stringResource(Res.string.spotify_import_data_desc))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { openUrl("https://www.spotify.com/account/privacy/") }) {
                        Text(stringResource(Res.string.spotify_import_request_data))
                    }
                    Button(onClick = { picker.launch() }, enabled = !busy) { Text(stringResource(Res.string.spotify_import_choose_file)) }
                }
            }
        }
    }
}

@Composable
private fun Cover(
    url: String?,
    size: Int = 48,
) {
    Box(Modifier.size(size.dp).clip(rounded(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (url != null && url.isNotEmpty()) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun PreviewView(
    lists: List<ListPreview>,
    busy: Boolean,
    error: String?,
    viewModel: SpotifyImportViewModel,
) {
    val picked = remember(lists) { mutableStateListOf<Int>().apply { addAll(lists.indices) } }
    val songs = picked.sumOf { lists[it].count }
    Column(Modifier.fillMaxSize()) {
        if (lists.size > 1) {
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    picked.clear()
                    picked.addAll(lists.indices)
                }) { Text(stringResource(Res.string.spotify_import_select_all)) }
                TextButton(onClick = { picked.clear() }) { Text(stringResource(Res.string.spotify_import_select_none)) }
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
            itemsIndexed(lists) { i, l ->
                Row(
                    Modifier.fillMaxWidth().clickable { if (i in picked) picked.remove(i) else picked.add(i) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (lists.size > 1) Checkbox(checked = i in picked, onCheckedChange = { if (it) picked.add(i) else picked.remove(i) })
                    Cover(l.cover)
                    Column(Modifier.weight(1f)) {
                        Text(listName(l.kind, l.name), style = typo().bodyMedium, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val sub =
                            listOfNotNull(
                                l.owner?.let { stringResource(Res.string.spotify_import_by, it) },
                                stringResource(Res.string.spotify_import_songs_count, l.count),
                            ).joinToString(" · ")
                        Hint(sub)
                        if (l.truncated) Hint(stringResource(Res.string.spotify_import_truncated))
                    }
                }
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ErrorLine(error)
            Hint(stringResource(Res.string.spotify_import_pace_hint))
            Button(onClick = { viewModel.start(picked.sorted()) }, enabled = picked.isNotEmpty() && !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.spotify_import_start, songs))
            }
            TextButton(onClick = viewModel::startOver, modifier = Modifier.fillMaxWidth()) { Text(stringResource(Res.string.spotify_import_start_over)) }
        }
    }
}

@Composable
private fun JobView(
    s: Snapshot,
    viewModel: SpotifyImportViewModel,
    navController: NavController,
    error: String?,
) {
    when (s.phase) {
        Phase.MATCHING -> MatchingView(s, viewModel)
        Phase.REVIEW -> ReviewView(s, viewModel, error)
        Phase.CREATING ->
            Centered {
                Text(stringResource(Res.string.spotify_import_creating_title), style = typo().titleMedium, color = MaterialTheme.colorScheme.onBackground)
                if (s.update == null) Hint(stringResource(Res.string.spotify_import_creating_progress, s.step.first, s.step.second))
                LinearProgressIndicator(
                    progress = { if (s.step.second == 0) 0f else s.step.first.toFloat() / s.step.second },
                    modifier = Modifier.fillMaxWidth(),
                )
                Hint(stringResource(Res.string.spotify_import_keep_browsing_hint))
            }
        Phase.DONE -> DoneView(s, viewModel, navController)
        Phase.FAILED ->
            Centered {
                Text(stringResource(Res.string.spotify_import_failed_title), style = typo().titleMedium, color = MaterialTheme.colorScheme.onBackground)
                s.message?.let { Text(spotifyErrorText(it), style = typo().bodyMedium, color = MaterialTheme.colorScheme.error) }
                Hint(stringResource(Res.string.spotify_import_failed_hint))
                if (s.update == null) Button(onClick = viewModel::tryAgain, modifier = Modifier.fillMaxWidth()) { Text(stringResource(Res.string.spotify_import_try_again)) }
                TextButton(onClick = viewModel::startOver, modifier = Modifier.fillMaxWidth()) { Text(stringResource(Res.string.spotify_import_start_over)) }
            }
        Phase.CANCELLED ->
            Centered {
                Text(stringResource(Res.string.spotify_import_cancelled_title), style = typo().titleMedium, color = MaterialTheme.colorScheme.onBackground)
                Hint(stringResource(Res.string.spotify_import_failed_hint))
                Button(onClick = viewModel::startOver, modifier = Modifier.fillMaxWidth()) { Text(stringResource(Res.string.spotify_import_start_over)) }
            }
    }
    if (s.phase != Phase.REVIEW && error != null && s.phase != Phase.FAILED) {
        Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.BottomCenter) { ErrorLine(error) }
    }
}

@Composable
private fun Centered(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

@Composable
private fun MatchingView(
    s: Snapshot,
    viewModel: SpotifyImportViewModel,
) {
    // The ETA from this screen's own measurement: cached rows land at once, so the pace is only
    // known once searches have run for a while.
    val start = remember(s.gen) { mutableStateOf<Pair<Long, Int>?>(null) }
    LaunchedEffect(s.gen, s.done) {
        if (start.value == null && s.done > 0) start.value = System.currentTimeMillis() to s.done
    }
    val eta =
        start.value?.let { (t0, d0) ->
            val did = s.done - d0
            if (did < 5) null else ((System.currentTimeMillis() - t0) / did * (s.total - s.done) / 60_000).toInt() + 1
        }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(stringResource(Res.string.spotify_import_matching_title), style = typo().titleMedium, color = MaterialTheme.colorScheme.onBackground)
        }
        item {
            LinearProgressIndicator(progress = { if (s.total == 0) 0f else s.done.toFloat() / s.total }, modifier = Modifier.fillMaxWidth())
        }
        item {
            Hint(
                listOfNotNull(
                    stringResource(Res.string.spotify_import_progress, s.done, s.total),
                    eta?.let { stringResource(Res.string.spotify_import_eta, it) },
                ).joinToString(" · "),
            )
        }
        item {
            Hint(
                listOf(
                    stringResource(Res.string.spotify_import_matched, s.matched),
                    stringResource(Res.string.spotify_import_to_check, s.check),
                    stringResource(Res.string.spotify_import_not_found, s.missing),
                ).joinToString(" · "),
            )
        }
        s.waitingUntil?.let { item { Hint(stringResource(Res.string.spotify_import_waiting, clockTime(it))) } }
        items(s.recent) { r ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Cover(r.thumbnail, 40)
                Column(Modifier.weight(1f)) {
                    Text(r.title, style = typo().bodyMedium, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Hint(r.artists)
                }
            }
        }
        if (!s.auto) {
            item { Hint(stringResource(Res.string.spotify_import_keep_browsing_hint)) }
            item { Hint(stringResource(Res.string.spotify_import_pace_hint)) }
            item { OutlinedButton(onClick = viewModel::stop, modifier = Modifier.fillMaxWidth()) { Text(stringResource(Res.string.spotify_import_stop)) } }
        }
    }
}

@Composable
private fun ReviewView(
    s: Snapshot,
    viewModel: SpotifyImportViewModel,
    error: String?,
) {
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    val sharedViewModel: SharedViewModel = koinInject()
    val loggedIn by sharedViewModel.getYouTubeLoggedIn().collectAsStateWithLifecycle(initialValue = DataStoreManager.FALSE)
    val signedIn = loggedIn == DataStoreManager.TRUE
    var tab by remember { mutableStateOf(if (s.check > 0) Tier.CHECK else if (s.missing > 0) Tier.MISSING else Tier.MATCHED) }
    var editing by remember { mutableStateOf<ReviewRow?>(null) }
    var onYouTube by remember(signedIn) { mutableStateOf(signedIn) }
    var auto by remember { mutableStateOf(false) }
    val single = s.lists.size == 1
    val firstName = s.lists.firstOrNull()?.let { if (it.kind == ListKind.LIKED) stringResource(Res.string.spotify_import_liked_songs_playlist) else it.name }.orEmpty()
    var name by remember(s.gen) { mutableStateOf(firstName) }
    val likedIndex = s.lists.indexOfFirst { it.kind == ListKind.LIKED }
    val likedName = stringResource(Res.string.spotify_import_liked_songs_playlist)

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(stringResource(Res.string.spotify_import_review_title), style = typo().titleMedium, color = MaterialTheme.colorScheme.onBackground)
            Hint(stringResource(Res.string.spotify_import_review_desc, s.matched + s.check, s.total))
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip(isSelected = tab == Tier.CHECK, text = stringResource(Res.string.spotify_import_tab_check, s.check)) { tab = Tier.CHECK }
                Chip(isSelected = tab == Tier.MISSING, text = stringResource(Res.string.spotify_import_tab_missing, s.missing)) { tab = Tier.MISSING }
                Chip(isSelected = tab == Tier.MATCHED, text = stringResource(Res.string.spotify_import_tab_matched, s.matched)) { tab = Tier.MATCHED }
            }
        }
        val shown = rows[tab].orEmpty()
        if (shown.isEmpty()) item { Hint(stringResource(Res.string.spotify_import_nothing_here)) }
        items(shown, key = { it.key }) { r -> ReviewItem(r) { editing = r } }
        item {
            Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (single) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(Res.string.playlist_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Hint(stringResource(Res.string.spotify_import_many_lists, s.lists.size))
                }
                if (signedIn) {
                    val colors = com.simohypers.limusic.ui.component.rememberSurfaceDarkColors()
                    WhereOption(
                        icon = LimusicIcons.Cloud,
                        title = stringResource(Res.string.new_playlist_where_youtube),
                        description = stringResource(Res.string.new_playlist_where_youtube_desc),
                        selected = onYouTube,
                        colors = colors,
                    ) { onYouTube = true }
                    WhereOption(
                        icon = LimusicIcons.Smartphone,
                        title = stringResource(Res.string.new_playlist_where_device),
                        description = stringResource(Res.string.new_playlist_where_device_desc),
                        selected = !onYouTube,
                        colors = colors,
                    ) { onYouTube = false }
                } else {
                    Hint(stringResource(Res.string.spotify_import_device_only))
                }
                if (s.lists.any { it.linked }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(Res.string.spotify_import_keep_updated), style = typo().bodyMedium, color = MaterialTheme.colorScheme.onBackground)
                            Hint(stringResource(Res.string.spotify_import_keep_updated_desc))
                        }
                        Switch(checked = auto, onCheckedChange = { auto = it })
                    }
                }
                ErrorLine(error)
                Button(
                    onClick = {
                        val names = HashMap<Int, String>()
                        if (single) names[0] = name else if (likedIndex >= 0) names[likedIndex] = likedName
                        viewModel.create(names, local = !onYouTube, auto = auto)
                    },
                    enabled = !single || name.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (single) stringResource(Res.string.spotify_import_create) else stringResource(Res.string.spotify_import_create_many, s.lists.size))
                }
                TextButton(onClick = viewModel::startOver, modifier = Modifier.fillMaxWidth()) { Text(stringResource(Res.string.spotify_import_start_over)) }
            }
        }
    }
    editing?.let { r -> PickSheet(r, viewModel) { editing = null } }
}

@Composable
private fun ReviewItem(
    r: ReviewRow,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(rounded(8.dp)).clickable(onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Cover(r.pick?.thumbnail, 44)
        Column(Modifier.weight(1f)) {
            Text(r.title, style = typo().bodyMedium, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Hint(r.artists)
            val pick = r.pick
            Text(
                when {
                    pick != null -> "→ ${pick.title} · ${pick.artistLine}"
                    r.tier == Tier.MISSING && r.candidates.isNotEmpty() -> stringResource(Res.string.spotify_import_left_out)
                    else -> stringResource(Res.string.spotify_import_not_on_ytm)
                },
                style = typo().bodySmall,
                color = if (pick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PickSheet(
    r: ReviewRow,
    viewModel: SpotifyImportViewModel,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("${r.title} ${r.artists.substringBefore(',')}".trim()) }
    var results by remember { mutableStateOf<List<Pick>?>(null) }
    var searching by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf<String?>(null) }
    SettingSheet(title = r.title, onDismiss = onDismiss) { colors ->
        Text(r.artists, style = typo().bodySmall, color = colors.subtitle)
        val shown = results ?: r.candidates
        if (shown.isEmpty()) Text(stringResource(Res.string.spotify_import_no_candidates), style = typo().bodySmall, color = colors.subtitle)
        Column(Modifier.heightIn(max = 360.dp)) {
            LazyColumn {
                items(shown, key = { it.id }) { p ->
                    Row(
                        Modifier.fillMaxWidth().clip(rounded(8.dp)).clickable {
                            viewModel.pick(r.key, p)
                            onDismiss()
                        }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Cover(p.thumbnail, 40)
                        Column(Modifier.weight(1f)) {
                            Text(
                                p.title,
                                style = typo().bodyMedium,
                                color = if (p.id == r.pick?.id) MaterialTheme.colorScheme.primary else colors.content,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                listOfNotNull(p.artistLine, p.duration?.let { "${it / 60}:${(it % 60).toString().padStart(2, '0')}" }).joinToString(" · "),
                                style = typo().bodySmall,
                                color = colors.subtitle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(Res.string.spotify_import_search_ytm)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(Res.string.spotify_import_paste_link_hint), style = typo().bodySmall, color = colors.subtitle)
        failed?.let { Text(spotifyErrorText(it), style = typo().bodySmall, color = MaterialTheme.colorScheme.error) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    viewModel.pick(r.key, null)
                    onDismiss()
                },
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(Res.string.spotify_import_skip)) }
            Button(
                onClick = {
                    searching = true
                    failed = null
                    scope.launch {
                        viewModel
                            .search(query)
                            .onSuccess { results = it }
                            .onFailure { failed = (it as? com.simohypers.limusic.data.spotify.SpotifyError)?.code ?: it.message }
                        searching = false
                    }
                },
                enabled = query.isNotBlank() && !searching,
                modifier = Modifier.weight(1f),
            ) {
                if (searching) LimusicLoader(Modifier.size(20.dp)) else Text(stringResource(Res.string.spotify_import_search_ytm))
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun DoneView(
    s: Snapshot,
    viewModel: SpotifyImportViewModel,
    navController: NavController,
) {
    var copied by remember { mutableStateOf<Int?>(null) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text(stringResource(Res.string.spotify_import_done_title), style = typo().titleMedium, color = MaterialTheme.colorScheme.onBackground) }
        if (s.update != null) {
            val r = s.results.firstOrNull()
            item {
                Hint(
                    if (r == null || (r.added == 0 && r.removed == 0)) {
                        stringResource(Res.string.spotify_import_update_none)
                    } else {
                        stringResource(Res.string.spotify_import_update_done, r.added, r.removed)
                    },
                )
            }
        }
        items(s.results) { r ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(listName(r.kind, r.name), style = typo().bodyMedium, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Hint(
                        listOfNotNull(
                            stringResource(Res.string.spotify_import_songs_count, r.added),
                            r.missing.takeIf { it > 0 }?.let { stringResource(Res.string.spotify_import_result_missing, it) },
                        ).joinToString(" · "),
                    )
                }
                TextButton(onClick = {
                    val localId = r.id.takeIf { r.local }?.removePrefix(SpotifyImport.LOCAL_PREFIX)?.toLongOrNull()
                    if (localId != null) {
                        navController.navigate(LocalPlaylistDestination(localId))
                    } else {
                        navController.navigate(PlaylistDestination(playlistId = "VL${r.id.removePrefix("VL")}", isYourYouTubePlaylist = true))
                    }
                }) { Text(stringResource(Res.string.spotify_import_open)) }
            }
        }
        if (s.update == null && s.results.any { it.missing > 0 }) {
            item {
                val copiedText = copied?.let { stringResource(Res.string.spotify_import_copied, it) }
                OutlinedButton(onClick = {
                    val (n, text) = viewModel.missingText()
                    copyToClipboard("Missing songs", text)
                    copied = n
                }, modifier = Modifier.fillMaxWidth()) {
                    Text(copiedText ?: stringResource(Res.string.spotify_import_copy_missing))
                }
            }
        }
        item {
            Button(onClick = {
                viewModel.startOver()
                navController.navigateUp()
            }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(Res.string.spotify_import_done)) }
        }
    }
}

/**
 * On a playlist imported from a Spotify link: "Update from Spotify", the switch that keeps it up
 * to date by itself, and what the last update did. Draws nothing for any other playlist.
 * [onUpdated] reloads the page after an update changed it.
 */
@Composable
fun SpotifySourceRow(
    playlistId: String,
    onUpdated: () -> Unit = {},
) {
    val import: SpotifyImport = koinInject()
    var info by remember(playlistId) { mutableStateOf<com.simohypers.limusic.data.spotify.SourceInfo?>(null) }
    LaunchedEffect(playlistId) { info = import.sourceInfo(playlistId) }
    val source = info ?: return
    val snap by import.state.collectAsStateWithLifecycle()
    val mine = snap?.takeIf { it.update?.removePrefix("VL") == playlistId.removePrefix("VL") }
    var last by remember(playlistId) { mutableStateOf<Snapshot?>(null) }
    var failed by remember(playlistId) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    // This playlist's update finished: say what it did, reload when it changed something, and put
    // it away so the next one can start.
    LaunchedEffect(mine?.phase) {
        val s = mine ?: return@LaunchedEffect
        if (s.running) return@LaunchedEffect
        last = s
        val r = s.results.firstOrNull()
        if (r != null && (r.added > 0 || r.removed > 0)) onUpdated()
        if (!s.auto) import.cancel()
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    failed = null
                    last = null
                    scope.launch {
                        runCatching { import.update(playlistId) }
                            .onFailure { failed = (it as? com.simohypers.limusic.data.spotify.SpotifyError)?.code ?: it.message }
                    }
                },
                enabled = mine?.running != true,
            ) {
                if (mine?.running == true) {
                    LimusicLoader(Modifier.size(16.dp))
                    Spacer(Modifier.size(8.dp))
                }
                Text(stringResource(Res.string.spotify_import_update))
            }
            Spacer(Modifier.weight(1f))
            Text(stringResource(Res.string.spotify_import_keep_updated_short), style = typo().bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Switch(
                checked = source.auto,
                onCheckedChange = { on ->
                    scope.launch {
                        runCatching { import.setAuto(playlistId, on) }
                        info = import.sourceInfo(playlistId)
                    }
                },
            )
        }
        val r = last?.results?.firstOrNull()
        when {
            failed != null -> ErrorLine(failed)
            last?.phase == Phase.FAILED -> ErrorLine(last?.message)
            last?.phase == Phase.DONE ->
                Hint(
                    if (r == null || (r.added == 0 && r.removed == 0)) {
                        stringResource(Res.string.spotify_import_update_none)
                    } else {
                        stringResource(Res.string.spotify_import_update_done, r.added, r.removed)
                    },
                )
        }
    }
}
