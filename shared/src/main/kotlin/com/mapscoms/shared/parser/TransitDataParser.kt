package com.mapscoms.shared.parser

import com.mapscoms.shared.model.NavigationStatus
import com.mapscoms.shared.model.TransitData
import com.mapscoms.shared.model.TransitLegPhase
import com.mapscoms.shared.model.TransitLineColors
import kotlin.text.Regex
import kotlin.text.RegexOption

/**
 * Turns one Google Maps public-transport notification into [TransitData].
 *
 * `parse` never throws. Unmatched fields keep their [TransitData] defaults:
 * `null` for strings and `etaMinutes`, `-1` for `remainingStops`, and
 * [NavigationStatus.IDLE] for `status`.
 */

private val remainingStopsPattern = Regex(
    """\b(\d+)\s*(?:stops?|paradas?)\b""",
    RegexOption.IGNORE_CASE,
)

private val etaPattern = Regex(
    """\b(\d+)\s*min(?:ute)?s?\b""",
    RegexOption.IGNORE_CASE,
)

// Require word boundaries on the keyword (case-insensitive) and uppercase/digits
// on the route token so phrases like "route to the library" or "Airline 5" do
// not false-match.
private val routePattern = Regex(
    """\b(?iu:route|línea|line)\b\s+([A-Z0-9]+(?:-[A-Z0-9]+)*)\b""",
)

// Google Maps wraps route badges in zero-width spaces, e.g. "\u200b\u200b103\u200b", "\u200b\u200bA\u200b", or "\u200b\u200bSan Martín\u200b".
private val zwsRoutePattern = Regex(
    """\u200b+([\p{L}\p{N}]+(?:(?: +|-)[\p{L}\p{N}]+)*)\u200b+""",
    RegexOption.IGNORE_CASE,
)

// Explicit stop delimiters used in Google Maps notifications.
private val delimiterPattern = Regex(
    """(?iu:\b(?:next|siguiente)\s*:)|->|\u2192""",
)

// Middle-dot / summary fallback: e.g. "Line C-1 · 3 stops · 8 min to 5 Av".
private val summaryToStopPattern = Regex(
    """\b(?iu:(?:min(?:ute)?s?|stops?|paradas?)\s+(?:to|a|hacia))\s+""",
)

// Action phrases from real Google Maps Spanish/English notifications:
// "Camina a <Stop>", "Sube en <Destination>", "Bájate en <Stop>", "Walk to <Stop>", "Get off at <Stop>".
private val actionToStopPattern = Regex(
    """\b(?iu:(?:camina\s+a|walk\s+to|sube\s+en|b[aá]jate\s+en|get\s+off\s+at|viaja\s+hasta|viaja\s+a|ride\s+to|travel\s+to|contin[uú]a\s+hasta)\s+|(?:camina|walk)\s+\d+\s*min(?:\s*\([^)]*\))?(?:\s*\n+|\s*·\s*|\s+(?:a|to)\s+|\s+)|(?:llegar[aá]s\s+en|(?:you(?:'ll|\s+will)\s+)?arrive\s+in)\s+\d+\s*min(?:\s*\([^)]*\))?(?:\s*\n+|\s*·\s*|\s+(?:a|at)\s+|\s+))\s*""",
)
private val destinationActionPattern = Regex(
    """\b(?iu:(?:b[aá]jate\s+en|get\s+off\s+at|viaja\s+hasta|viaja\s+a|ride\s+to|travel\s+to|contin[uú]a\s+hasta)\s+|(?:llegar[aá]s\s+en|(?:you(?:'ll|\s+will)\s+)?arrive\s+in)\s+\d+\s*min(?:\s*\([^)]*\))?(?:\s*\n+|\s*·\s*|\s+(?:a|at)\s+|\s+))""",
)
private val alightActionPattern = Regex(
    """\b(?iu:b[aá]jate\s+en|get\s+off\s+at|prep[aá]rate\s+para\s+bajar|prepare\s+to\s+get\s+off)\b""",
)
private val nextStopRemainingPattern = Regex(
    """\b(?iu:next\s+stop|pr[oó]xima\s+parada|siguiente\s+parada)\b""",
)
private val parentheticalBusRoutesPattern = Regex(
    """\(\s*(\d{1,3}[A-Za-z]?)(?:\s*[-–/,]\s*\d{1,3}[A-Za-z]?)*\s*\)""",
)

