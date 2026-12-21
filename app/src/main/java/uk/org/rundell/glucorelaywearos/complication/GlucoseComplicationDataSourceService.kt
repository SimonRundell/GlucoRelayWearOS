package uk.org.rundell.glucorelaywearos.complication

import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.NoDataComplicationData
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import android.util.Log
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import kotlinx.coroutines.flow.first
import uk.org.rundell.glucorelaywearos.GlucoRelayWearOSApp
import uk.org.rundell.glucorelaywearos.model.Reading
import uk.org.rundell.glucorelaywearos.network.McpClient

/**
 * Supplies the latest glucose reading as a SHORT_TEXT complication, so it can be placed on
 * any watch face the user likes - unlike the Band 10 sibling project, there's no need to
 * repurpose an unrelated built-in screen, since Wear OS's complication API is an officially
 * supported "any app can show live data on the watch face" mechanism.
 *
 * `SuspendingComplicationDataSourceService` (from watchface-complications-data-source-ktx)
 * is used over the base callback-style service so the MCP fetch can be a plain suspend call.
 */
class GlucoseComplicationDataSourceService : SuspendingComplicationDataSourceService() {

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        Log.d(TAG, "onComplicationRequest: type=${request.complicationType}")
        if (request.complicationType != ComplicationType.SHORT_TEXT) return null

        val app = applicationContext as GlucoRelayWearOSApp
        val endpointUrl = app.settings.mcpEndpointUrl.first()
        val apiKey = app.settings.getApiKey()
        Log.d(TAG, "onComplicationRequest: endpointUrl=$endpointUrl apiKeyBlank=${apiKey.isBlank()}")
        if (endpointUrl.isBlank() || apiKey.isBlank()) {
            return NoDataComplicationData()
        }

        val reading = try {
            McpClient().fetchLatestReading(endpointUrl, apiKey)
        } catch (e: Exception) {
            Log.w(TAG, "MCP fetch failed", e)
            return NoDataComplicationData()
        }
        Log.d(TAG, "onComplicationRequest: reading=$reading")
        if (reading == null) return NoDataComplicationData()

        app.settings.setLastSentCapturedAt(reading.capturedAt)
        app.settings.setLastSyncedAtUtcMillis(System.currentTimeMillis())

        return buildComplicationData(reading)
    }

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        if (type != ComplicationType.SHORT_TEXT) return null
        return buildComplicationData(Reading(capturedAt = "", value = 7.2, unit = "mmol/L", trend = "stable"))
    }

    private fun buildComplicationData(reading: Reading): ComplicationData {
        val arrow = trendArrow(reading.trend)
        val valueText = formatValue(reading.value, reading.unit) + arrow

        return ShortTextComplicationData.Builder(
            text = PlainComplicationText.Builder(valueText).build(),
            contentDescription = PlainComplicationText.Builder(
                "Blood glucose: ${formatValue(reading.value, reading.unit)} ${reading.unit}",
            ).build(),
        )
            .setTitle(PlainComplicationText.Builder(reading.unit).build())
            .build()
    }

    private fun formatValue(value: Double, unit: String): String =
        if (unit == "mmol/L") "%.1f".format(value) else "%.0f".format(value)

    private fun trendArrow(trend: String?): String = when (trend) {
        "rising_quickly" -> "⇈"
        "rising" -> "↑"
        "stable" -> "→"
        "falling" -> "↓"
        "falling_quickly" -> "⇊"
        else -> ""
    }

    companion object {
        private const val TAG = "GlucoseComplication"
    }
}
