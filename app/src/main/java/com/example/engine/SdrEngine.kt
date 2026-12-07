package com.example.engine

import com.example.data.db.SurveyPointEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class SdrHeaderInfo(
    val sdrVersion: String = "Unknown",
    val jobName: String = "",
    val deviceType: String = "",
    val deviceVersion: String = "",
    val date: String = "",
    val time: String = "",
    val prismHeight: Double? = null,
    val scaleFactor: Double? = null,
    val coordinateOrder: String = "NEZ"
)

data class SdrRawObservation(
    val stationId: String,
    val targetId: String,
    val slopeDistance: Double,
    val verticalAngleDeg: Double,
    val horizontalAngleDeg: Double,
    val code: String,
    val face: String
)

data class SdrParseResult(
    val header: SdrHeaderInfo,
    val points: List<SurveyPointEntity>,
    val observations: List<SdrRawObservation>,
    val warnings: List<String>,
    val totalLines: Int,
    val parsedRecords: Int
)

data class SdrExportConfig(
    val jobName: String = "job 1",
    val startingPointNumber: Int = 1,
    val date: String = SimpleDateFormat("dd-MMM-yy", Locale.US).format(Date()),
    val time: String = SimpleDateFormat("HH:mm", Locale.US).format(Date()),
    val deviceType: String = "SOKKIA SET",
    val deviceVersion: String = "SDR33 V04-01",
    val sdrVersion: String = "SDR33",
    val scaleFactor: Double = 1.0,
    val prismHeight: Double = 1.55,
    val coordinateOrder: String = "NEZ"
)

data class SdrComparisonReport(
    val duplicatePointNumbers: List<String>,
    val identicalPoints: List<Pair<SurveyPointEntity, SurveyPointEntity>>,
    val coordinateDifferences: List<PointDelta>,
    val onlyInFirst: List<SurveyPointEntity>,
    val onlyInSecond: List<SurveyPointEntity>
)

data class PointDelta(
    val pointNumber: String,
    val dN: Double,
    val dE: Double,
    val dZ: Double,
    val horizontalDiff: Double
)

object SdrEngine {

