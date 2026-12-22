package app.transkriptorremote.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.transkriptorremote.BuildConfig
import app.transkriptorremote.Language
import app.transkriptorremote.R
import app.transkriptorremote.app
import app.transkriptorremote.data.Mode
import app.transkriptorremote.data.Model
import app.transkriptorremote.data.Pc
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive

@Composable
fun SettingsScreen(c: Controller, pc: Pc, online: Boolean) {
    val snap by c.snapshot.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val activity = LocalActivity.current
    var unpair by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 8.dp, 16.dp, 96.dp)) {
        val s = snap
        if (!online) Hint(stringResource(R.string.settings_offline))
        if (s != null) {
            val set = s.settings
            fun put(key: String, value: JsonElement) = c.set(mapOf(key to value))
            fun put(key: String, value: String) = put(key, JsonPrimitive(value))
            Section(R.string.transcription_section, stringResource(R.string.transcription_note)) {
                Pick(R.string.language, LANGUAGES.map { Choice(it.first, stringResource(it.second)) }, set.language, online) { put("rec_language", it) }
                Pick(R.string.model, s.models.map { Choice(it.id, it.name, modelHint(it)) }, set.model, online) { put("model", it) }
                SwitchRow(R.string.diarize, R.string.diarize_hint, set.diarize, online, Modifier.padding(horizontal = 16.dp)) { put("diarize", JsonPrimitive(it)) }
                if (set.diarize) Pick(R.string.speaker_count, (listOf(0) + (2..10)).map { Choice("$it", if (it == 0) stringResource(R.string.lang_auto) else "$it") }, "${set.speakers}", online) { put("num_speakers", JsonPrimitive(it.toInt())) }
                SwitchRow(R.string.timestamps, null, set.timestamps, online, Modifier.padding(horizontal = 16.dp)) { put("timestamps", JsonPrimitive(it)) }
                Pick(R.string.format, listOf(Choice("both", stringResource(R.string.format_both)), Choice("txt", "TXT"), Choice("pdf", "PDF")), set.format, online) { put("out_format", it) }
                Pick(R.string.device, listOf(Choice("auto", stringResource(R.string.device_auto)), Choice("cuda", "GPU"), Choice("cpu", "CPU")), set.device, online) { put("device", it) }
                Text(if (s.gpuReady) stringResource(R.string.gpu_ready, s.gpu) else stringResource(R.string.gpu_missing), Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Section(R.string.connection_section) {
            listOf(Triple(Mode.AUTO, R.string.mode_auto, R.string.mode_auto_text), Triple(Mode.LAN, R.string.mode_lan, R.string.mode_lan_text),
                Triple(Mode.TAILSCALE, R.string.mode_tailscale, R.string.mode_tailscale_text)).forEach { (m, title, text) ->
                Row(Modifier.fillMaxWidth().selectable(pc.mode == m) { c.mode(m) }.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(pc.mode == m, null, Modifier.padding(8.dp))
                    Column {
                        Text(stringResource(title))
                        Text(stringResource(text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(stringResource(R.string.addresses), fontWeight = FontWeight.Medium)
                val none = stringResource(R.string.none)
                Text("${stringResource(R.string.route_lan)}: ${pc.lan.joinToString(", ").ifEmpty { none }}\n${stringResource(R.string.route_tailscale)}: ${pc.tailscale.joinToString(", ").ifEmpty { none }}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (pc.tailscale.isEmpty() || !c.tailscaleInstalled) {
                Text(stringResource(R.string.tailscale_missing), Modifier.padding(horizontal = 16.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.padding(horizontal = 4.dp)) {
                TextButton(c::retry) { Text(stringResource(R.string.retry)) }
                TextButton({ c.openTailscale(ctx) }) { Text(stringResource(if (c.tailscaleInstalled) R.string.open_tailscale else R.string.get_tailscale)) }
            }
            TextButton({ unpair = true }, Modifier.padding(horizontal = 4.dp)) { Text(stringResource(R.string.unpair), color = MaterialTheme.colorScheme.error) }
        }
        Section(R.string.app_section) {
            Pick(R.string.app_language, Language.ALL.map { Choice(it.first, it.second) }, Language.code(ctx), true) { Language.choose(ctx.app, it); activity?.recreate() }
            if (BuildConfig.SOURCE_URL.isNotEmpty()) TextButton({ c.openLink(ctx, BuildConfig.SOURCE_URL) }, Modifier.padding(horizontal = 4.dp)) { Text(stringResource(R.string.source_code)) }
        }
        Text(stringResource(R.string.about, stringResource(R.string.app_name), BuildConfig.VERSION_NAME, listOf(pc.name, s?.app.orEmpty()).filter { it.isNotEmpty() }.joinToString(", ")),
            Modifier.fillMaxWidth().padding(8.dp, 16.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (unpair) Confirm(stringResource(R.string.unpair_q, pc.name), R.string.unpair, R.string.cancel, { unpair = false }, c::unpair)
}

@Composable
private fun Section(title: Int, note: String? = null, content: @Composable () -> Unit) {
    Text(stringResource(title), Modifier.padding(start = 8.dp, top = 18.dp, bottom = 2.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    if (note != null) Text(note, Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(8.dp))
    RowCard { Column(Modifier.padding(vertical = 8.dp)) { content() } }
}

@Composable
private fun Pick(title: Int, options: List<Choice>, value: String, enabled: Boolean, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable(enabled && options.isNotEmpty()) { open = true }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title))
            val chosen = options.firstOrNull { it.id == value }
            Text(chosen?.name ?: "–", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (!chosen?.note.isNullOrEmpty()) Text(chosen.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box {
            Icon(Icons.Filled.ArrowDropDown, null)
            DropdownMenu(open, { open = false }) {
                options.forEach { o ->
                    DropdownMenuItem({
                        Column(Modifier.padding(vertical = if (o.note.isEmpty()) 0.dp else 4.dp)) {
                            Text(o.name, fontWeight = if (o.id == value) FontWeight.SemiBold else null)
                            if (o.note.isNotEmpty()) Text(o.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }, { open = false; if (o.id != value) onPick(o.id) })
                }
            }
        }
    }
}

private class Choice(val id: String, val name: String, val note: String = "")

@Composable
private fun modelHint(m: Model): String {
    val what = when (m.id) {
        "large-v3" -> R.string.model_large
        "large-v3-turbo" -> R.string.model_turbo
        "lb-zls" -> R.string.model_lb
        "medium" -> R.string.model_medium
        "small" -> R.string.model_small
        "base" -> R.string.model_base
        "tiny" -> R.string.model_tiny
        else -> null
    }
    val gb = String.format(LocalConfiguration.current.locales[0], "%.1f GB", m.sizeMb / 1000f)
    return listOfNotNull(what?.let { stringResource(it) }, if (m.installed) null else stringResource(R.string.model_download, gb)).joinToString(" · ")
}
