package com.example.engine

import com.example.data.db.SurveyPointEntity
import java.util.Locale
import kotlin.math.*

data class Vec2D(val x: Double, val y: Double, val z: Double = 0.0)

data class CadLayer(
    val name: String,
    val colorIndex: Int = 7,
    val isVisible: Boolean = true
)

sealed class CadEntity {
    abstract val id: String
    abstract val layer: String
    abstract val colorIndex: Int

    data class PointEntity(
        override val id: String,
        override val layer: String,
        override val colorIndex: Int,
        val pos: Vec2D,
        val label: String = ""
    ) : CadEntity()

    data class LineEntity(
        override val id: String,
        override val layer: String,
        override val colorIndex: Int,
        val start: Vec2D,
        val end: Vec2D
    ) : CadEntity()

    data class PolylineEntity(
        override val id: String,
        override val layer: String,
        override val colorIndex: Int,
        val vertices: List<Vec2D>,
        val isClosed: Boolean
    ) : CadEntity()

    data class CircleEntity(
        override val id: String,
        override val layer: String,
        override val colorIndex: Int,
        val center: Vec2D,
        val radius: Double
    ) : CadEntity()

    data class ArcEntity(
        override val id: String,
        override val layer: String,
        override val colorIndex: Int,
        val center: Vec2D,
        val radius: Double,
        val startAngleDeg: Double,
        val endAngleDeg: Double
    ) : CadEntity()

    data class TextEntity(
        override val id: String,
        override val layer: String,
        override val colorIndex: Int,
        val pos: Vec2D,
        val text: String,
        val height: Double = 2.0
    ) : CadEntity()
}

data class CadBounds(
    val minX: Double,
    val minY: Double,
    val maxX: Double,
    val maxY: Double
) {
    val width: Double get() = (maxX - minX).coerceAtLeast(1.0)
    val height: Double get() = (maxY - minY).coerceAtLeast(1.0)
}

data class DxfDocument(
    val version: String,
    val entities: List<CadEntity>,
    val layers: Map<String, CadLayer>,
    val blocks: Map<String, List<CadEntity>>,
    val warnings: List<String>
) {
    fun computeBounds(visibleLayersOnly: Set<String>? = null): CadBounds {
        val pts = mutableListOf<Vec2D>()
        entities.forEach { e ->
            if (visibleLayersOnly != null && !visibleLayersOnly.contains(e.layer)) return@forEach
            when (e) {
                is CadEntity.PointEntity -> pts.add(e.pos)
                is CadEntity.LineEntity -> { pts.add(e.start); pts.add(e.end) }
                is CadEntity.PolylineEntity -> pts.addAll(e.vertices)
                is CadEntity.CircleEntity -> {
                    pts.add(Vec2D(e.center.x - e.radius, e.center.y - e.radius))
                    pts.add(Vec2D(e.center.x + e.radius, e.center.y + e.radius))
                }
                is CadEntity.ArcEntity -> {
                    pts.add(Vec2D(e.center.x - e.radius, e.center.y - e.radius))
                    pts.add(Vec2D(e.center.x + e.radius, e.center.y + e.radius))
                }
                is CadEntity.TextEntity -> pts.add(e.pos)
            }
        }
        if (pts.isEmpty()) return CadBounds(0.0, 0.0, 100.0, 100.0)
        return CadBounds(
            minX = pts.minOf { it.x },
            minY = pts.minOf { it.y },
            maxX = pts.maxOf { it.x },
            maxY = pts.maxOf { it.y }
        )
    }

    fun extractPoints(): List<SurveyPointEntity> {
        val out = mutableListOf<SurveyPointEntity>()
        var idx = 1
        entities.forEach { e ->
            if (e is CadEntity.PointEntity) {
                out.add(
                    SurveyPointEntity(
                        projectId = 0,
                        pointNumber = e.label.ifBlank { "DXF_${idx++}" },
                        code = e.layer,
                        northing = e.pos.y,
                        easting = e.pos.x,
                        elevation = e.pos.z,
                        description = "DXF Point (${e.layer})",
                        source = "DXF"
                    )
                )
            }
        }
        return out
    }
}

