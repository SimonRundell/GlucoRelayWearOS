package uk.org.rundell.glucorelaywearos.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import uk.org.rundell.glucorelaywearos.model.Reading
import java.io.IOException

/**
 * Client for GlucoRelayEndpoint's read-only MCP endpoint (api/mcp.php): one `tools/call` ->
 * `latest_reading` request per poll. Runs directly on the watch's own network connection -
 * this app has no phone-relay step, unlike GlucoRelayWatch (the Band 10 sibling project).
 *
 * Hand-parsed with JsonElement rather than a typed data class for the inner reading, because
 * MySQL's DECIMAL column (gr_readings.value) always comes back from PDO_MySQL as a PHP string
 * regardless of driver settings - so the JSON has `"value":"7.2"`, not `"value":7.2`. A strict
 * kotlinx.serialization Double property would reject that; jsonPrimitive.content reads the raw
 * text either way.
 */
class McpClient(private val httpClient: OkHttpClient = OkHttpClient()) {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchLatestReading(endpointUrl: String, apiKey: String): Reading? = withContext(Dispatchers.IO) {
        val requestBody =
            """{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"latest_reading","arguments":{}}}"""
                .toRequestBody("application/json".toMediaType())

        val request = Request.Builder()
            .url(endpointUrl)
            .header("Authorization", "Bearer $apiKey")
            .post(requestBody)
            .build()

        val responseText = httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("MCP request failed: HTTP ${response.code}")
            response.body?.string() ?: throw IOException("MCP response had no body")
        }

        val envelope = json.parseToJsonElement(responseText).jsonObject
        envelope["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content?.let {
            throw IOException("MCP error: $it")
        }

        val toolResultText = envelope["result"]?.jsonObject?.get("content")
            ?.let { it as? JsonArray }
            ?.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.content
            ?: throw IOException("MCP response missing result.content[0].text")

        val readingElement = json.parseToJsonElement(toolResultText).jsonObject["reading"]
        if (readingElement == null || readingElement is JsonNull) return@withContext null

        val readingObject = readingElement.jsonObject
        Reading(
            capturedAt = readingObject.getValue("captured_at").jsonPrimitive.content,
            value = readingObject.getValue("value").jsonPrimitive.content.toDouble(),
            unit = readingObject.getValue("unit").jsonPrimitive.content,
            trend = readingObject["trend"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content,
        )
    }
}