    /**
     * Parses Sokkia SDR files across versions (SDR20, SDR24, SDR33 V04-xx, delimited or fixed-width).
     * Never assumes a single layout; detects version and record format dynamically and logs corrupt lines safely.
     */
    fun parseSdr(rawContent: String, projectId: Long = 0L, fileName: String = "SDR"): SdrParseResult {
        val lines = rawContent.lines()
        var version = "SDR33"
        var jobName = ""
        var deviceType = ""
        var deviceVersion = ""
        var date = ""
        var time = ""
        var prismHeight: Double? = null
        var scaleFactor: Double? = null
        var coordOrder = "NEZ"

        val points = mutableListOf<SurveyPointEntity>()
        val obsList = mutableListOf<SdrRawObservation>()
        val warnings = mutableListOf<String>()
        var parsedCount = 0

        // Track station & backsight for 09F1/09F2 polar reduction if needed
        var currentStationId = ""
        var currentStationN = 0.0
        var currentStationE = 0.0
        var currentStationZ = 0.0
        var hasStationCoords = false
        var currentInstrumentHeight = 1.5
        var currentPrismHeight = 1.55
        var backsightAzimuthDeg = 0.0

        // First pass: detect SDR version & header metadata
        for (line in lines) {
            if (line.length < 4) continue
            val tag = line.take(4).uppercase(Locale.US)
            if (tag == "00NM") {
                val upper = line.uppercase(Locale.US)
                version = when {
                    upper.contains("SDR33") -> {
                        val idx = upper.indexOf("SDR33")
                        line.substring(idx).trim().split(Regex("\\s+")).take(2).joinToString(" ")
                    }
                    upper.contains("SDR20") -> "SDR20"
                    upper.contains("SDR24") -> "SDR24"
                    else -> "SDR33"
                }
                val dateMatch = Regex("""(\d{2}[-/][A-Za-z0-9]{2,3}[-/]\d{2,4})""").find(line)
                if (dateMatch != null) date = dateMatch.value
                val timeMatch = Regex("""(\d{2}:\d{2}(?::\d{2})?)""").find(line)
                if (timeMatch != null) time = timeMatch.value
                break
            }
        }

        val fieldWidth = detectFieldWidth(lines, version)

        lines.forEachIndexed { idx, rawLine ->
            val line = rawLine.trimEnd('\r')
            if (line.isBlank()) return@forEachIndexed
            if (line.length < 4) {
                warnings.add("Line ${idx + 1}: Too short (${line.length} chars) — skipped")
                return@forEachIndexed
            }

            val recordType = line.take(4).uppercase(Locale.US)
            try {
                when (recordType) {
                    "00NM" -> {
                        parsedCount++
                        val body = line.drop(4).trim()
                        if (jobName.isBlank() && body.isNotBlank()) {
                            jobName = body.take(16).trim()
                        }
                    }

                    "01NM" -> {
                        parsedCount++
                        val body = line.drop(4).trim()
                        val tokens = body.split(Regex("\\s+")).filter { it.isNotBlank() }
                        if (tokens.isNotEmpty()) {
                            deviceType = tokens.take(2).joinToString(" ")
                            if (tokens.size > 2) deviceVersion = tokens.drop(2).joinToString(" ")
                        }
                    }

                    "10NM" -> {
                        parsedCount++
                        val name = line.drop(4).take(16).trim()
                        if (name.isNotBlank()) jobName = name
                    }

                    "03NM" -> {
                        parsedCount++
                        val num = extractFirstNumber(line.drop(4))
                        if (num != null) {
                            prismHeight = num
                            currentPrismHeight = num
                        }
                    }

                    "13NM", "13TS" -> {
                        parsedCount++
                        val body = line.drop(4).trim()
                        if (body.contains("SCALE", ignoreCase = true)) {
                            scaleFactor = extractFirstNumber(body) ?: scaleFactor
                        }
                        if (body.contains("ENZ", ignoreCase = true)) coordOrder = "ENZ"
                    }

                    "02TP", "02KI" -> {
                        parsedCount++
                        val parsed = parseCoordinateRecord(line, fieldWidth)
                        if (parsed != null) {
                            currentStationId = parsed.pointNumber
                            currentStationN = parsed.northing
                            currentStationE = parsed.easting
                            currentStationZ = parsed.elevation
                            hasStationCoords = true
                            parsed.instrumentHeight?.let { currentInstrumentHeight = it }
                            points.add(
                                SurveyPointEntity(
                                    projectId = projectId,
                                    pointNumber = parsed.pointNumber,
                                    code = parsed.code.ifBlank { "STN" },
                                    northing = parsed.northing,
                                    easting = parsed.easting,
                                    elevation = parsed.elevation,
                                    description = parsed.description,
                                    source = "SDR ($fileName)",
                                    date = date,
                                    time = time
                                )
                            )
                        } else {
                            warnings.add("Line ${idx + 1}: Could not parse station record '$recordType'")
                        }
                    }

                    "07TP" -> {
                        parsedCount++
                        val tokens = splitSdrTokens(line.drop(4), fieldWidth)
                        val bsAz = tokens.lastOrNull()?.toDoubleOrNull()
                        if (bsAz != null) backsightAzimuthDeg = bsAz
                    }

                    "08KI", "08TP" -> {
                        parsedCount++
                        val parsed = parseCoordinateRecord(line, fieldWidth)
                        if (parsed != null) {
                            val nVal = if (coordOrder == "ENZ") parsed.easting else parsed.northing
                            val eVal = if (coordOrder == "ENZ") parsed.northing else parsed.easting
                            points.add(
                                SurveyPointEntity(
                                    projectId = projectId,
                                    pointNumber = parsed.pointNumber,
                                    code = parsed.code,
                                    northing = nVal,
                                    easting = eVal,
                                    elevation = parsed.elevation,
                                    description = parsed.description,
                                    source = "SDR ($fileName)",
                                    date = date,
                                    time = time
                                )
                            )
                        } else {
                            warnings.add("Line ${idx + 1}: Corrupt coordinate record '$recordType'")
                        }
                    }

                    "09F1", "09F2", "09MC" -> {
                        parsedCount++
                        val tokens = splitSdrTokens(line.drop(4), fieldWidth)
                        if (tokens.size >= 5) {
                            val stn = tokens[0].ifBlank { currentStationId }
                            val tgt = tokens[1]
                            val sd = tokens[2].toDoubleOrNull()
                            val va = tokens[3].toDoubleOrNull()
                            val ha = tokens[4].toDoubleOrNull()
                            val code = tokens.getOrNull(5) ?: ""
                            if (sd != null && va != null && ha != null) {
                                val face = if (recordType == "09F2") "FR" else "FL"
                                obsList.add(
                                    SdrRawObservation(stn, tgt, sd, va, ha, code, face)
                                )
                                if (hasStationCoords && tgt.isNotBlank()) {
                                    val vaRad = Math.toRadians(va)
                                    val azRad = Math.toRadians(backsightAzimuthDeg + ha)
                                    val hd = abs(sd * sin(vaRad))
                                    val dz = sd * cos(vaRad) + currentInstrumentHeight - currentPrismHeight
                                    points.add(
                                        SurveyPointEntity(
                                            projectId = projectId,
                                            pointNumber = tgt,
                                            code = code,
                                            northing = currentStationN + hd * cos(azRad),
                                            easting = currentStationE + hd * sin(azRad),
                                            elevation = currentStationZ + dz,
                                            description = "Reduced from $recordType",
                                            source = "SDR ($fileName)",
                                            date = date,
                                            time = time
                                        )
                                    )
                                }
                            } else {
                                warnings.add("Line ${idx + 1}: Invalid numeric fields in $recordType")
                            }
                        } else {
                            warnings.add("Line ${idx + 1}: Incomplete observation $recordType")
                        }
                    }

                    else -> {
                        warnings.add("Line ${idx + 1}: Unrecognized SDR record '$recordType' preserved safely")
                    }
                }
            } catch (e: Exception) {
                warnings.add("Line ${idx + 1}: Parse error (${e.message ?: "unknown"})")
            }
        }

        return SdrParseResult(
            header = SdrHeaderInfo(
                sdrVersion = version,
                jobName = jobName.ifBlank { fileName },
                deviceType = deviceType,
                deviceVersion = deviceVersion,
                date = date,
                time = time,
                prismHeight = prismHeight,
                scaleFactor = scaleFactor,
                coordinateOrder = coordOrder
            ),
            points = points,
            observations = obsList,
            warnings = warnings,
            totalLines = lines.size,
            parsedRecords = parsedCount
        )
    }