data class DwgInspectionResult(
    val isValidDwg: Boolean,
    val versionCode: String,
    val releaseName: String,
    val licenseNotice: String
)

object DxfEngine {

    fun aciToArgb(aci: Int): Long = when (abs(aci)) {
        1 -> 0xFFE11D48 // Red
        2 -> 0xFFD97706 // Yellow/Amber
        3 -> 0xFF16A34A // Green
        4 -> 0xFF0284C7 // Cyan
        5 -> 0xFF2563EB // Blue
        6 -> 0xFF9333EA // Magenta
        7 -> 0xFF0F172A // Dark Navy/Black on light canvas
        8, 9 -> 0xFF64748B // Gray
        else -> 0xFF1E40AF
    }

    fun inspectDwgHeader(headerBytes: ByteArray): DwgInspectionResult {
        if (headerBytes.size < 6) {
            return DwgInspectionResult(
                isValidDwg = false,
                versionCode = "Unknown",
                releaseName = "Invalid/Empty file",
                licenseNotice = "File is smaller than 6 bytes."
            )
        }
        val sig = String(headerBytes.copyOfRange(0, 6), Charsets.US_ASCII)
        val release = when (sig) {
            "AC1012" -> "AutoCAD R13"
            "AC1014" -> "AutoCAD R14"
            "AC1015" -> "AutoCAD 2000/2000i/2002"
            "AC1018" -> "AutoCAD 2004/2005/2006"
            "AC1021" -> "AutoCAD 2007/2008/2009"
            "AC1024" -> "AutoCAD 2010/2011/2012"
            "AC1027" -> "AutoCAD 2013–2017"
            "AC1032" -> "AutoCAD 2018–2026"
            else -> null
        }
        return if (release != null) {
            DwgInspectionResult(
                isValidDwg = true,
                versionCode = sig,
                releaseName = release,
                licenseNotice = "DWG version detected ($release / $sig). Native binary DWG geometry decoding & DWG-to-DWG conversion require a commercial ODA Drawings SDK (Teigha) license (~$2,500+/yr) or Aspose.CAD commercial license, or GPLv3 LibreDWG C/NDK integration. Export/Save as ASCII DXF in AutoCAD, QCAD, or BricsCAD for full offline CAD rendering."
            )
        } else {
            DwgInspectionResult(
                isValidDwg = false,
                versionCode = sig,
                releaseName = "Unrecognized signature",
                licenseNotice = "Not a valid Autodesk binary DWG header."
            )
        }
    }

