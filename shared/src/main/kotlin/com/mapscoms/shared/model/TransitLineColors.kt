package com.mapscoms.shared.model

import java.text.Normalizer
import kotlin.math.max
import kotlin.math.min

/**
 * Resolves official CABA public transit line colors and ordered Subte stop lists,
 * with fallback to colors extracted from Android notifications.
 */
object TransitLineColors {
    const val DEFAULT_TRANSIT_COLOR_ARGB: Int = 0xFF38BDF8.toInt()

    private val linePrefixPattern = Regex(
        """^(?:(?:L[IÍ]NEA|LINEA|LINE|SUBTE|COLECTIVO|BUS|RAMAL|FERROCARRIL|FFCC|TREN(?!\s+DE\s+LA\s+COSTA))\s+)+"""
    )

    private val combiningMarksPattern = Regex("""\p{InCombiningDiacriticalMarks}+""")

    private val subtePinnedLines = setOf("A", "B", "C", "D", "E", "H", "P", "PM", "PREMETRO")

    private val cpmColorPalette: Map<String, Int> = mapOf(
        // Trenes AMBA
        "SARMIENTO" to 0xFF0099DB.toInt(),
        "MITRE" to 0xFF0072CE.toInt(),
        "ROCA" to 0xFF009A66.toInt(),
        "SAN MARTIN" to 0xFFEF6C00.toInt(),
        "SAN MARTÍN" to 0xFFEF6C00.toInt(),
        "BELGRANO NORTE" to 0xFFE11D48.toInt(),
        "BELGRANO SUR" to 0xFF65A30D.toInt(),
        "URQUIZA" to 0xFFEAB308.toInt(),
        "TREN DE LA COSTA" to 0xFF06B6D4.toInt(),
        // Subte CABA & Premetro
        "A" to 0xFF00AEDB.toInt(),  // Celeste
        "B" to 0xFFEE1B2E.toInt(),  // Rojo
        "C" to 0xFF0167B2.toInt(),  // Azul
        "D" to 0xFF008067.toInt(),  // Verde
        "E" to 0xFF6C207E.toInt(),  // Violeta
        "H" to 0xFFFFD100.toInt(),  // Amarillo
        "P" to 0xFFF58220.toInt(),  // Premetro Naranja
        "PM" to 0xFFF58220.toInt(),
        // Colectivos CABA
        "5" to 0xFFE53935.toInt(),
        "7" to 0xFF1E88E5.toInt(),
        "8" to 0xFF3B82F6.toInt(),
        "12" to 0xFFD32F2F.toInt(),
        "24" to 0xFFE53935.toInt(),
        "26" to 0xFF43A047.toInt(),
        "29" to 0xFF1976D2.toInt(),
        "39" to 0xFF8D6E63.toInt(),
        "60" to 0xFFFBC02D.toInt(),
        "68" to 0xFF1E88E5.toInt(),
        "86" to 0xFF3B82F6.toInt(),
        "103" to 0xFFE53935.toInt(),
        "105" to 0xFFD32F2F.toInt(),
        "109" to 0xFFFB8C00.toInt(),
        "129" to 0xFF39D300.toInt(),
        "129-10" to 0xFF39D300.toInt(),
        "129-19" to 0xFF39D300.toInt(),
        "132" to 0xFFE53935.toInt(),
        "152" to 0xFFE53935.toInt(),
        "197" to 0xFF39D300.toInt()
    )