    /**
     * Exports points into verified Sokkia SDR33 or SDR20 format and performs an automatic round-trip verification.
     */
    fun exportSdr(
        points: List<SurveyPointEntity>,
        config: SdrExportConfig = SdrExportConfig()
    ): Pair<String, Boolean> {
        val sb = StringBuilder()
        val width = if (config.sdrVersion.startsWith("SDR20")) 12 else 16
        val headerVer = if (config.sdrVersion.startsWith("SDR20")) "SDR20 V03-01" else "SDR33 V04-01"

        sb.appendLine("00NM$headerVer    0000 ${config.date.padEnd(10)} ${config.time.padEnd(6)} 111111")
        sb.appendLine("01NM${config.deviceType.take(16).padEnd(16)}${config.deviceVersion.take(16).padEnd(16)}")
        sb.appendLine("10NM${config.jobName.take(16).padEnd(16)}12211")
        sb.appendLine("03NM${formatFixedNum(config.prismHeight, width)}")
        sb.appendLine("13NMSF=${String.format(Locale.US, "%.6f", config.scaleFactor)} ORD=${config.coordinateOrder}")

        points.forEachIndexed { index, pt ->
            val ptId = if (pt.pointNumber.isNotBlank()) pt.pointNumber else (config.startingPointNumber + index).toString()
            val firstCoord = if (config.coordinateOrder == "ENZ") pt.easting else pt.northing
            val secondCoord = if (config.coordinateOrder == "ENZ") pt.northing else pt.easting
            val codeText = pt.code.ifBlank { pt.description }.take(16)

            sb.append("08KI")
            sb.append(ptId.take(width).padEnd(width))
            sb.append(formatFixedNum(firstCoord, width))
            sb.append(formatFixedNum(secondCoord, width))
            sb.append(formatFixedNum(pt.elevation, width))
            sb.append(codeText.padEnd(width))
            sb.appendLine()
        }

        val text = sb.toString()
        val verification = parseSdr(text, fileName = config.jobName)
        val roundTripOk = verification.points.size == points.size &&
            verification.points.zip(points).all { (a, b) ->
                abs(a.northing - b.northing) < 1e-3 &&
                    abs(a.easting - b.easting) < 1e-3 &&
                    abs(a.elevation - b.elevation) < 1e-3
            }
        return text to roundTripOk
    }

    fun mergeSdrContents(contents: List<String>, projectId: Long = 0L): Pair<List<SurveyPointEntity>, List<String>> {
        val merged = mutableListOf<SurveyPointEntity>()
        val warnings = mutableListOf<String>()
        contents.forEachIndexed { idx, content ->
            val res = parseSdr(content, projectId = projectId, fileName = "File_${idx + 1}")
            merged.addAll(res.points)
            warnings.addAll(res.warnings.map { "File ${idx + 1}: $it" })
        }
        return merged to warnings
    }

    fun splitByCode(points: List<SurveyPointEntity>): Map<String, List<SurveyPointEntity>> =
        points.groupBy { it.code.ifBlank { "UNCLASSIFIED" } }