    fun parseDxf(dxfContent: String): DxfDocument {
        val lines = dxfContent.lines()
        val pairs = mutableListOf<Pair<Int, String>>()
        var i = 0
        while (i + 1 < lines.size) {
            val code = lines[i].trim().toIntOrNull()
            val value = lines[i + 1].trim()
            if (code != null) pairs.add(code to value)
            i += 2
        }

        var dxfVersion = "AC1015 (R2000)"
        val layers = linkedMapOf("0" to CadLayer("0", 7, true))
        val blocks = linkedMapOf<String, MutableList<CadEntity>>()
        val entities = mutableListOf<CadEntity>()
        val warnings = mutableListOf<String>()

        var currentSection = ""
        var inTable = ""
        var currentBlockName: String? = null
        var idx = 0
        var entityCounter = 1

        while (idx < pairs.size) {
            val (code, value) = pairs[idx]
            if (code == 0 && value == "SECTION") {
                if (idx + 1 < pairs.size && pairs[idx + 1].first == 2) {
                    currentSection = pairs[idx + 1].second.uppercase(Locale.US)
                    idx += 2
                    continue
                }
            }
            if (code == 0 && value == "ENDSEC") {
                currentSection = ""
                idx++
                continue
            }

            when (currentSection) {
                "HEADER" -> {
                    if (code == 9 && value == "\$ACADVER" && idx + 1 < pairs.size) {
                        dxfVersion = pairs[idx + 1].second
                        idx += 2
                        continue
                    }
                }
                "TABLES" -> {
                    if (code == 0 && value == "TABLE" && idx + 1 < pairs.size) {
                        inTable = pairs[idx + 1].second.uppercase(Locale.US)
                        idx += 2
                        continue
                    }
                    if (code == 0 && value == "ENDTAB") {
                        inTable = ""
                        idx++
                        continue
                    }
                    if (inTable == "LAYER" && code == 0 && value == "LAYER") {
                        var layerName = "0"
                        var layerColor = 7
                        idx++
                        while (idx < pairs.size && pairs[idx].first != 0) {
                            when (pairs[idx].first) {
                                2 -> layerName = pairs[idx].second
                                62 -> layerColor = pairs[idx].second.toIntOrNull() ?: 7
                            }
                            idx++
                        }
                        layers[layerName] = CadLayer(layerName, abs(layerColor), layerColor >= 0)
                        continue
                    }
                }
                "BLOCKS" -> {
                    if (code == 0 && value == "BLOCK") {
                        idx++
                        var bName = ""
                        while (idx < pairs.size && pairs[idx].first != 0) {
                            if (pairs[idx].first == 2) bName = pairs[idx].second
                            idx++
                        }
                        currentBlockName = bName
                        if (bName.isNotBlank()) blocks.getOrPut(bName) { mutableListOf() }
                        continue
                    }
                    if (code == 0 && value == "ENDBLK") {
                        currentBlockName = null
                        idx++
                        continue
                    }
                    if (code == 0 && currentBlockName != null) {
                        val (parsed, nextIdx) = parseEntityAt(pairs, idx, entityCounter++, layers, blocks)
                        parsed?.let { blocks[currentBlockName]?.addAll(it) }
                        idx = nextIdx
                        continue
                    }
                }
                "ENTITIES" -> {
                    if (code == 0) {
                        val (parsed, nextIdx) = parseEntityAt(pairs, idx, entityCounter++, layers, blocks)
                        if (parsed != null) {
                            entities.addAll(parsed)
                        }
                        idx = nextIdx
                        continue
                    }
                }
            }
            idx++
        }

        // Ensure every entity layer exists in layer map
        entities.forEach { e ->
            if (!layers.containsKey(e.layer)) {
                layers[e.layer] = CadLayer(e.layer, e.colorIndex, true)
            }
        }

        return DxfDocument(dxfVersion, entities, layers, blocks, warnings)
    }