    private val subteLines: Map<String, List<String>> = mapOf(
        "A" to listOf(
            "Plaza de Mayo", "Perú", "Piedras", "Lima", "Saenz Peña",
            "Congreso", "Pasco", "Alberti", "Plaza Miserere", "Loria",
            "Castro Barros", "Río de Janeiro", "Acoyte", "Primera Junta",
            "Puán", "Carabobo", "San José de Flores", "San Pedrito"
        ),
        "B" to listOf(
            "Leandro N. Alem", "Florida", "Carlos Pellegrini", "Uruguay",
            "Callao", "Pasteur - AMIA", "Pueyrredón", "Carlos Gardel",
            "Medrano", "Ángel Gallardo", "Malabia - Osvaldo Pugliese",
            "Dorrego", "Federico Lacroze", "Tronador - Villa Ortúzar",
            "De los Incas - Parque Chas", "Echeverría", "Juan Manuel de Rosas"
        ),
        "C" to listOf(
            "Retiro", "General San Martín", "Lavalle", "Diagonal Norte",
            "Avenida de Mayo", "Moreno", "Independencia", "San Juan",
            "Constitución"
        ),
        "D" to listOf(
            "Catedral", "9 de Julio", "Tribunales", "Callao",
            "Facultad de Medicina", "Pueyrredón", "Agüero", "Bulnes",
            "Scalabrini Ortiz", "Plaza Italia", "Palermo",
            "Ministro Carranza", "Olleros", "José Hernández",
            "Juramento", "Congreso de Tucumán"
        ),
        "E" to listOf(
            "Retiro", "Catalinas", "Correo Central", "Bolívar",
            "Belgrano", "Independencia", "San José", "Entre Ríos",
            "Pichincha", "Jujuy", "General Urquiza", "Boedo",
            "Avenida La Plata", "José María Moreno", "Emilio Mitre",
            "Medalla Milagrosa", "Varela", "Plaza de los Virreyes"
        ),
        "H" to listOf(
            "Facultad de Derecho", "Las Heras", "Santa Fe", "Córdoba",
            "Corrientes", "Once - 30 de Diciembre", "Venezuela",
            "Humberto 1º", "Inclán", "Caseros", "Parque Patricios",
            "Hospitales"
        )
    )

    fun normalizeRouteLine(routeLine: String?): String {
        val cleaned = routeLine?.trim()?.uppercase().orEmpty()
        return linePrefixPattern.replace(cleaned, "").trim()
    }

    private fun stripAccents(value: String): String {
        return Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(combiningMarksPattern, "")
    }

    private fun lookupPaletteColor(normalizedLine: String): Int? {
        if (normalizedLine.isEmpty()) return null
        val accentless = stripAccents(normalizedLine)
        return cpmColorPalette[normalizedLine]
            ?: cpmColorPalette[accentless]
            ?: normalizedLine.substringBefore('-').takeIf { it != normalizedLine }?.let { base ->
                cpmColorPalette[base] ?: cpmColorPalette[stripAccents(base)]
            }
    }

    fun resolveRouteColorArgb(routeLine: String?, notificationColorArgb: Int? = null): Int {
        val normalized = normalizeRouteLine(routeLine)
        val accentless = stripAccents(normalized)

        // Subte CABA has iconic fixed colors; Google Maps sometimes emits a generic yellow transit icon.
        if (accentless in subtePinnedLines) {
            lookupPaletteColor(normalized)?.let { return it }
        }

        // For buses, AMBA trains, and other lines, prefer the live badge/icon color from the notification.
        if (notificationColorArgb != null && notificationColorArgb != 0) {
            return ensureReadableOnBlack(notificationColorArgb)
        }

        lookupPaletteColor(normalized)?.let { return it }
        return DEFAULT_TRANSIT_COLOR_ARGB
    }

    fun findMatchingStopIndex(stops: List<String>, target: String?): Int {
        if (stops.isEmpty() || target.isNullOrBlank()) return -1
        return findBestStationIndex(stops, target) ?: -1
    }

    private data class DisplayAbbreviationRule(
        val pattern: Regex,
        val replacement: String,
    )

