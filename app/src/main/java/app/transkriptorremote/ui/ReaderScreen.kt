package app.transkriptorremote.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.transkriptorremote.R
import app.transkriptorremote.data.Transcript
import app.transkriptorremote.data.parseTranscript

/** Ein Transkript lesen, kopieren und weitergeben. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(t: Transcript, c: Controller, snack: SnackbarHostState, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    // null = lädt, "" = nicht verfügbar
    val raw by produceState<String?>(null, t.key) { value = c.text(t).orEmpty() }
    val text = raw.orEmpty()
    BackHandler(onBack = onClose)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { OneLine(t.name) },
                navigationIcon = { IconButton(onClose) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    if (t.text != null) {
                        IconButton({ c.copy(text) }, enabled = text.isNotEmpty()) { Icon(Icons.Outlined.ContentCopy, stringResource(R.string.copy)) }
                        IconButton({ c.shareText(ctx, t, text) }, enabled = text.isNotEmpty()) { Icon(Icons.Outlined.Share, stringResource(R.string.share_text)) }
                    }
                    Box {
                        IconButton({ menu = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more)) }
                        DropdownMenu(menu, { menu = false }) {
                            t.pdf?.let { f ->
                                DropdownMenuItem({ Text(stringResource(R.string.open_pdf)) }, { menu = false; c.openFile(ctx, f) })
                                DropdownMenuItem({ Text(stringResource(R.string.share_pdf)) }, { menu = false; c.shareFile(ctx, f) })
                                DropdownMenuItem({ Text(stringResource(R.string.save_pdf)) }, { menu = false; c.save(f) })
                            }
                            t.text?.let { f ->
                                DropdownMenuItem({ Text(stringResource(R.string.share_txt)) }, { menu = false; c.shareFile(ctx, f) })
                                DropdownMenuItem({ Text(stringResource(R.string.save_txt)) }, { menu = false; c.save(f) })
                            }
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snack) },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val lines = remember(raw) { parseTranscript(text, t.speakers > 0) }
            when {
                t.text == null -> Column(Modifier.padding(24.dp, 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.only_pdf), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(16.dp))
                    t.pdf?.let { f -> Button({ c.openFile(ctx, f) }) { Text(stringResource(R.string.open_pdf)) } }
                }
                raw == null -> CircularProgressIndicator(Modifier.padding(48.dp))
                text.isEmpty() -> Empty(null, stringResource(R.string.text_missing))
                else -> SelectionContainer {
                    LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize().testTag("transcript"), contentPadding = PaddingValues(20.dp, 4.dp, 20.dp, 48.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        item { Text(meta(t), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        if (lines.isEmpty()) item { Text(stringResource(R.string.no_speech), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        itemsIndexed(lines) { i, l ->
                            val change = l.speaker.isNotEmpty() && l.speaker != lines.getOrNull(i - 1)?.speaker
                            Column(Modifier.fillMaxWidth().padding(top = if (change && i > 0) 8.dp else 0.dp)) {
                                if (change) Text(l.speaker, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                                Text(buildAnnotatedString {
                                    if (l.time.isNotEmpty()) withStyle(SpanStyle(color = MaterialTheme.colorScheme.outline, fontSize = MaterialTheme.typography.bodySmall.fontSize)) { append(l.time.removePrefix("00:")); append("  ") }
                                    append(l.text)
                                }, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content)) // direction of the recording, not of the app
                            }
                        }
                    }
                }
            }
        }
    }
}