    private fun parseEntityAt(
        pairs: List<Pair<Int, String>>,
        startIdx: Int,
        seq: Int,
        layers: Map<String, CadLayer>,
        blocks: Map<String, List<CadEntity>>
    ): Pair<List<CadEntity>?, Int> {
        val type = pairs[startIdx].second.uppercase(Locale.US)
        var idx = startIdx + 1
        var layer = "0"
        var color = -1
        var x1 = 0.0; var y1 = 0.0; var z1 = 0.0
        var x2 = 0.0; var y2 = 0.0; var z2 = 0.0
        var radius = 0.0
        var startAng = 0.0; var endAng = 360.0
        var textVal = ""
        var textH = 2.0
        var closedFlag = 0
        var blockRefName = ""
        var scaleX = 1.0; var scaleY = 1.0

        val lwVertices = mutableListOf<Vec2D>()
        var pendingX: Double? = null
        var pendingY: Double? = null

        while (idx < pairs.size && pairs[idx].first != 0) {
            val (c, v) = pairs[idx]
            when (c) {
                8 -> layer = v
                62 -> color = v.toIntOrNull() ?: -1
                10 -> {
                    val d = v.toDoubleOrNull() ?: 0.0
                    if (type == "LWPOLYLINE") {
                        if (pendingX != null && pendingY != null) {
                            lwVertices.add(Vec2D(pendingX!!, pendingY!!))
                        }
                        pendingX = d
                        pendingY = null
                    } else {
                        x1 = d
                    }
                }
                20 -> {
                    val d = v.toDoubleOrNull() ?: 0.0
                    if (type == "LWPOLYLINE") pendingY = d else y1 = d
                }
                30 -> z1 = v.toDoubleOrNull() ?: 0.0
                11 -> x2 = v.toDoubleOrNull() ?: 0.0
                21 -> y2 = v.toDoubleOrNull() ?: 0.0
                31 -> z2 = v.toDoubleOrNull() ?: 0.0
                40 -> { radius = v.toDoubleOrNull() ?: 0.0; textH = radius }
                41 -> scaleX = v.toDoubleOrNull() ?: 1.0
                42 -> scaleY = v.toDoubleOrNull() ?: 1.0
                50 -> startAng = v.toDoubleOrNull() ?: 0.0
                51 -> endAng = v.toDoubleOrNull() ?: 360.0
                70 -> closedFlag = v.toIntOrNull() ?: 0
                1, 3 -> textVal += v
                2 -> blockRefName = v
            }
            idx++
        }
        if (type == "LWPOLYLINE" && pendingX != null && pendingY != null) {
            lwVertices.add(Vec2D(pendingX!!, pendingY!!))
        }

        val resolvedColor = if (color > 0) color else (layers[layer]?.colorIndex ?: 7)
        val id = "${type}_$seq"

        val result: List<CadEntity>? = when (type) {
            "POINT" -> listOf(CadEntity.PointEntity(id, layer, resolvedColor, Vec2D(x1, y1, z1), "$seq"))
            "LINE" -> listOf(CadEntity.LineEntity(id, layer, resolvedColor, Vec2D(x1, y1, z1), Vec2D(x2, y2, z2)))
            "LWPOLYLINE" -> if (lwVertices.size >= 2) {
                listOf(CadEntity.PolylineEntity(id, layer, resolvedColor, lwVertices, (closedFlag and 1) == 1))
            } else null
            "POLYLINE" -> {
                val verts = mutableListOf<Vec2D>()
                while (idx < pairs.size) {
                    if (pairs[idx].first == 0 && pairs[idx].second.equals("SEQEND", ignoreCase = true)) {
                        idx++
                        while (idx < pairs.size && pairs[idx].first != 0) idx++
                        break
                    }
                    if (pairs[idx].first == 0 && pairs[idx].second.equals("VERTEX", ignoreCase = true)) {
                        idx++
                        var vx = 0.0; var vy = 0.0; var vz = 0.0
                        while (idx < pairs.size && pairs[idx].first != 0) {
                            when (pairs[idx].first) {
                                10 -> vx = pairs[idx].second.toDoubleOrNull() ?: 0.0
                                20 -> vy = pairs[idx].second.toDoubleOrNull() ?: 0.0
                                30 -> vz = pairs[idx].second.toDoubleOrNull() ?: 0.0
                            }
                            idx++
                        }
                        verts.add(Vec2D(vx, vy, vz))
                    } else {
                        idx++
                    }
                }
                if (verts.size >= 2) listOf(CadEntity.PolylineEntity(id, layer, resolvedColor, verts, (closedFlag and 1) == 1)) else null
            }
            "CIRCLE" -> listOf(CadEntity.CircleEntity(id, layer, resolvedColor, Vec2D(x1, y1, z1), radius))
            "ARC" -> listOf(CadEntity.ArcEntity(id, layer, resolvedColor, Vec2D(x1, y1, z1), radius, startAng, endAng))
            "TEXT", "MTEXT" -> listOf(CadEntity.TextEntity(id, layer, resolvedColor, Vec2D(x1, y1, z1), cleanMtext(textVal), textH))
            "INSERT" -> {
                val blockItems = blocks[blockRefName].orEmpty()
                if (blockItems.isEmpty()) {
                    listOf(CadEntity.PointEntity(id, layer, resolvedColor, Vec2D(x1, y1, z1), blockRefName))
                } else {
                    blockItems.mapIndexed { bIdx, child ->
                        transformEntity(child, "${id}_$bIdx", layer, x1, y1, scaleX, scaleY)
                    }
                }
            }
            else -> null
        }
        return result to idx
    }