    fun comparePointSets(
        first: List<SurveyPointEntity>,
        second: List<SurveyPointEntity>,
        toleranceMeters: Double = 0.005
    ): SdrComparisonReport {
        val dupNumbers = (first + second)
            .groupBy { it.pointNumber }
            .filter { it.value.size > 1 }
            .keys
            .toList()

        val firstMap = first.associateBy { it.pointNumber }
        val secondMap = second.associateBy { it.pointNumber }

        val identical = mutableListOf<Pair<SurveyPointEntity, SurveyPointEntity>>()
        val diffs = mutableListOf<PointDelta>()
        val onlyFirst = mutableListOf<SurveyPointEntity>()
        val onlySecond = mutableListOf<SurveyPointEntity>()

        first.forEach { p1 ->
            val p2 = secondMap[p1.pointNumber]
            if (p2 == null) {
                onlyFirst.add(p1)
            } else {
                val dn = p2.northing - p1.northing
                val de = p2.easting - p1.easting
                val dz = p2.elevation - p1.elevation
                val hd = hypot(dn, de)
                if (hd <= toleranceMeters && abs(dz) <= toleranceMeters) {
                    identical.add(p1 to p2)
                } else {
                    diffs.add(PointDelta(p1.pointNumber, dn, de, dz, hd))
                }
            }
        }
        second.forEach { p2 ->
            if (!firstMap.containsKey(p2.pointNumber)) onlySecond.add(p2)
        }

        return SdrComparisonReport(dupNumbers, identical, diffs, onlyFirst, onlySecond)
    }

    fun renumberPoints(points: List<SurveyPointEntity>, startNumber: Int, prefix: String = ""): List<SurveyPointEntity> =
        points.mapIndexed { idx, pt ->
            pt.copy(pointNumber = "$prefix${startNumber + idx}")
        }

    fun replaceCode(points: List<SurveyPointEntity>, fromCode: String, toCode: String): List<SurveyPointEntity> =
        points.map { pt ->
            if (fromCode.isBlank() || pt.code.equals(fromCode, ignoreCase = true)) pt.copy(code = toCode) else pt
        }

    private data class ParsedCoordRecord(
        val pointNumber: String,
        val northing: Double,
        val easting: Double,
        val elevation: Double,
        val code: String,
        val description: String,
        val instrumentHeight: Double? = null
    )

    private fun detectFieldWidth(lines: List<String>, version: String): Int {
        val sample08 = lines.firstOrNull { it.startsWith("08KI") || it.startsWith("08TP") }
        if (sample08 != null) {
            val bodyLen = sample08.length - 4
            if (bodyLen >= 82) return 20
            if (bodyLen >= 62) return 16
            if (bodyLen in 44..61) return 12
        }
        return if (version.contains("SDR20")) 12 else 16
    }

    private fun splitSdrTokens(body: String, width: Int): List<String> {
        // Handle comma/tab delimited SDR exports cleanly as well as fixed-width Sokkia format
        if (body.contains(',') || body.contains('\t')) {
            return body.split(',', '\t').map { it.trim() }
        }
        val chunks = mutableListOf<String>()
        var i = 0
        while (i < body.length) {
            val end = minOf(i + width, body.length)
            chunks.add(body.substring(i, end).trim())
            i += width
        }
        // Fallback to whitespace splitting if fixed-width yielded < 4 meaningful fields or split a token
        val nonEmpty = chunks.filter { it.isNotBlank() }
        val looksSplit = nonEmpty.any { it.contains(' ') }
        if (nonEmpty.size < 4 || looksSplit) {
            val ws = body.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            if (ws.size >= 4) return ws
        }
        return chunks
    }

    private fun parseCoordinateRecord(line: String, width: Int): ParsedCoordRecord? {
        val body = line.drop(4)
        val tokens = splitSdrTokens(body, width)
        if (tokens.size < 3) return null

        // Some SDR08KI lines put PtID in first field, then N, E, Z, Code; others include HI on 02TP
        val ptId = tokens[0].trim()
        val nums = mutableListOf<Double>()
        val textParts = mutableListOf<String>()
        for (i in 1 until tokens.size) {
            val t = tokens[i].trim()
            if (t.isEmpty()) continue
            val d = t.toDoubleOrNull()
            if (d != null && nums.size < 4) {
                nums.add(d)
            } else {
                textParts.add(t)
            }
        }
        if (nums.size < 2 || ptId.isBlank()) return null
        val n = nums[0]
        val e = nums[1]
        val z = nums.getOrElse(2) { 0.0 }
        val hi = if (line.startsWith("02") && nums.size >= 4) nums[3] else null
        val code = textParts.firstOrNull().orEmpty()
        val desc = if (textParts.size > 1) textParts.drop(1).joinToString(" ") else code

        return ParsedCoordRecord(
            pointNumber = ptId,
            northing = n,
            easting = e,
            elevation = z,
            code = code,
            description = desc,
            instrumentHeight = hi
        )
    }

    private fun extractFirstNumber(text: String): Double? =
        Regex("""[-+]?\d+(?:\.\d+)?""").find(text)?.value?.toDoubleOrNull()

    private fun formatFixedNum(value: Double, width: Int): String {
        val str = String.format(Locale.US, "%.4f", value)
        return if (str.length >= width) str.take(width) else str.padEnd(width)
    }
}
