package io.github.df_ra.solalira.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.df_ra.solalira.R
import io.github.df_ra.solalira.playback.EqualizerState
import io.github.df_ra.solalira.playback.PlaybackState
import java.text.DecimalFormatSymbols
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExtraScaffold(title: String, subtitle: String?, onBack: () -> Unit, modifier: Modifier, content: @Composable () -> Unit) {
  Scaffold(
    modifier = modifier,
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
            if (subtitle != null) {
              Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back))
          }
        },
      )
    },
  ) { innerPadding ->
    Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) { content() }
  }
}

/** The playback queue: what comes next, jump to a track, remove or reorder. */
@Composable
internal fun QueueScreen(state: PlaybackState, actions: ScreenActions, modifier: Modifier = Modifier) {
  val entries = remember(state.queueVersion, state.queueSize) { actions.queueSnapshot() }
  ExtraScaffold(
    title = stringResource(R.string.queue_title),
    subtitle = pluralStringResource(R.plurals.song_count, entries.size, entries.size),
    onBack = actions.onBack,
    modifier = modifier,
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      if (state.isShuffleOn) {
        Text(
          text = stringResource(R.string.queue_shuffle_note),
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      LazyColumn(modifier = Modifier.fillMaxSize()) {
        itemsIndexed(entries) { index, entry ->
          val isCurrent = index == state.currentIndex
          ListItem(
            modifier = Modifier.clickable(onClickLabel = stringResource(R.string.play)) { actions.onPlayQueueItem(index) },
            leadingContent = { Text("${index + 1}", modifier = Modifier.widthIn(min = 32.dp), textAlign = TextAlign.End) },
            headlineContent = {
              Text(
                text = entry.title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (isCurrent) FontWeight.SemiBold else null,
              )
            },
            supportingContent = {
              Text(entry.artist ?: stringResource(R.string.unknown_artist), maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            trailingContent = {
              OverflowMenu { close ->
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.move_up)) },
                  enabled = index > 0,
                  onClick = { close(); actions.onMoveInQueue(index, index - 1) },
                )
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.move_down)) },
                  enabled = index < entries.lastIndex,
                  onClick = { close(); actions.onMoveInQueue(index, index + 1) },
                )
                DropdownMenuItem(
                  text = { Text(stringResource(R.string.remove_from_queue)) },
                  onClick = { close(); actions.onRemoveFromQueue(index) },
                )
              }
            },
          )
        }
      }
    }
  }
}

/** Decimal separator of the user's language: "3.6 kHz" in English, "3,6 kHz" in Spanish. */
private fun localDecimalSeparator(): Char = DecimalFormatSymbols.getInstance().decimalSeparator

internal fun frequencyLabel(hz: Int, decimalSeparator: Char = localDecimalSeparator()): String =
  when {
    hz < 1000 -> "$hz Hz"
    hz % 1000 < 100 -> "${hz / 1000} kHz"
    else -> "${hz / 1000}$decimalSeparator${hz % 1000 / 100} kHz"
  }

internal fun decibelLabel(level: Int, decimalSeparator: Char = localDecimalSeparator()): String {
  val tenths = level / 10
  val sign = if (tenths > 0) "+" else if (tenths < 0) "−" else ""
  val abs = kotlin.math.abs(tenths)
  return "$sign${abs / 10}$decimalSeparator${abs % 10} dB"
}

/** "1×", "1.1×", "1.25×": hundredths at most and no trailing zeros. */
internal fun speedLabel(speed: Float, decimalSeparator: Char = localDecimalSeparator()): String {
  val hundredths = (speed * 100).roundToInt()
  val fraction = hundredths % 100
  val decimals =
    when {
      fraction == 0 -> ""
      fraction % 10 == 0 -> "$decimalSeparator${fraction / 10}"
      else -> "$decimalSeparator${fraction.toString().padStart(2, '0')}"
    }
  return "${hundredths / 100}$decimals×"
}

/** String resource for each preset name the system equalizer is known to report, always in English. */
private val presetNames =
  mapOf(
    "normal" to R.string.eq_normal,
    "classical" to R.string.eq_classical,
    "dance" to R.string.eq_dance,
    "flat" to R.string.eq_flat,
    "folk" to R.string.eq_folk,
    "heavy metal" to R.string.eq_heavy_metal,
    "hip hop" to R.string.eq_hip_hop,
    "jazz" to R.string.eq_jazz,
    "pop" to R.string.eq_pop,
    "rock" to R.string.eq_rock,
  )

/** The preset name in the user's language; a name the app does not know is shown as the system gives it. */
@Composable
private fun presetLabel(name: String): String = presetNames[name.lowercase()]?.let { stringResource(it) } ?: name

/** System equalizer: switch, presets and one slider per band. */
@Composable
internal fun EqualizerScreen(state: EqualizerState?, actions: ScreenActions, modifier: Modifier = Modifier) {
  ExtraScaffold(title = stringResource(R.string.equalizer), subtitle = null, onBack = actions.onBack, modifier = modifier) {
    if (state == null || state.bands.isEmpty()) {
      Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(stringResource(R.string.equalizer_unavailable), textAlign = TextAlign.Center)
      }
      return@ExtraScaffold
    }
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.equalizer_enabled), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Switch(checked = state.isEnabled, onCheckedChange = actions.onEqualizerEnabled)
      }
      if (state.presets.isNotEmpty()) {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          state.presets.forEachIndexed { index, name ->
            FilterChip(
              selected = state.preset == index,
              onClick = { actions.onEqualizerPreset(index) },
              label = { Text(presetLabel(name)) },
              enabled = state.isEnabled,
            )
          }
        }
      }
      state.bands.forEachIndexed { index, band ->
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          // Minimum widths, not fixed ones: with large text the labels grow instead of being cut off.
          Text(
            text = frequencyLabel(band.centerHz),
            modifier = Modifier.widthIn(min = 72.dp).clearAndSetSemantics {},
            style = MaterialTheme.typography.bodyMedium,
          )
          Slider(
            value = band.level.toFloat(),
            onValueChange = { actions.onBandLevel(index, it.toInt()) },
            valueRange = state.minLevel.toFloat()..state.maxLevel.toFloat(),
            enabled = state.isEnabled,
            // The screen reader says the band and its level: "60 Hz, +3.0 dB".
            modifier =
              Modifier.weight(1f).semantics {
                contentDescription = frequencyLabel(band.centerHz)
                stateDescription = decibelLabel(band.level)
              },
          )
          Text(
            text = decibelLabel(band.level),
            modifier = Modifier.widthIn(min = 80.dp).clearAndSetSemantics {},
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      }
      Text(
        text = stringResource(R.string.equalizer_note),
        modifier = Modifier.padding(top = 16.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
