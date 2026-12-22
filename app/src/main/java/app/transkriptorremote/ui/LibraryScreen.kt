package app.transkriptorremote.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.transkriptorremote.R
import app.transkriptorremote.data.Transcript
import kotlinx.coroutines.delay

/** Alle Transkripte; Suche in Namen und Texten. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(c: Controller, online: Boolean, onRead: (String) -> Unit) {
    val list by c.transcripts.collectAsStateWithLifecycle()
    val loading by c.loadingLibrary.collectAsStateWithLifecycle()
    val stored by c.stored.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(online) { if (online) c.loadLibrary() }
    val hits by produceState<Set<String>?>(null, query, list, stored) {
        value = if (query.isBlank()) null else { delay(200); c.search(query.trim()) }
    }
    PullToRefreshBox(loading && list != null, c::loadLibrary, Modifier.fillMaxSize()) {
        val all = list.orEmpty()
        val shown = remember(all, hits) { hits?.let { h -> all.filter { it.key in h } } ?: all }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (all.isNotEmpty()) item(key = "search") {
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().testTag("search"), singleLine = true, leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    placeholder = { Text(stringResource(R.string.search)) }, shape = RoundedCornerShape(50))
            }
            if (!online && all.any { it.text?.key !in stored }) item(key = "offline") { Hint(stringResource(R.string.library_offline)) }
            if (list == null) item(key = "load") {
                if (online) Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } else Empty(null, stringResource(R.string.library_none))
            } else if (shown.isEmpty()) item(key = "empty") { Empty(null, stringResource(if (all.isEmpty()) R.string.library_empty else R.string.no_hits)) }
            items(shown, key = { it.key }) { t -> TranscriptRow(t, online || t.text?.key in stored) { onRead(t.key) } }
        }
    }
}

@Composable
fun meta(t: Transcript): String {
    val ctx = LocalContext.current
    return listOfNotNull(date(ctx, t.created), duration(t.duration), t.language.takeIf { it.isNotEmpty() }?.let { languageName(ctx, it) },
        if (t.speakers > 0) pluralStringResource(R.plurals.speakers, t.speakers, t.speakers) else null).joinToString(" · ")
}

@Composable
private fun TranscriptRow(t: Transcript, readable: Boolean, onRead: () -> Unit) = RowCard {
    Row(Modifier.clickable(readable, onClick = onRead).padding(14.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
        StateIcon(if (t.text != null) Icons.AutoMirrored.Outlined.Article else Icons.Outlined.PictureAsPdf, if (readable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(t.name, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            Text(meta(t), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
