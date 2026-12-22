package app.transkriptorremote.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.transkriptorremote.R
import app.transkriptorremote.data.SendOptions
import app.transkriptorremote.net.LinkState
import app.transkriptorremote.net.Transfers

@Composable
fun SwitchRow(title: Int, hint: Int?, on: Boolean, enabled: Boolean = true, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().clickable(enabled) { onChange(!on) }.then(modifier).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), fontWeight = FontWeight.Medium)
            if (hint != null) Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(on, onChange, enabled = enabled)
    }

/** Nach der Dateiauswahl und beim Teilen aus anderen Apps. [preparing]: Fortschritt der Übernahme, null = noch nicht begonnen */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SendSheet(names: List<String>, defaults: SendOptions, link: LinkState, preparing: Float?, onClose: () -> Unit, onSend: (SendOptions) -> Unit) {
    var language by rememberSaveable { mutableStateOf(defaults.language) }
    var diarize by rememberSaveable { mutableStateOf(defaults.diarize) }
    var start by rememberSaveable { mutableStateOf(defaults.start) }
    var audioOnly by rememberSaveable { mutableStateOf(defaults.audioOnly) }
    val busy = preparing != null
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 24.dp).padding(bottom = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.send_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                LinkChip(link) {}
            }
            Spacer(Modifier.height(12.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                names.forEach {
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (Transfers.extension(it) in Transfers.VIDEO) Icons.Outlined.Movie else Icons.Outlined.GraphicEq, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        OneLine(it)
                    }
                }
                if (link is LinkState.Offline) Text(stringResource(R.string.transfer_waiting) + ". " + stringResource(R.string.notify_waiting_text),
                    Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.language), fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LANGUAGES.forEach { (code, label) -> FilterChip(language == code, { language = code }, { Text(stringResource(label)) }, enabled = !busy) }
                }
                SwitchRow(R.string.diarize, null, diarize, !busy) { diarize = it }
                if (names.any { Transfers.extension(it) in Transfers.VIDEO }) SwitchRow(R.string.audio_only, R.string.audio_only_hint, audioOnly, !busy) { audioOnly = it }
                SwitchRow(R.string.start_now, R.string.start_now_hint, start, !busy) { start = it }
            }
            Spacer(Modifier.height(8.dp))
            Button({ onSend(SendOptions(language, diarize, start, audioOnly)) }, Modifier.fillMaxWidth().height(54.dp), enabled = names.isNotEmpty() && !busy) {
                if (preparing != null) {
                    if (preparing > 0f) CircularProgressIndicator({ preparing }, Modifier.size(20.dp), strokeWidth = 2.dp) else CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                } else Icon(Icons.AutoMirrored.Outlined.Send, null)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(if (busy) R.string.preparing_files else R.string.send))
            }
        }
    }
}