// Origin station marker, e.g. "en 1 min, y 4 min · desde Castro Barros".
private val fromOriginPattern = Regex(
    """(?iu:·\s*)?\b(?iu:desde|from)\s+""",
)

private val walkingPhasePattern = Regex(
    """\b(?iu:camina\s+a|camina\s+\d+\s*min|walk\s+to|walk\s+\d+\s*min|caminar\s+a|dir[ií]gete\s+a\s+pie|llegar[aá]s\s+en\s+\d+\s*min|(?:you(?:'ll|\s+will)\s+)?arrive\s+in\s+\d+\s*min)\b""",
)

private val boardingPhasePattern = Regex(
    """\b(?iu:sube\s+en|sub[ií]\s+a|board\s+at|toma\s+la\s+l[ií]nea)\b""",
)

private val departingPhasePattern = Regex(
    """\b(?iu:sale\s+en|sale\s+ahora|a\s+la\(s\)|cada\s+\d+\s*min|departs\s+in)\b""",
)

private val transferPhasePattern = Regex(
    """\b(?iu:transbord(?:a|ar|e|o|an)|transfiere|transferencia|transfer|(?<!\b(?:sin|no|lost)\s)(?:conexi[oó]n\s+(?:con|hacia)|connection\s+(?:to|with))|connect\s+to|cambio\s+de\s+tren|cambia\s+a|change\s+trains|change\s+to)\b""",
)

private val imperativeTransferPattern = Regex(
    """\b(?iu:transbord(?:a|ar|e|an)\s+(?:a|al|hacia|en)|transbordo\s+(?:en|a|al|hacia)|transfiere\s+(?:a|al)|transferencia\s+(?:a|al|hacia)|transfer\s+(?:to|at)|connect\s+to|cambio\s+de\s+tren|cambia\s+a|change\s+trains|change\s+to|(?<!\b(?:sin|no|lost)\s)(?:conexi[oó]n\s+(?:con|hacia)|connection\s+(?:to|with)))\b""",
)

private val transferLinePattern = Regex(
    """\b(?:(?iu:transbord(?:a|ar|o|an)\s+(?:a|al|hacia)|transfiere\s+(?:a|al)|transferencia\s+(?:a|al|hacia)|transfer\s+to|conexi[oó]n\s+(?:con|hacia)|connect\s+to|connection\s+to|change\s+(?:trains\s+)?to|cambio\s+de\s+tren\s+(?:a|al))\s+(?:(?iu:the|la|el)\s+)?(?:(?iu:line|route|l[ií]nea|subway|subte|tren|train|bus|colectivo)\s+)?|\b(?iu:a|al|to|con|hacia)\s+(?:(?iu:the|la|el)\s+)?(?iu:line|route|l[ií]nea|subway|subte|tren|train|bus|colectivo)\s+)\u200b*([A-Z0-9]+(?:-[A-Z0-9]+)*|San\s+Mart[ií]n|Belgrano\s+(?:Norte|Sur)|Tren\s+de\s+la\s+Costa|Sarmiento|Mitre|Roca|Urquiza|Premetro)\b""",
)

private val transferStopTriggerPattern = Regex(
    """\b(?iu:(?:transbord(?:a|ar|o|an)|transfiere|transferencia|transfer|(?<!\b(?:sin|no|lost)\s)(?:conexi[oó]n|connection)|connect|cambi(?:o|a)|change)[^·•|,;!?]+?)\b(?iu:en|at)\s+""",
)

private val transferStopLeadingPattern = Regex(
    """(?m)^\s*(?iu:en|at)\s+""",
)

private val transferLineConnectorPattern = Regex(
    """\b(?iu:hacia|towards|a\s+(?:la\s+)?l[ií]nea|to\s+(?:the\s+)?(?:line|subway|route)|a\s+tren|to\s+train)\b""",
)

// Tokenizes stop names supporting digits, &, -, ', ’, ., _, and accented letters.
private val tokenPattern = Regex(
    """[&-]|[\p{L}\p{N}_°º]+(?:['’._-][\p{L}\p{N}_°º]+)*\.?""",
)

private val afterStopBoundaryPattern = Regex(
    """[\n,;·•|!?]""",
)

private val whitespacePattern = Regex("""\s+""")
private val trailingPunctuationPattern = Regex("""[.,;:!?]+$""")

private val appBoilerplateLinePattern = Regex(
    """^(?:google\s+maps|maps\s+navigation|sin\s+conexi[oó]n|no\s+connection)$""",
    RegexOption.IGNORE_CASE,
)