    private fun transformEntity(e: CadEntity, newId: String, layer: String, dx: Double, dy: Double, sx: Double, sy: Double): CadEntity {
        fun tr(v: Vec2D) = Vec2D(v.x * sx + dx, v.y * sy + dy, v.z)
        return when (e) {
            is CadEntity.PointEntity -> e.copy(id = newId, layer = layer, pos = tr(e.pos))
            is CadEntity.LineEntity -> e.copy(id = newId, layer = layer, start = tr(e.start), end = tr(e.end))
            is CadEntity.PolylineEntity -> e.copy(id = newId, layer = layer, vertices = e.vertices.map(::tr))
            is CadEntity.CircleEntity -> e.copy(id = newId, layer = layer, center = tr(e.center), radius = e.radius * abs(sx))
            is CadEntity.ArcEntity -> e.copy(id = newId, layer = layer, center = tr(e.center), radius = e.radius * abs(sx))
            is CadEntity.TextEntity -> e.copy(id = newId, layer = layer, pos = tr(e.pos))
        }
    }

    private fun cleanMtext(raw: String): String =
        raw.replace("\\P", "\n").replace(Regex("""\\[A-Za-z][^;]*;"""), "").replace("{", "").replace("}", "")

    fun exportDxf(
        points: List<SurveyPointEntity>,
        extraEntities: List<CadEntity> = emptyList()
    ): String {
        val sb = StringBuilder()
        fun pair(c: Int, v: String) {
            sb.appendLine(c.toString())
            sb.appendLine(v)
        }
        fun num(c: Int, v: Double) = pair(c, String.format(Locale.US, "%.4f", v))

        pair(0, "SECTION"); pair(2, "HEADER")
        pair(9, "\$ACADVER"); pair(1, "AC1015")
        pair(0, "ENDSEC")

        val layerNames = (points.map { it.code.ifBlank { "POINTS" } } + extraEntities.map { it.layer } + "LABELS").distinct()
        pair(0, "SECTION"); pair(2, "TABLES")
        pair(0, "TABLE"); pair(2, "LAYER")
        layerNames.forEachIndexed { idx, lName ->
            pair(0, "LAYER"); pair(2, lName); pair(70, "0"); pair(62, "${(idx % 6) + 1}"); pair(6, "CONTINUOUS")
        }
        pair(0, "ENDTAB")
        pair(0, "ENDSEC")

        pair(0, "SECTION"); pair(2, "ENTITIES")
        points.forEach { pt ->
            val layer = pt.code.ifBlank { "POINTS" }
            pair(0, "POINT"); pair(8, layer)
            num(10, pt.easting); num(20, pt.northing); num(30, pt.elevation)

            pair(0, "TEXT"); pair(8, "LABELS")
            num(10, pt.easting + 0.5); num(20, pt.northing + 0.5); num(30, pt.elevation)
            num(40, 1.5); pair(1, pt.pointNumber)
        }
        extraEntities.forEach { e ->
            when (e) {
                is CadEntity.PointEntity -> {
                    pair(0, "POINT"); pair(8, e.layer)
                    num(10, e.pos.x); num(20, e.pos.y); num(30, e.pos.z)
                }
                is CadEntity.LineEntity -> {
                    pair(0, "LINE"); pair(8, e.layer)
                    num(10, e.start.x); num(20, e.start.y); num(30, e.start.z)
                    num(11, e.end.x); num(21, e.end.y); num(31, e.end.z)
                }
                is CadEntity.PolylineEntity -> {
                    pair(0, "LWPOLYLINE"); pair(8, e.layer)
                    pair(90, e.vertices.size.toString())
                    pair(70, if (e.isClosed) "1" else "0")
                    e.vertices.forEach { v -> num(10, v.x); num(20, v.y) }
                }
                is CadEntity.CircleEntity -> {
                    pair(0, "CIRCLE"); pair(8, e.layer)
                    num(10, e.center.x); num(20, e.center.y); num(30, e.center.z); num(40, e.radius)
                }
                is CadEntity.ArcEntity -> {
                    pair(0, "ARC"); pair(8, e.layer)
                    num(10, e.center.x); num(20, e.center.y); num(30, e.center.z)
                    num(40, e.radius); num(50, e.startAngleDeg); num(51, e.endAngleDeg)
                }
                is CadEntity.TextEntity -> {
                    pair(0, "TEXT"); pair(8, e.layer)
                    num(10, e.pos.x); num(20, e.pos.y); num(30, e.pos.z)
                    num(40, e.height); pair(1, e.text)
                }
            }
        }
        pair(0, "ENDSEC")
        pair(0, "EOF")
        return sb.toString()
    }

