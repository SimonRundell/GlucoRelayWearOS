package uk.org.rundell.glucorelaywearos

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import uk.org.rundell.glucorelaywearos.settings.AppSettings
import uk.org.rundell.glucorelaywearos.ui.theme.GlucoRelayWearOSTheme
import uk.org.rundell.glucorelaywearos.worker.ComplicationRefreshWorker
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            GlucoRelayWearOSTheme {
                SettingsScreen()
            }
        }
    }
}

/**
 * The only screen in this app: status (last synced) plus the settings the complication reads
 * from. There's no "add the complication to a watch face" step here - that's done from the
 * watch's own watch-face editor, same as any other complication.
 */
@Composable
private fun SettingsScreen() {
    val context = LocalContext.current
    val settings = remember { (context.applicationContext as GlucoRelayWearOSApp).settings }
    val scope = rememberCoroutineScope()
    val lastSyncedAt by settings.lastSyncedAtUtcMillis.collectAsState(initial = 0L)
    val timeFormat = remember { SimpleDateFormat("HH:mm:ss", Locale.UK) }

    var mcpEndpointUrl by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var pollIntervalMinutes by remember { mutableStateOf(AppSettings.DEFAULT_POLL_INTERVAL_MINUTES) }

    LaunchedEffect(Unit) {
        mcpEndpointUrl = settings.mcpEndpointUrl.first()
        apiKey = settings.getApiKey()
        pollIntervalMinutes = settings.pollIntervalMinutes.first()
    }

    val textStyle = TextStyle(color = MaterialTheme.colors.onSurface)
    val pollPresets = listOf(15, 30, 45, 60)

    ScalingLazyColumn(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
        item {
            Text("GlucoRelay", style = MaterialTheme.typography.title3)
        }
        item {
            Text("Last synced: ${if (lastSyncedAt == 0L) "never" else timeFormat.format(Date(lastSyncedAt))}")
        }
        item {
            Text("MCP endpoint URL", style = MaterialTheme.typography.caption2)
        }
        item {
            BasicTextField(
                value = mcpEndpointUrl,
                onValueChange = { mcpEndpointUrl = it },
                textStyle = textStyle,
                cursorBrush = SolidColor(MaterialTheme.colors.onSurface),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Text("API key", style = MaterialTheme.typography.caption2)
        }
        item {
            BasicTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                textStyle = textStyle,
                cursorBrush = SolidColor(MaterialTheme.colors.onSurface),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            // Taps cycle through the preset intervals - simpler and more reliable than a
            // slider/stepper widget on a tiny round screen.
            Chip(
                onClick = {
                    val currentIndex = pollPresets.indexOf(pollIntervalMinutes).coerceAtLeast(0)
                    pollIntervalMinutes = pollPresets[(currentIndex + 1) % pollPresets.size]
                },
                label = { Text("Poll interval: $pollIntervalMinutes min") },
                colors = ChipDefaults.secondaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Chip(
                onClick = {
                    scope.launch {
                        settings.setMcpEndpointUrl(mcpEndpointUrl)
                        settings.setApiKey(apiKey)
                        settings.setPollIntervalMinutes(pollIntervalMinutes)
                        ComplicationRefreshWorker.reschedule(context, pollIntervalMinutes)
                        Toast.makeText(context, "Settings saved", Toast.LENGTH_SHORT).show()
                    }
                },
                label = { Text("Save settings") },
                colors = ChipDefaults.primaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item {
            Chip(
                onClick = {
                    WorkManager.getInstance(context).enqueue(OneTimeWorkRequestBuilder<ComplicationRefreshWorker>().build())
                    Toast.makeText(context, "Sync requested", Toast.LENGTH_SHORT).show()
                },
                label = { Text("Sync now") },
                colors = ChipDefaults.secondaryChipColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
