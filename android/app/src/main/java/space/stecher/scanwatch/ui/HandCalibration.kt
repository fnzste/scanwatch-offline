package space.stecher.scanwatch.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.stecher.scanwatch.data.WatchManager
import space.stecher.scanwatch.data.WatchManager.HandAction
import space.stecher.scanwatch.data.WatchManager.HandStep

/** Hands of the ScanWatch 2 in the Withings order (`wae.r()`): id, title, hint, can be unblocked. */
private data class Hand(val id: Int, val title: String, val hint: String, val unblock: Boolean)

private val HANDS = listOf(
    Hand(1, "Stundenzeiger auf 12 stellen", "Bewege den Stundenzeiger genau auf 12.", false),
    Hand(0, "Minutenzeiger auf 12 stellen", "Bewege den Minutenzeiger genau auf 12.", false),
    Hand(2, "Aktivitätszeiger auf 100 % stellen", "Der kleine Zeiger unten soll auf 100 % stehen.", true),
)

/**
 * "Zeiger einstellen" as in the Withings app: the watch moves the hands to 12:00 / 100 %; if they are not exactly
 * there, each hand is nudged step by step. Leaving the page ends the calibration (the watch shows the time again).
 */
@Composable
fun HandCalibration(wm: WatchManager) {
    val scope = rememberCoroutineScope()
    var step by remember { mutableStateOf<HandStep?>(null) }
    var manual by remember { mutableStateOf(false) }
    var hand by remember { mutableIntStateOf(0) }
    var err by remember { mutableStateOf<String?>(null) }
    var actions by remember { mutableStateOf<Channel<HandAction>?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    @Composable fun hint(t: String) = Text(t, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    fun send(a: HandAction) { actions?.trySend(a) }
    fun finish() { send(HandAction.Done) }

    // leaving the page or the app ends the calibration on the watch
    DisposableEffect(Unit) { onDispose { actions?.trySend(HandAction.Done); actions?.close() } }

    when (step) {
        null, HandStep.DONE -> {
            if (step == HandStep.DONE && err == null) Text("Deine Uhr zeigt jetzt wieder die richtige Zeit.", style = MaterialTheme.typography.bodyLarge)
            hint("Die Uhr stellt alle Zeiger auf 12 Uhr und den Aktivitätszeiger auf 100 %. Stehen sie nicht genau dort, " +
                "korrigierst du sie hier Schritt für Schritt. Danach zeigt die Uhr wieder die richtige Zeit.")
            Button(onClick = {
                err = null; manual = false; hand = 0
                val ch = Channel<HandAction>(Channel.UNLIMITED); actions = ch
                job = scope.launch {
                    try { withContext(Dispatchers.IO) { wm.calibrateHands(ch) { s -> step = s } } }
                    catch (e: Exception) { err = e.message; step = HandStep.DONE }
                    finally { ch.close(); actions = null }
                }
                step = HandStep.AUTO
            }) { Text(if (step == HandStep.DONE) "Erneut einstellen" else "Zeiger einstellen") }
        }
        HandStep.AUTO -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(Modifier.size(28.dp))
            Column2("Zeiger werden automatisch ausgerichtet", "Bitte ein paar Sekunden warten …")
        }
        HandStep.STOPPING -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(Modifier.size(28.dp))
            Column2("Uhrzeit wird eingestellt", "Bitte ein paar Sekunden warten …")
        }
        HandStep.CHECK -> if (!manual) {
            Text("Zeigen alle Zeiger nach oben?", style = MaterialTheme.typography.titleMedium)
            hint("Stunden- und Minutenzeiger sollen genau auf 12 stehen, der Aktivitätszeiger unten auf 100 %.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { finish() }) { Text("Ja") }
                OutlinedButton(onClick = { manual = true; hand = 0 }) { Text("Nein") }
            }
        } else {
            val h = HANDS[hand]
            Text("${hand + 1}/${HANDS.size}: ${h.title}", style = MaterialTheme.typography.titleMedium)
            hint(h.hint + " 10 Schritte entsprechen etwa einer Minuten-Markierung. Nach 100 Sekunden ohne Eingabe endet das Einstellen.")
            listOf("rückwärts" to listOf(-60, -10, -1), "vorwärts" to listOf(1, 10, 60)).forEach { (label, steps) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.width(76.dp), style = MaterialTheme.typography.labelLarge)
                    steps.forEach { n ->
                        OutlinedButton(onClick = { send(HandAction.Move(h.id, n)) }, Modifier.weight(1f)) {
                            Text(if (n < 0) "‹ ${-n}" else "$n ›")
                        }
                    }
                }
            }
            if (h.unblock) TextButton(onClick = { send(HandAction.Unblock) }) { Text("Zeiger hängt? Lösen") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hand > 0) OutlinedButton(onClick = { hand-- }) { Text("Zurück") }
                if (hand < HANDS.lastIndex) Button(onClick = { hand++ }) { Text("Weiter") }
                else Button(onClick = { finish() }) { Text("Fertig") }
            }
        }
    }
    if (step == HandStep.CHECK) TextButton(onClick = { finish() }) { Text("Abbrechen") }
    err?.let { Text("Fehler: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
}

@Composable
private fun Column2(title: String, sub: String) = androidx.compose.foundation.layout.Column {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