// Specific arrival phrases take precedence over navigating indicators so
// navigating texts mentioning "destination" (e.g. "Proceed to your destination
// in 3 stops") are not misclassified as ARRIVED.
private val arrivalPhrases = listOf(
    "have arrived",
    "has llegado",
    "arrived at",
    "llegado a",
)

private val navigatingIndicators = listOf(
    "navigat",
    "proceed",
    "continue",
    "head",
    "go to",
    "now arriving at",
    "next:",
    "siguiente:",
    "stops",
    "paradas",
    "camina a",
    "walk to",
    "sube en",
    "bájate en",
    "bajate en",
    "get off at",
    "sale en",
    "sale ahora",
    "viaja hasta",
    "viaja a",
    "ride to",
    "travel to",
    "continúa hasta",
    "continua hasta",
    "camina ",
    "walk ",
    "llegarás en",
    "llegaras en",
    "arrive in",
    "next stop",
    "próxima parada",
    "proxima parada",
    "siguiente parada",
)

// Lowercase particles that belong inside a multi-word stop name.
private val nameParticles = setOf(
    "de", "del", "der", "den", "di", "do", "du",
    "el", "la", "las", "le", "les", "los",
    "y", "e", "x", "o",
    "von", "van",
)

// Common abbreviations whose trailing period does not terminate a stop name.
private val stopAbbreviations = setOf(
    "st", "av", "avda", "ave", "dr", "dra", "mt", "ft", "pl", "pza", "rd", "sq",
    "blvd", "bv", "bvard", "boul", "prof", "sr", "sra", "sta", "sto", "ntra",
    "gral", "cnel", "pte", "pres", "tte", "sgto", "ing", "diag", "pje",
    "int", "gdor", "mons", "cap", "alte", "brig", "com", "est",
)

private fun isSentenceEndingToken(token: String): Boolean {
    if (!token.endsWith('.')) return false
    val stem = token.dropLast(1)
    if (stem.length <= 1) return false
    return !stopAbbreviations.contains(stem.lowercase())
}

private fun firstInt(pattern: Regex, text: String): Int? {
    val match = pattern.find(text) ?: return null
    return match.groupValues.getOrNull(1)?.toIntOrNull()
}

private fun firstGroup(pattern: Regex, text: String): String? {
    val match = pattern.find(text) ?: return null
    val value = match.groupValues.getOrNull(1)?.trim() ?: return null
    return value.ifEmpty { null }
}

private fun isWordLikeToken(token: String): Boolean =
    token != "&" && token != "-"

private fun isLeadingStartToken(token: String): Boolean {
    if (!isWordLikeToken(token)) return false
    val first = token.firstOrNull() ?: return false
    return first.isUpperCase() || first.isDigit()
}

private fun isAcceptableInnerToken(token: String): Boolean {
    if (!isWordLikeToken(token)) return true
    val first = token.firstOrNull() ?: return false
    if (first.isUpperCase() || first.isDigit()) return true
    return nameParticles.contains(token.lowercase())
}

private fun finalizeStopTokens(tokens: MutableList<String>): String? {
    while (tokens.isNotEmpty() && (!isWordLikeToken(tokens.first()) || tokens.first().firstOrNull()?.isLowerCase() == true)) {
        tokens.removeAt(0)
    }
    while (tokens.isNotEmpty() && (!isWordLikeToken(tokens.last()) || tokens.last().firstOrNull()?.isLowerCase() == true)) {
        tokens.removeAt(tokens.lastIndex)
    }
    if (tokens.isEmpty()) return null
    val joined = whitespacePattern.replace(tokens.joinToString(" "), " ").trim()
    val cleaned = trailingPunctuationPattern.replace(joined, "").trim()
    if (cleaned.isEmpty() || cleaned.none { it.isLetter() }) return null
    return cleaned
}

private fun leadingStopName(text: String): String? {
    val tokens = tokenPattern.findAll(text).map { it.value }.toList()
    val taken = mutableListOf<String>()
    for (token in tokens) {
        if (taken.isEmpty()) {
            if (!isLeadingStartToken(token)) break
            taken.add(token)
        } else {
            if (!isAcceptableInnerToken(token)) break
            if (!isWordLikeToken(token) && !isWordLikeToken(taken.last())) break
            taken.add(token)
        }
        if (isSentenceEndingToken(token)) break
    }
    return finalizeStopTokens(taken)
}

