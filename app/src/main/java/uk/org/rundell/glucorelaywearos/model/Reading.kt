package uk.org.rundell.glucorelaywearos.model

/**
 * A single glucose reading as returned by GlucoRelayEndpoint's MCP `latest_reading` tool.
 * `capturedAt` stays as the raw "Y-m-d H:i:s" UTC string from MySQL - only display formatting
 * needs it as a parsed time, and only in one place.
 */
data class Reading(
    val capturedAt: String,
    val value: Double,
    val unit: String,
    val trend: String?,
)