    private val trailingRouteCodePattern = Regex("""\s*\([0-9\s\-–/,]+\)\s*$""")
    private val trailingBareRouteListPattern = Regex("""\s+\d{1,3}(?:\s*[-–/]\s*\d{1,3})+\s*$""")
    private val trailingPlatformPattern = Regex(
        """\s*[-–·]?\s*(?:Plataforma|And[eé]n)\s+[A-Za-z0-9]+\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val invertedAddressPattern = Regex(
        """^(\d{1,5})\s+(?!de\b|del\b)(.+?)(?:,)?\s+(Avenida|Av\.?|Boulevard|Bulevar|Bv\.?|Blvd\.?|Diagonal|Diag\.?|Pasaje|Pje\.?|Autopista|Aut\.?|Calle)\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val surnameFirstYrigoyenPattern = Regex(
        """\bYrigoyen,?\s+Hip[oó]lito\b""",
        RegexOption.IGNORE_CASE,
    )
    private val repeatedDotsPattern = Regex("""\.{2,}""")
    private val multiSpacePattern = Regex("""\s+""")

    private val displayAbbreviationRules = listOf(
        DisplayAbbreviationRule(Regex("""\bTeniente\s+General\b""", RegexOption.IGNORE_CASE), "Tte. Gral."),
        DisplayAbbreviationRule(Regex("""\bPresidente\s+Juan\s+Domingo\s+Per[oó]n\b""", RegexOption.IGNORE_CASE), "Pres. Perón"),
        DisplayAbbreviationRule(Regex("""\bNuestra\s+Se[ñn]ora\b""", RegexOption.IGNORE_CASE), "Ntra. Sra."),
        DisplayAbbreviationRule(Regex("""\bAvenidas?\b""", RegexOption.IGNORE_CASE), "Av."),
        DisplayAbbreviationRule(Regex("""\bAvdas?\.?""", RegexOption.IGNORE_CASE), "Av."),
        DisplayAbbreviationRule(Regex("""\bBoulevar(?:d|e)?s?\b|\bBoulebard\b|\bBulevar(?:d|es)?\b|\bBvard\.?|\bBoul\.?|\bBlvd\.?|\bBv\.?""", RegexOption.IGNORE_CASE), "Bv."),
        DisplayAbbreviationRule(Regex("""\bDiagonal\b""", RegexOption.IGNORE_CASE), "Diag."),
        DisplayAbbreviationRule(Regex("""\bPasaje\b""", RegexOption.IGNORE_CASE), "Pje."),
        DisplayAbbreviationRule(Regex("""\bGeneral\b""", RegexOption.IGNORE_CASE), "Gral."),
        DisplayAbbreviationRule(Regex("""\bCoronel\b""", RegexOption.IGNORE_CASE), "Cnel."),
        DisplayAbbreviationRule(Regex("""\bPresidente\b""", RegexOption.IGNORE_CASE), "Pres."),
        DisplayAbbreviationRule(Regex("""\bTeniente\b""", RegexOption.IGNORE_CASE), "Tte."),
        DisplayAbbreviationRule(Regex("""\bSargento\b""", RegexOption.IGNORE_CASE), "Sgto."),
        DisplayAbbreviationRule(Regex("""\bCapit[aá]n\b""", RegexOption.IGNORE_CASE), "Cap."),
        DisplayAbbreviationRule(Regex("""\bAlmirante\b""", RegexOption.IGNORE_CASE), "Alte."),
        DisplayAbbreviationRule(Regex("""\bBrigadier\b""", RegexOption.IGNORE_CASE), "Brig."),
        DisplayAbbreviationRule(Regex("""\bComodoro\b""", RegexOption.IGNORE_CASE), "Com."),
        DisplayAbbreviationRule(Regex("""\bDoctor\b""", RegexOption.IGNORE_CASE), "Dr."),
        DisplayAbbreviationRule(Regex("""\bDoctora\b""", RegexOption.IGNORE_CASE), "Dra."),
        DisplayAbbreviationRule(Regex("""\bIngenier[oa]\b""", RegexOption.IGNORE_CASE), "Ing."),
        DisplayAbbreviationRule(Regex("""\bIntendente\b""", RegexOption.IGNORE_CASE), "Int."),
        DisplayAbbreviationRule(Regex("""\bGobernador\b""", RegexOption.IGNORE_CASE), "Gdor."),
        DisplayAbbreviationRule(Regex("""\bMonse[ñn]or\b""", RegexOption.IGNORE_CASE), "Mons."),
        DisplayAbbreviationRule(Regex("""\bPresb[ií]tero\b""", RegexOption.IGNORE_CASE), "Pbro."),
        DisplayAbbreviationRule(Regex("""\bProfesor(?:a)?\b""", RegexOption.IGNORE_CASE), "Prof."),
        DisplayAbbreviationRule(Regex("""\bEstaci[oó]n\b""", RegexOption.IGNORE_CASE), "Est."),
        DisplayAbbreviationRule(Regex("""\bHip[oó]lito\s+Yrigoyen\b""", RegexOption.IGNORE_CASE), "H. Yrigoyen"),
        DisplayAbbreviationRule(Regex("""\bJos[eé]\s+Mar[ií]a\s+Moreno\b""", RegexOption.IGNORE_CASE), "J. M. Moreno"),
        DisplayAbbreviationRule(Regex("""\bY\b"""), "y"),
    )

    fun shortenStopName(name: String?): String? {
        if (name.isNullOrBlank()) return name
        var shortened = name.trim()
            .replace(trailingRouteCodePattern, "")
            .replace(trailingBareRouteListPattern, "")
            .replace(trailingPlatformPattern, "")
            .trim()
        val invertedMatch = invertedAddressPattern.matchEntire(shortened)
        if (invertedMatch != null) {
            val number = invertedMatch.groupValues[1]
            val streetBody = invertedMatch.groupValues[2].trim()
            val rawType = invertedMatch.groupValues[3]
            val streetType = if (rawType.equals("Av", ignoreCase = true)) "Av." else rawType
            shortened = "$streetType $streetBody $number"
        }
        shortened = surnameFirstYrigoyenPattern.replace(shortened, "Hipólito Yrigoyen")
        for (rule in displayAbbreviationRules) {
            shortened = rule.pattern.replace(shortened, rule.replacement)
        }
        return shortened
            .replace(repeatedDotsPattern, ".")
            .replace(multiSpacePattern, " ")
            .trim()
    }

    fun ensureReadableOnBlack(argb: Int): Int {
        val r = ((argb ushr 16) and 0xFF) / 255f
        val g = ((argb ushr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val luminance = 0.2126f * r + 0.7152f * g + 0.0722f * b
        if (luminance >= 0.32f) {
            return argb or 0xFF000000.toInt()
        }
        val maxChannel = max(r, max(g, b))
        if (maxChannel < 0.05f) {
            return DEFAULT_TRANSIT_COLOR_ARGB
        }
        val boost = max(0.32f / max(luminance, 0.05f), 1.0f)
        val nr = min(1f, r * boost * 0.85f + 0.15f)
        val ng = min(1f, g * boost * 0.85f + 0.15f)
        val nb = min(1f, b * boost * 0.85f + 0.15f)
        val ri = (nr * 255f).toInt().coerceIn(0, 255)
        val gi = (ng * 255f).toInt().coerceIn(0, 255)
        val bi = (nb * 255f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
    }

    private val transitLineBranches: Map<String, List<List<String>>> = mapOf(
        "SARMIENTO" to listOf(
            // Once - Moreno
            listOf(
                "Once", "Caballito", "Flores", "Floresta", "Villa Luro", "Liniers",
                "Ciudadela", "Ramos Mejía", "Haedo", "Morón", "Castelar", "Ituzaingó",
                "San Antonio de Padua", "Merlo", "Paso del Rey", "Moreno",
            ),
            // Moreno - Mercedes
            listOf(
                "Moreno", "La Reja", "Francisco Álvarez", "Ing. Pablo Marín", "Las Malvinas",
                "General Rodríguez", "La Fraternidad", "Lezica y Torrezuri", "Universidad de Luján",
                "Luján", "Jáuregui", "Olivera", "Gowland", "Mercedes",
            ),
            // Merlo - Lobos
            listOf(
                "Merlo", "Km. 34,5", "Agustín Ferrari", "Mariano Acosta", "Marcos Paz",
                "Villars", "Gral. Hornos", "General Las Heras", "Speratti", "Zapiola",
                "Empalme Lobos", "Lobos",
            ),
        ),
        "MITRE" to listOf(
            // Retiro - Tigre
            listOf(
                "Retiro", "Lisandro de la Torre", "Belgrano C", "Núñez", "Rivadavia",
                "Vicente López", "Olivos", "La Lucila", "Martínez", "Acassuso", "San Isidro",
                "Beccar", "Victoria", "Virreyes", "San Fernando", "Carupá", "Tigre",
            ),
            // Retiro - José León Suárez
            listOf(
                "Retiro", "3 de Febrero", "Carranza", "Colegiales", "Belgrano R", "Drago",
                "Urquiza", "Pueyrredón", "Miguelete", "San Martín", "San Andrés", "Malaver",
                "Villa Ballester", "Chilavert", "José León Suárez",
            ),
            // Retiro - Bartolomé Mitre
            listOf(
                "Retiro", "3 de Febrero", "Carranza", "Colegiales", "Belgrano R", "Coghlan",
                "Saavedra", "J. B. Justo", "Florida", "Cetrángolo", "Bartolomé Mitre",
            ),
        ),
        "ROCA" to listOf(
            // Constitución - Ezeiza - Cañuelas
            listOf(
                "Plaza Constitución", "Hipólito Yrigoyen", "Darío Santillán y Maximiliano Kosteki",
                "Gerli", "Lanús", "Remedios de Escalada", "Banfield", "Lomas de Zamora",
                "Temperley", "Turdera", "Llavallol", "Luis Guillón", "Monte Grande", "El Jagüel",
                "Ezeiza", "Unión Ferroviaria", "Tristán Suárez", "Spegazzini", "Máximo Paz",
                "Casares", "Petión", "Kloosterman", "Levene", "Cañuelas",
            ),
            // Constitución - Alejandro Korn
            listOf(
                "Plaza Constitución", "Hipólito Yrigoyen", "Darío Santillán y Maximiliano Kosteki",
                "Gerli", "Lanús", "Remedios de Escalada", "Banfield", "Lomas de Zamora",
                "Temperley", "Adrogué", "Burzaco", "Longchamps", "Glew", "Guernica", "Alejandro Korn",
            ),
            // Constitución - La Plata (vía Quilmes)
            listOf(
                "Plaza Constitución", "Hipólito Yrigoyen", "Darío Santillán y Maximiliano Kosteki",
                "Sarandí", "Villa Domínico", "Wilde", "Don Bosco", "Bernal", "Quilmes",
                "Ezpeleta", "Berazategui", "Plátanos", "Hudson", "Pereyra", "Villa Elisa",
                "City Bell", "Gonnet", "Ringuelet", "Tolosa", "La Plata",
            ),
            // Constitución - Bosques (vía Temperley)
            listOf(
                "Plaza Constitución", "Hipólito Yrigoyen", "Darío Santillán y Maximiliano Kosteki",
                "Gerli", "Lanús", "Remedios de Escalada", "Banfield", "Lomas de Zamora",
                "Temperley", "José Mármol", "Rafael Calzada", "Claypole", "Ardigó",
                "Florencio Varela", "Zeballos", "Bosques",
            ),
            // Constitución - Bosques (vía Quilmes)
            listOf(
                "Plaza Constitución", "Hipólito Yrigoyen", "Darío Santillán y Maximiliano Kosteki",
                "Sarandí", "Villa Domínico", "Wilde", "Don Bosco", "Bernal", "Quilmes",
                "Ezpeleta", "Berazategui", "Villa España", "Ranelagh", "Sourigues", "Bosques",
            ),
        ),
        "SAN MARTIN" to listOf(
            listOf(
                "Retiro", "Palermo", "Villa Crespo", "La Paternal", "Villa del Parque", "Devoto",
                "Sáenz Peña", "Santos Lugares", "Caseros", "El Palomar", "Hurlingham",
                "William Morris", "Bella Vista", "Muñiz", "San Miguel", "José C. Paz",
                "Sol y Verde", "Presidente Derqui", "Villa Astolfi", "Pilar", "Manzanares",
                "Dr. Domingo Cabred",
            ),
        ),
        "BELGRANO NORTE" to listOf(
            listOf(
                "Retiro", "Saldías", "Ciudad Universitaria", "Aristóbulo del Valle", "Padilla",
                "Florida", "Munro", "Carapachay", "Villa Adelina", "Boulogne Sur Mer",
                "Vicealmirante Montes", "Don Torcuato", "Adolfo Sourdeaux", "Villa de Mayo",
                "Los Polvorines", "Ingeniero Pablo Nogués", "Grand Bourg", "Tierras Altas",
                "Tortuguitas", "Manuel Alberti", "Del Viso", "Villa Rosa",
            ),
        ),
        "BELGRANO SUR" to listOf(
            // Sáenz - González Catán - Marcos Paz
            listOf(
                "Dr. Antonio Sáenz", "Villa Soldati", "Presidente Illia", "Villa Lugano",
                "Villa Madero", "Marinos del Fournier", "Tapiales", "Ingeniero Castello",
                "Querandí", "Laferrere", "María Eva Duarte", "Independencia", "González Catán",
                "20 de Junio", "Marcos Paz",
            ),
            // Sáenz - Marinos del Crucero General Belgrano
            listOf(
                "Dr. Antonio Sáenz", "Villa Soldati", "Presidente Illia", "Villa Lugano",
                "Villa Madero", "Marinos del Fournier", "Tapiales", "Aldo Bonzi",
                "Sánchez de Mendeville", "José Ingenieros", "Justo Villegas", "Isidro Casanova",
                "Rafael Castillo", "Merlo Gómez", "Libertad", "Marinos del Crucero General Belgrano",
            ),
        ),
        "URQUIZA" to listOf(
            listOf(
                "Federico Lacroze", "José Artigas", "Pedro N. Arata", "Francisco Beiró",
                "El Libertador", "Antonio Devoto", "Coronel Francisco Lynch", "Fernández Moreno",
                "Lourdes", "Tropezón", "José María Bosch", "Martín Coronado", "Pablo Podestá",
                "Jorge Newbery", "Rubén Darío", "Ejército de los Andes", "Juan B. de La Salle",
                "Sargento Barrufaldi", "Capitán Lozano", "Teniente Agneta", "Campo de Mayo",
                "Sargento Cabral", "General Lemos",
            ),
        ),
        "TREN DE LA COSTA" to listOf(
            listOf(
                "Avenida Maipú", "Borges", "Libertador", "Anchorena", "Barrancas",
                "San Isidro R", "Punta Chica", "Marina Nueva", "San Fernando R",
                "Canal", "Delta",
            ),
        ),
    )

    private fun findBestStationIndex(stations: List<String>, target: String?): Int? {
        if (stations.isEmpty() || target.isNullOrBlank()) return null
        val normalizedTarget = normalizeStation(target)
        if (normalizedTarget.isNotEmpty()) {
            val exactIdx = stations.indexOfFirst { normalizeStation(it) == normalizedTarget }
            if (exactIdx >= 0) return exactIdx
        }
        return findStationIndex(stations, target)
    }

    fun resolveSubteStops(
        routeLine: String?,
        fromStop: String?,
        toStop: String?
    ): List<String> {
        val normalizedLine = normalizeRouteLine(routeLine)
        val accentlessLine = stripAccents(normalizedLine)
        val candidateBranches = transitLineBranches[normalizedLine]
            ?: transitLineBranches[accentlessLine]
            ?: (subteLines[normalizedLine] ?: subteLines[accentlessLine])?.let(::listOf)
            ?: return emptyList()
        val matched = candidateBranches.firstNotNullOfOrNull { branch ->
            val fromIdx = findBestStationIndex(branch, fromStop) ?: return@firstNotNullOfOrNull null
            val toIdx = findBestStationIndex(branch, toStop) ?: return@firstNotNullOfOrNull null
            Triple(branch, fromIdx, toIdx)
        } ?: return emptyList()
        val (fullLine, fromIdx, toIdx) = matched

        val slice = if (fromIdx <= toIdx) {
            fullLine.subList(fromIdx, toIdx + 1)
        } else {
            fullLine.subList(toIdx, fromIdx + 1).reversed()
        }

        // Subte Line A one-way stations: Alberti is skipped heading toward Plaza de Mayo;
        // Pasco is skipped heading toward San Pedrito.
        return if (normalizedLine == "A") {
            if (fromIdx > toIdx) {
                slice.filterNot { it == "Alberti" && !matchesStation(it, fromStop) && !matchesStation(it, toStop) }
            } else {
                slice.filterNot { it == "Pasco" && !matchesStation(it, fromStop) && !matchesStation(it, toStop) }
            }
        } else {
            slice
        }
    }

    /**
     * Resolves route line and upcoming stop slice using [destinationStop] and [remainingStops]
     * when Google Maps omits intermediate station names or line badges. Returns null if neither
     * [routeLine] nor a unique line match for [destinationStop] can be determined.
     */
    fun resolveSubteStopsByRemainingCount(
        routeLine: String?,
        originStop: String?,
        destinationStop: String?,
        remainingStops: Int,
    ): Pair<String, List<String>>? {
        if (destinationStop.isNullOrBlank()) return null

        val explicitNorm = normalizeRouteLine(routeLine).takeIf { it.isNotBlank() }
        val explicitBranches = explicitNorm?.let { norm ->
            val accentless = stripAccents(norm)
            transitLineBranches[norm]
                ?: transitLineBranches[accentless]
                ?: (subteLines[norm] ?: subteLines[accentless])?.let(::listOf)
        }

        val resolvedLine: String
        val branches: List<List<String>>
        if (explicitNorm != null) {
            if (explicitBranches.isNullOrEmpty()) return null
            resolvedLine = explicitNorm
            branches = explicitBranches
        } else {
            val allLines: Map<String, List<List<String>>> =
                subteLines.mapValues { listOf(it.value) } + transitLineBranches
            val candidates = allLines.entries.mapNotNull { (line, lineBranches) ->
                val matching = lineBranches.filter { branch ->
                    findBestStationIndex(branch, destinationStop) != null &&
                        (originStop.isNullOrBlank() || findBestStationIndex(branch, originStop) != null)
                }
                if (matching.isNotEmpty()) line to matching else null
            }
            if (candidates.size != 1) return null
            resolvedLine = candidates.single().first
            branches = candidates.single().second
        }

        if (!originStop.isNullOrBlank()) {
            val fullSlice = resolveSubteStops(resolvedLine, originStop, destinationStop)
            if (fullSlice.isNotEmpty()) return resolvedLine to fullSlice
        }

        if (remainingStops < 0) return resolvedLine to emptyList()

        val candidateSlices = linkedSetOf<List<String>>()
        for (branch in branches) {
            val toIdx = findBestStationIndex(branch, destinationStop) ?: continue
            if (remainingStops == 0) {
                candidateSlices += listOf(branch[toIdx])
                continue
            }
            if (toIdx > 0) {
                val fromStart = branch.subList(0, toIdx + 1).let { slice ->
                    if (resolvedLine == "A") {
                        slice.filterNot { it == "Pasco" && !matchesStation(it, destinationStop) }
                    } else {
                        slice
                    }
                }
                if (fromStart.size - 1 >= remainingStops) {
                    candidateSlices += fromStart.takeLast(remainingStops + 1)
                }
            }
            if (toIdx < branch.lastIndex) {
                val fromEnd = branch.subList(toIdx, branch.size).reversed().let { slice ->
                    if (resolvedLine == "A") {
                        slice.filterNot { it == "Alberti" && !matchesStation(it, destinationStop) }
                    } else {
                        slice
                    }
                }
                if (fromEnd.size - 1 >= remainingStops) {
                    candidateSlices += fromEnd.takeLast(remainingStops + 1)
                }
            }
        }

        return if (candidateSlices.size == 1) {
            resolvedLine to candidateSlices.single()
        } else {
            resolvedLine to emptyList()
        }
    }

    private fun findStationIndex(stations: List<String>, target: String?): Int? {
        if (target.isNullOrBlank()) return null
        val normalizedTarget = normalizeStation(target)
        val exact = stations.indexOfFirst { normalizeStation(it) == normalizedTarget }
        if (exact >= 0) return exact
        val partial = stations.indexOfFirst {
            val candidate = normalizeStation(it)
            candidate.contains(normalizedTarget) || normalizedTarget.contains(candidate)
        }
        return partial.takeIf { it >= 0 }
    }

    private val canonicalStationTokens: Map<String, String> = mapOf(
        "av" to "avenida",
        "avda" to "avenida",
        "ave" to "avenida",
        "bv" to "boulevard",
        "blvd" to "boulevard",
        "bvard" to "boulevard",
        "boul" to "boulevard",
        "bulevar" to "boulevard",
        "bulevard" to "boulevard",
        "boulevar" to "boulevard",
        "boulebard" to "boulevard",
        "gral" to "general",
        "cnel" to "coronel",
        "pte" to "presidente",
        "pres" to "presidente",
        "tte" to "teniente",
        "sgto" to "sargento",
        "dr" to "doctor",
        "dra" to "doctora",
        "ing" to "ingeniero",
        "diag" to "diagonal",
        "pza" to "plaza",
        "pl" to "plaza",
        "pje" to "pasaje",
        "int" to "intendente",
        "gdor" to "gobernador",
        "mons" to "monsenor",
        "cap" to "capitan",
        "alte" to "almirante",
        "brig" to "brigadier",
        "com" to "comodoro",
        "sta" to "santa",
        "sto" to "santo",
        "ntra" to "nuestra",
        "sra" to "senora",
        "sr" to "senor",
        "est" to "estacion",
    )

    private fun matchesStation(a: String, b: String?): Boolean {
        if (b.isNullOrBlank()) return false
        val na = normalizeStation(a)
        val nb = normalizeStation(b)
        if (na.isEmpty() || nb.isEmpty()) return false
        return na == nb || na.contains(nb) || nb.contains(na)
    }

    private fun normalizeStation(name: String): String {
        val decomposed = Normalizer.normalize(name, Normalizer.Form.NFD)
        val cleaned = decomposed
            .replace(combiningMarksPattern, "")
            .lowercase()
            .replace(Regex("""\([^)]*\)"""), " ")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("""\b(?:plataforma|anden)\s+[a-z0-9]+\b"""), " ")
            .replace(multiSpacePattern, " ")
            .trim()
        if (cleaned.isEmpty()) return ""
        return cleaned.split(' ')
            .joinToString(" ") { token -> canonicalStationTokens[token] ?: token }
    }
}