private fun trailingStopName(text: String): String? {
    val tokens = tokenPattern.findAll(text).map { it.value }.toList()
    val taken = mutableListOf<String>()
    for (token in tokens.reversed()) {
        if (taken.isEmpty()) {
            if (!isLeadingStartToken(token)) break
            taken.add(token)
        } else {
            if (isSentenceEndingToken(token)) break
            if (!isAcceptableInnerToken(token)) break
            if (!isWordLikeToken(token) && !isWordLikeToken(taken.last())) break
            taken.add(token)
        }
    }
    if (taken.isEmpty()) return null
    taken.reverse()
    return finalizeStopTokens(taken)
}

private fun sliceBeforeTransferMetadata(text: String): String {
    val cutPoints = listOfNotNull(
        afterStopBoundaryPattern.find(text)?.range?.first,
        remainingStopsPattern.find(text)?.range?.first,
        etaPattern.find(text)?.range?.first,
        delimiterPattern.find(text)?.range?.first,
        transferLineConnectorPattern.find(text)?.range?.first,
    )
    val end = cutPoints.minOrNull() ?: text.length
    return text.substring(0, end)
}

private fun transferStopFrom(text: String): String? {
    for (match in transferStopTriggerPattern.findAll(text)) {
        val after = text.substring(match.range.last + 1)
        val extracted = leadingStopName(sliceBeforeTransferMetadata(after))
        if (extracted != null) return extracted
    }
    for (leadingMatch in transferStopLeadingPattern.findAll(text)) {
        val after = text.substring(leadingMatch.range.last + 1)
        val extracted = leadingStopName(sliceBeforeTransferMetadata(after))
        if (extracted != null) return extracted
    }
    return null
}

private fun transferLineFrom(text: String, combined: String, routeLine: String?): String? {
    val unzws = combined.replace("\u200b", "")
    val direct = firstGroup(transferLinePattern, unzws) ?: firstGroup(transferLinePattern, text)
    if (direct != null) return direct

    val zwsBadge = firstGroup(zwsRoutePattern, combined)
    if (zwsBadge != null) return zwsBadge

    return routeLine
}

private fun sliceBeforeMetadata(text: String): String {
    val cutPoints = listOfNotNull(
        afterStopBoundaryPattern.find(text)?.range?.first,
        remainingStopsPattern.find(text)?.range?.first,
        etaPattern.find(text)?.range?.first,
        routePattern.find(text)?.range?.first,
        delimiterPattern.find(text)?.range?.first,
    )
    val end = cutPoints.minOrNull() ?: text.length
    return text.substring(0, end)
}

private fun nextStopFrom(text: String): String? {
    val delimiter = delimiterPattern.find(text)
    if (delimiter != null) {
        val after = text.substring(delimiter.range.last + 1)
        return leadingStopName(sliceBeforeMetadata(after))
    }
    val summaryTo = summaryToStopPattern.find(text)
    if (summaryTo != null) {
        val after = text.substring(summaryTo.range.last + 1)
        return leadingStopName(sliceBeforeMetadata(after))
    }
    val actionTo = actionToStopPattern.find(text) ?: return null
    val after = text.substring(actionTo.range.last + 1)
    return leadingStopName(sliceBeforeMetadata(after))
}

private fun stripBoilerplateLines(text: String): String =
    text.lines()
        .filterNot { appBoilerplateLinePattern.matches(it.trim()) }
        .joinToString("\n")

private fun currentStopFrom(text: String): String? {
    val delimiter = delimiterPattern.find(text)
    val candidateRaw = if (delimiter != null) {
        text.substring(0, delimiter.range.first)
    } else {
        val fromOrigin = fromOriginPattern.find(text)
        if (fromOrigin != null) {
            val after = text.substring(fromOrigin.range.last + 1)
            return leadingStopName(sliceBeforeMetadata(after))
        }
        val summaryTo = summaryToStopPattern.find(text)
        if (summaryTo != null) {
            val cutAt = listOfNotNull(
                remainingStopsPattern.find(text)?.range?.first,
                etaPattern.find(text)?.range?.first,
                summaryTo.range.first,
            ).minOrNull() ?: summaryTo.range.first
            text.substring(0, cutAt)
        } else {
            if (actionToStopPattern.containsMatchIn(text)) return null
            text
        }
    }
    val withoutBoilerplate = stripBoilerplateLines(candidateRaw)
    val withoutRoute = routePattern.replace(withoutBoilerplate, " ")
    return trailingStopName(withoutRoute)
}

