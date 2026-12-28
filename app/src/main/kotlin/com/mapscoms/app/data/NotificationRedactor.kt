package com.mapscoms.app.data

import com.mapscoms.shared.model.TransitData

/**
 * Pure Kotlin utility for scrubbing Personally Identifiable Information (PII)
 * and location-sensitive data from Google Maps public transport notifications.
 *
 * Conforms to AGENTS.md Rule 10 and PROJECT.md Section 11:
 * - Replaces specific stop names, addresses, coordinates, and personal place aliases.
 * - Strictly preserves transit line badges, remaining stop counts, ETA durations,
 *   delimiters, and formatting characters (such as zero-width spaces).
 */
object NotificationRedactor {

    private val coordinatesPattern = Regex(
        """[-+]?\d{1,3}\.\d{3,8}\s*,\s*[-+]?\d{1,3}\.\d{3,8}"""
    )

    private val emailPattern = Regex(
        """[a-zA-Z0-9_.+-]+@[a-zA-Z0-9-]+\.[a-zA-Z0-9-.]+"""
    )

    private val phonePattern = Regex(
        """(?:\+\d{1,4}[-.\s]?|\b\d{1,4}[-.\s]?)\(?\d{2,4}\)?[-.\s]?\d{3,4}[-.\s]?\d{3,4}\b"""
    )

    private val streetAddressPattern = Regex(
        """\b(?:Av\.|Avenida|Calle|Street|St\.|Boulevard|Bvd\.|Ruta|Autopista)\s+[A-Za-z\p{L}\s.,'-]+?\s+\d{1,5}\b""",
        RegexOption.IGNORE_CASE
    )

    private val intersectionPattern = Regex(
        """\b(?:Av\.|Avenida|Calle)\s+[A-Za-z\p{L}\s]+?\s+(?:y|e|&)\s+[A-Za-z\p{L}\s]+\b""",
        RegexOption.IGNORE_CASE
    )

    private val savedPlacePattern = Regex(
        """\b(Casa|Trabajo|Home|Work|Oficina|Office|Gym|Gimnasio)\b""",
        RegexOption.IGNORE_CASE
    )

    // Contextual patterns for when TransitData stops are unavailable
    // Note: Android ICU regex forbids unbounded quantifiers inside look-behinds, so we capture the prefix in group 1.
    private val towardsPattern = Regex(
        """(\b(?:hacia|towards|direction|to|sentido)\s+)([A-Za-z\p{L}0-9\s/'-]+?)(?=\s*(?:[•–—|\n]|,\s*|\.\s*|\b(?:pasando|para|con)\b|$))""",
        RegexOption.IGNORE_CASE
    )

    private val alightPattern = Regex(
        """(\b(?:bajate en|bájate en|bajar en|get off at)\s+)([^\n•–—|]+)""",
        RegexOption.IGNORE_CASE
    )

    private val nextStopClausePattern = Regex(
        """(\b(?:próxima|proxima|next|siguiente)\s*:\s*)([^\n•–—|]+)""",
        RegexOption.IGNORE_CASE
    )

    fun hasZeroWidthSpaces(text: String): Boolean = text.contains('\u200b')

    /**
     * Sanitizes [text] by masking coordinates, addresses, known stops, and personal identifiers.
     */
    fun redact(text: String, transitData: TransitData? = null): String {
        if (text.isBlank()) return text

        var sanitized = text

        // 1. Mask known entities from TransitData
        if (transitData != null) {
            val entities = listOfNotNull(
                transitData.transferStop?.takeIf { it.isNotBlank() }?.let { it to "[TRANSFER_STOP]" },
                transitData.destinationStop?.takeIf { it.isNotBlank() }?.let { it to "[DESTINATION_STOP]" },
                transitData.nextStop?.takeIf { it.isNotBlank() }?.let { it to "[NEXT_STOP]" },
                transitData.currentStop?.takeIf { it.isNotBlank() }?.let { it to "[CURRENT_STOP]" }
            ).sortedByDescending { it.first.length }

            for ((knownValue, placeholder) in entities) {
                sanitized = replaceLiteral(sanitized, knownValue, placeholder)
            }
        }

        // 2. Coordinates
        sanitized = coordinatesPattern.replace(sanitized, "[COORDINATES]")

        // 3. Addresses and Intersections
        sanitized = streetAddressPattern.replace(sanitized) { matchResult ->
            val captured = matchResult.value.trim()
            if (isProtectedTransitToken(captured)) captured else "[STREET_ADDRESS]"
        }

        sanitized = intersectionPattern.replace(sanitized) { matchResult ->
            val captured = matchResult.value.trim()
            if (isProtectedTransitToken(captured)) captured else "[INTERSECTION]"
        }

        // 4. Saved Places
        sanitized = savedPlacePattern.replace(sanitized, "[SAVED_PLACE]")

        // 5. Contextual destination and alight clauses
        sanitized = alightPattern.replace(sanitized) { matchResult ->
            val prefix = matchResult.groupValues[1]
            val captured = matchResult.groupValues[2].trim()
            if (isProtectedTransitToken(captured)) matchResult.value else "${prefix}[TARGET_STOP]"
        }

        sanitized = towardsPattern.replace(sanitized) { matchResult ->
            val prefix = matchResult.groupValues[1]
            val captured = matchResult.groupValues[2].trim()
            if (isProtectedTransitToken(captured)) matchResult.value else "${prefix}[DESTINATION]"
        }

        sanitized = nextStopClausePattern.replace(sanitized) { matchResult ->
            val prefix = matchResult.groupValues[1]
            val captured = matchResult.groupValues[2].trim()
            if (isProtectedTransitToken(captured)) matchResult.value else "${prefix}[NEXT_STOP]"
        }

        // 6. Emails and Phones
        sanitized = emailPattern.replace(sanitized, "[EMAIL]")
        sanitized = phonePattern.replace(sanitized, "[PHONE]")

        return sanitized
    }

    private fun replaceLiteral(source: String, target: String, replacement: String): String {
        if (target.isEmpty()) return source
        var result = source
        var startIndex = 0
        while (startIndex < result.length) {
            val index = result.indexOf(target, startIndex, ignoreCase = true)
            if (index < 0) break
            result = result.substring(0, index) + replacement + result.substring(index + target.length)
            startIndex = index + replacement.length
        }
        return result
    }

    private fun isProtectedTransitToken(token: String): Boolean {
        val trimmed = token.trim()
        if (trimmed.startsWith("[") && trimmed.endsWith("]")) return true
        if (Regex("""^\d+\s*min$""", RegexOption.IGNORE_CASE).matches(trimmed)) return true
        if (Regex("""^\d+\s*paradas?$""", RegexOption.IGNORE_CASE).matches(trimmed)) return true
        if (Regex("""^\d+\s*stops?$""", RegexOption.IGNORE_CASE).matches(trimmed)) return true
        if (Regex("""^(?:Línea|Line|Subte|Bus)\s+[A-Za-z0-9]+$""", RegexOption.IGNORE_CASE).matches(trimmed)) return true
        return false
    }
}