    fun polylineLength(vertices: List<Vec2D>, closed: Boolean = false): Double {
        if (vertices.size < 2) return 0.0
        var total = 0.0
        for (i in 0 until vertices.lastIndex) {
            total += hypot(vertices[i + 1].x - vertices[i].x, vertices[i + 1].y - vertices[i].y)
        }
        if (closed && vertices.size > 2) {
            total += hypot(vertices.first().x - vertices.last().x, vertices.first().y - vertices.last().y)
        }
        return total
    }

    fun polygonArea(vertices: List<Vec2D>): Double {
        if (vertices.size < 3) return 0.0
        var sum = 0.0
        for (i in vertices.indices) {
            val j = (i + 1) % vertices.size
            sum += vertices[i].x * vertices[j].y - vertices[j].x * vertices[i].y
        }
        return abs(sum) * 0.5
    }

    fun entityInfoSummary(e: CadEntity): String = when (e) {
        is CadEntity.PointEntity -> "POINT | Layer: ${e.layer} | E=${fmt(e.pos.x)} N=${fmt(e.pos.y)} Z=${fmt(e.pos.z)}"
        is CadEntity.LineEntity -> {
            val len = hypot(e.end.x - e.start.x, e.end.y - e.start.y)
            "LINE | Layer: ${e.layer} | L=${fmt(len)}m | Start(${fmt(e.start.x)}, ${fmt(e.start.y)})"
        }
        is CadEntity.PolylineEntity -> {
            val len = polylineLength(e.vertices, e.isClosed)
            val areaStr = if (e.isClosed) " | Area=${fmt(polygonArea(e.vertices))} m²" else ""
            "POLYLINE (${e.vertices.size} pts) | Layer: ${e.layer} | P=${fmt(len)}m$areaStr"
        }
        is CadEntity.CircleEntity -> "CIRCLE | Layer: ${e.layer} | R=${fmt(e.radius)}m | Area=${fmt(PI * e.radius * e.radius)} m²"
        is CadEntity.ArcEntity -> "ARC | Layer: ${e.layer} | R=${fmt(e.radius)}m | ${fmt(e.startAngleDeg)}°..${fmt(e.endAngleDeg)}°"
        is CadEntity.TextEntity -> "TEXT | Layer: ${e.layer} | \"${e.text}\""
    }

    private fun fmt(v: Double): String = String.format(Locale.US, "%.3f", v)
}