private fun resolveStatus(text: String): NavigationStatus {
    val lower = text.lowercase()
    if (arrivalPhrases.any { lower.contains(it) }) return NavigationStatus.ARRIVED
    if (transferPhasePattern.containsMatchIn(text) ||
        navigatingIndicators.any { lower.contains(it) } ||
        remainingStopsPattern.containsMatchIn(text)
    ) {
        return NavigationStatus.NAVIGATING
    }
    return NavigationStatus.IDLE
}

private fun resolveLegPhase(text: String, remainingStops: Int): TransitLegPhase {
    if (remainingStops > 0) {
        if (imperativeTransferPattern.containsMatchIn(text)) return TransitLegPhase.TRANSFER
        if (walkingPhasePattern.containsMatchIn(text)) return TransitLegPhase.WALKING
        return TransitLegPhase.RIDING
    }
    if (transferPhasePattern.containsMatchIn(text)) return TransitLegPhase.TRANSFER
    if (walkingPhasePattern.containsMatchIn(text)) return TransitLegPhase.WALKING
    if (remainingStops < 0 && (boardingPhasePattern.containsMatchIn(text) || departingPhasePattern.containsMatchIn(text))) {
        return TransitLegPhase.BOARDING
    }
    return TransitLegPhase.RIDING
}

fun parse(rawText: String?, bigText: String? = null): TransitData {
    val combined = listOf(rawText, bigText)
        .filter { !it.isNullOrBlank() }
        .joinToString("\n")
    if (combined.isBlank()) return TransitData()

    val zwsRoute = firstGroup(zwsRoutePattern, combined)
    val rawCleanText = zwsRoutePattern.replace(combined, " ").replace("\u200b", "")
    val parentheticalRoute = firstGroup(parentheticalBusRoutesPattern, rawCleanText)
    val text = parentheticalBusRoutesPattern.replace(rawCleanText, " ")
        .replace(Regex("""[ \t]{2,}"""), " ")
        .trim()
    val routeLine = firstGroup(routePattern, text) ?: zwsRoute ?: parentheticalRoute
    val parsedRemainingStops = firstInt(remainingStopsPattern, text) ?: -1
    val remainingStops = if (parsedRemainingStops < 0 && nextStopRemainingPattern.containsMatchIn(text)) {
        1
    } else {
        parsedRemainingStops
    }
    val etaMinutes = firstInt(etaPattern, text)
    val legPhase = resolveLegPhase(text, remainingStops)

    val isTransfer = legPhase == TransitLegPhase.TRANSFER
    val transferLine = if (isTransfer) transferLineFrom(text, combined, routeLine) else null
    val transferStop = if (isTransfer) transferStopFrom(text) else null
    val transferEta = if (isTransfer) etaMinutes else null
    val transferColor = transferLine?.let { TransitLineColors.resolveRouteColorArgb(it, null) }

    val currentStop = currentStopFrom(text)
    val nextStop = nextStopFrom(text) ?: if (isTransfer) transferStop else null
    val effectiveRouteLine = routeLine ?: transferLine
    val effectiveRouteColor = transferColor ?: effectiveRouteLine?.let { TransitLineColors.resolveRouteColorArgb(it, null) }

    val resolvedStatus = resolveStatus(text)
    val resolvedDestinationStop = if (
        resolvedStatus == NavigationStatus.NAVIGATING &&
        destinationActionPattern.containsMatchIn(text)
    ) {
        nextStop
    } else {
        null
    }
    val isAlight = alightActionPattern.containsMatchIn(text) ||
        (remainingStops == 1 && legPhase == TransitLegPhase.RIDING)

    return TransitData(
        routeLine = effectiveRouteLine,
        currentStop = currentStop,
        nextStop = nextStop,
        destinationStop = resolvedDestinationStop,
        remainingStops = remainingStops,
        etaMinutes = etaMinutes,
        isAlightWarning = isAlight,
        status = resolvedStatus,
        legPhase = legPhase,
        routeColorArgb = effectiveRouteColor,
        transferLine = transferLine,
        transferStop = transferStop,
        transferEtaMinutes = transferEta,
        transferLineColorArgb = transferColor,
    )
}

object TransitDataParser {
    fun parse(rawText: String?, bigText: String? = null): TransitData =
        com.mapscoms.shared.parser.parse(rawText, bigText)
}
