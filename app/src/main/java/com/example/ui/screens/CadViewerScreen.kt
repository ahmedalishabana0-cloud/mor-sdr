package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.engine.CadEntity
import com.example.engine.DwgInspectionResult
import com.example.engine.DxfEngine
import com.example.engine.PointFileEngine
import com.example.engine.Vec2D
import com.example.ui.i18n.LocalStrings
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SurveyAmber
import com.example.ui.theme.SurveyGreen
import com.example.ui.viewmodel.MainViewModel
import java.util.Locale
import kotlin.math.hypot

enum class CadMeasureMode { PAN_SELECT, DISTANCE_2PT, POLY_AREA }

@Composable
fun CadViewerScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val loadedDxf by vm.loadedDxf.collectAsState()
    val activePoints by vm.activePoints.collectAsState()

    LaunchedEffect(loadedDxf, activePoints) {
        if (loadedDxf == null && activePoints.isNotEmpty()) {
            vm.buildDxfFromActivePoints()
        }
    }

    var zoomFactor by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var measureMode by remember { mutableStateOf(CadMeasureMode.PAN_SELECT) }
    var measurePoints by remember { mutableStateOf<List<Vec2D>>(emptyList()) }
    var selectedEntityInfo by remember { mutableStateOf<String?>(null) }
    var hiddenLayers by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showLayersSheet by remember { mutableStateOf(false) }
    var dwgResult by remember { mutableStateOf<DwgInspectionResult?>(null) }
    var lastCursorWorld by remember { mutableStateOf<Vec2D?>(null) }

    val openDxfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            val content = context.contentResolver.openInputStream(it)?.bufferedReader()?.readText().orEmpty()
            if (content.isNotBlank()) {
                vm.loadDxfContent(content, alsoImportPoints = false, fileName = it.lastPathSegment ?: "drawing.dxf")
                zoomFactor = 1f
                panOffset = Offset.Zero
                hiddenLayers = emptySet()
            }
        }
    }

    val openDwgLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            val bytes = context.contentResolver.openInputStream(it)?.use { stream ->
                val buf = ByteArray(16)
                val n = stream.read(buf)
                if (n > 0) buf.copyOf(n) else ByteArray(0)
            } ?: ByteArray(0)
            dwgResult = DxfEngine.inspectDwgHeader(bytes)
        }
    }

    val exportDxfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/dxf")) { uri ->
        uri?.let {
            val dxfText = DxfEngine.exportDxf(activePoints, loadedDxf?.entities.orEmpty())
            context.contentResolver.openOutputStream(it)?.use { os -> os.write(dxfText.toByteArray()) }
            vm.showMessage("Exported DXF successfully")
        }
    }

    val exportPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        uri?.let {
            val pts = loadedDxf?.extractPoints()?.ifEmpty { activePoints } ?: activePoints
            context.contentResolver.openOutputStream(it)?.use { os ->
                PointFileEngine.exportSurveyPdf("CAD Extracted Points", "DXF Version: ${loadedDxf?.version ?: "AC1015"}", pts, os)
            }
            vm.showMessage("Exported CAD PDF")
        }
    }

    val visibleLayers = remember(loadedDxf, hiddenLayers) {
        loadedDxf?.layers?.keys?.filterNot { hiddenLayers.contains(it) }?.toSet()
    }
    val bounds = remember(loadedDxf, visibleLayers) {
        loadedDxf?.computeBounds(visibleLayers)
    }

    Scaffold(
        topBar = {
            MoreSdrTopBar(
                title = s.toolCad,
                subtitle = loadedDxf?.let { "${it.version} • ${it.entities.size} entities • ${it.layers.size} layers" }
                    ?: "Load DXF or Project Points",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { showLayersSheet = true }) {
                        Icon(Icons.Default.Layers, contentDescription = "Layers")
                    }
                    IconButton(onClick = {
                        zoomFactor = 1f
                        panOffset = Offset.Zero
                    }) {
                        Icon(Icons.Default.FitScreen, contentDescription = "Fit Drawing")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilledTonalButton(onClick = { openDxfLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.testTag("open_dxf_btn")) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Open DXF")
                }
                OutlinedButton(onClick = { vm.buildDxfFromActivePoints(); zoomFactor = 1f; panOffset = Offset.Zero }) {
                    Text("Plot Project")
                }
                OutlinedButton(onClick = { openDwgLauncher.launch(arrayOf("*/*")) }) {
                    Text("Inspect DWG")
                }
                FilterChip(
                    selected = measureMode == CadMeasureMode.PAN_SELECT,
                    onClick = { measureMode = CadMeasureMode.PAN_SELECT; measurePoints = emptyList() },
                    label = { Text("Select / Pan") }
                )
                FilterChip(
                    selected = measureMode == CadMeasureMode.DISTANCE_2PT,
                    onClick = { measureMode = CadMeasureMode.DISTANCE_2PT; measurePoints = emptyList() },
                    label = { Text("Measure Dist") }
                )
                FilterChip(
                    selected = measureMode == CadMeasureMode.POLY_AREA,
                    onClick = { measureMode = CadMeasureMode.POLY_AREA; measurePoints = emptyList() },
                    label = { Text("Area / Perim") }
                )
                AssistChip(onClick = { exportDxfLauncher.launch("survey_export.dxf") }, label = { Text("Export DXF") })
                AssistChip(onClick = { exportPdfLauncher.launch("cad_points.pdf") }, label = { Text("PDF") })
            }

            // Canvas Viewport
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color(0xFFF8FAFC))
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            zoomFactor = (zoomFactor * zoom).coerceIn(0.25f, 40f)
                            panOffset += pan
                        }
                    }
                    .pointerInput(loadedDxf, bounds, zoomFactor, panOffset, measureMode) {
                        detectTapGestures { tapOffset ->
                            val b = bounds ?: return@detectTapGestures
                            val canvasW = size.width.toFloat()
                            val canvasH = size.height.toFloat()
                            val pad = 40f
                            val scaleBase = minOf(
                                (canvasW - 2 * pad) / b.width.toFloat(),
                                (canvasH - 2 * pad) / b.height.toFloat()
                            )
                            val totalScale = scaleBase * zoomFactor
                            val worldX = b.minX + ((tapOffset.x - pad - panOffset.x) / totalScale)
                            val worldY = b.maxY - ((tapOffset.y - pad - panOffset.y) / totalScale)

                            // Snap to closest entity vertex if nearby
                            val snapped = findNearestSnap(loadedDxf?.entities.orEmpty(), worldX, worldY, 18.0 / totalScale)
                            val picked = snapped ?: Vec2D(worldX, worldY, 0.0)
                            lastCursorWorld = picked

                            when (measureMode) {
                                CadMeasureMode.PAN_SELECT -> {
                                    val hit = findNearestEntity(loadedDxf?.entities.orEmpty(), worldX, worldY, 20.0 / totalScale)
                                    selectedEntityInfo = hit?.let { DxfEngine.entityInfoSummary(it) }
                                        ?: "Coord: E=${fmt(picked.x)} N=${fmt(picked.y)} Z=${fmt(picked.z)}"
                                }
                                CadMeasureMode.DISTANCE_2PT -> {
                                    measurePoints = if (measurePoints.size >= 2) listOf(picked) else measurePoints + picked
                                }
                                CadMeasureMode.POLY_AREA -> {
                                    measurePoints = measurePoints + picked
                                }
                            }
                        }
                    }
            ) {
                val doc = loadedDxf
                if (doc == null || doc.entities.isEmpty()) {
                    Column(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Default.Architecture, contentDescription = null, modifier = Modifier.size(52.dp), tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(8.dp))
                        Text("No CAD geometry loaded yet. Open a .DXF file or add points and tap 'Plot Project'.", style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    val b = bounds!!
                    Canvas(modifier = Modifier.fillMaxSize().testTag("cad_canvas")) {
                        val pad = 40f
                        val scaleBase = minOf(
                            (size.width - 2 * pad) / b.width.toFloat(),
                            (size.height - 2 * pad) / b.height.toFloat()
                        )
                        val sTotal = scaleBase * zoomFactor
                        fun toScreen(v: Vec2D): Offset {
                            val sx = pad + ((v.x - b.minX).toFloat() * sTotal) + panOffset.x
                            val sy = pad + ((b.maxY - v.y).toFloat() * sTotal) + panOffset.y
                            return Offset(sx, sy)
                        }

                        // Subtle CAD grid
                        val gridStep = (size.width / 8f).coerceAtLeast(40f)
                        var gx = 0f
                        while (gx < size.width) {
                            drawLine(Color(0xFFE2E8F0), Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
                            gx += gridStep
                        }
                        var gy = 0f
                        while (gy < size.height) {
                            drawLine(Color(0xFFE2E8F0), Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
                            gy += gridStep
                        }

                        doc.entities.forEach { entity ->
                            if (hiddenLayers.contains(entity.layer)) return@forEach
                            val col = Color(DxfEngine.aciToArgb(entity.colorIndex))
                            when (entity) {
                                is CadEntity.PointEntity -> {
                                    val p = toScreen(entity.pos)
                                    drawCircle(col, radius = 5f, center = p)
                                    drawCircle(Color.White, radius = 2f, center = p)
                                }
                                is CadEntity.LineEntity -> {
                                    drawLine(col, toScreen(entity.start), toScreen(entity.end), strokeWidth = 2.5f)
                                }
                                is CadEntity.PolylineEntity -> {
                                    if (entity.vertices.size >= 2) {
                                        val path = Path()
                                        val first = toScreen(entity.vertices.first())
                                        path.moveTo(first.x, first.y)
                                        entity.vertices.drop(1).forEach { v ->
                                            val pt = toScreen(v)
                                            path.lineTo(pt.x, pt.y)
                                        }
                                        if (entity.isClosed) path.close()
                                        drawPath(path, col, style = Stroke(width = 2.5f))
                                    }
                                }
                                is CadEntity.CircleEntity -> {
                                    drawCircle(col, radius = (entity.radius.toFloat() * sTotal).coerceAtLeast(2f), center = toScreen(entity.center), style = Stroke(2.2f))
                                }
                                is CadEntity.ArcEntity -> {
                                    val r = (entity.radius.toFloat() * sTotal).coerceAtLeast(2f)
                                    val c = toScreen(entity.center)
                                    val sweep = ((entity.endAngleDeg - entity.startAngleDeg + 360.0) % 360.0).toFloat()
                                    drawArc(
                                        color = col,
                                        startAngle = -entity.endAngleDeg.toFloat(),
                                        sweepAngle = sweep,
                                        useCenter = false,
                                        topLeft = Offset(c.x - r, c.y - r),
                                        size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                                        style = Stroke(2.2f)
                                    )
                                }
                                is CadEntity.TextEntity -> {
                                    drawCircle(col.copy(alpha = 0.7f), radius = 3.5f, center = toScreen(entity.pos))
                                }
                            }
                        }

                        // Measurement overlay
                        if (measurePoints.isNotEmpty()) {
                            measurePoints.forEach { mp ->
                                drawCircle(Color(0xFFDC2626), radius = 7f, center = toScreen(mp))
                            }
                            for (i in 0 until measurePoints.lastIndex) {
                                drawLine(Color(0xFFDC2626), toScreen(measurePoints[i]), toScreen(measurePoints[i + 1]), strokeWidth = 3f)
                            }
                            if (measureMode == CadMeasureMode.POLY_AREA && measurePoints.size >= 3) {
                                drawLine(Color(0xFFDC2626).copy(alpha = 0.6f), toScreen(measurePoints.last()), toScreen(measurePoints.first()), strokeWidth = 2f)
                            }
                        }
                    }
                }

                // Zoom Buttons Overlay
                Column(
                    modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SmallFloatingActionButton(onClick = { zoomFactor = (zoomFactor * 1.4f).coerceAtMost(40f) }) {
                        Icon(Icons.Default.ZoomIn, contentDescription = "Zoom In")
                    }
                    SmallFloatingActionButton(onClick = { zoomFactor = (zoomFactor / 1.4f).coerceAtLeast(0.25f) }) {
                        Icon(Icons.Default.ZoomOut, contentDescription = "Zoom Out")
                    }
                    SmallFloatingActionButton(onClick = { zoomFactor = 1f; panOffset = Offset.Zero }) {
                        Icon(Icons.Default.ZoomOutMap, contentDescription = "Zoom Extents")
                    }
                }
            }

            // Bottom Inspector / Measure Readout
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    when (measureMode) {
                        CadMeasureMode.DISTANCE_2PT -> {
                            val distText = if (measurePoints.size >= 2) {
                                val d = hypot(measurePoints[1].x - measurePoints[0].x, measurePoints[1].y - measurePoints[0].y)
                                "Distance = ${fmt(d)} m (dE=${fmt(measurePoints[1].x - measurePoints[0].x)}, dN=${fmt(measurePoints[1].y - measurePoints[0].y)})"
                            } else "Tap 2 points on drawing to measure distance (${measurePoints.size}/2)"
                            Text(distText, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily), color = SurveyGreen, fontWeight = FontWeight.Bold)
                        }
                        CadMeasureMode.POLY_AREA -> {
                            val len = DxfEngine.polylineLength(measurePoints, closed = measurePoints.size >= 3)
                            val area = DxfEngine.polygonArea(measurePoints)
                            Text(
                                "Vertices: ${measurePoints.size} | Perimeter: ${fmt(len)} m | Area: ${fmt(area)} m²",
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                                color = SurveyGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        CadMeasureMode.PAN_SELECT -> {
                            Text(
                                selectedEntityInfo ?: lastCursorWorld?.let { "Cursor E=${fmt(it.x)} N=${fmt(it.y)} Z=${fmt(it.z)}" }
                                    ?: "Pinch/drag to pan & zoom • Tap entity to inspect coordinates",
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily)
                            )
                        }
                    }

                    dwgResult?.let { dwg ->
                        Surface(color = SurveyAmber.copy(alpha = 0.14f), shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "DWG: ${dwg.releaseName} (${dwg.versionCode}) — ${dwg.licenseNotice}",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLayersSheet && loadedDxf != null) {
        AlertDialog(
            onDismissRequest = { showLayersSheet = false },
            title = { Text("CAD Layers Manager") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    loadedDxf!!.layers.values.forEach { layer ->
                        val visible = !hiddenLayers.contains(layer.name)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(Modifier.size(14.dp).background(Color(DxfEngine.aciToArgb(layer.colorIndex)), RoundedCornerShape(3.dp)))
                                Text(layer.name, style = MaterialTheme.typography.bodyMedium)
                            }
                            Switch(
                                checked = visible,
                                onCheckedChange = { checked ->
                                    hiddenLayers = if (checked) hiddenLayers - layer.name else hiddenLayers + layer.name
                                }
                            )
                        }
                    }
                }
            },
            confirmButton = { Button(onClick = { showLayersSheet = false }) { Text("Done") } }
        )
    }
}

private fun findNearestSnap(entities: List<CadEntity>, wx: Double, wy: Double, maxDist: Double): Vec2D? {
    var best: Vec2D? = null
    var bestDist = maxDist
    fun check(v: Vec2D) {
        val d = hypot(v.x - wx, v.y - wy)
        if (d < bestDist) {
            bestDist = d
            best = v
        }
    }
    entities.forEach { e ->
        when (e) {
            is CadEntity.PointEntity -> check(e.pos)
            is CadEntity.LineEntity -> { check(e.start); check(e.end) }
            is CadEntity.PolylineEntity -> e.vertices.forEach(::check)
            is CadEntity.CircleEntity -> check(e.center)
            is CadEntity.ArcEntity -> check(e.center)
            is CadEntity.TextEntity -> check(e.pos)
        }
    }
    return best
}

private fun findNearestEntity(entities: List<CadEntity>, wx: Double, wy: Double, maxDist: Double): CadEntity? {
    var best: CadEntity? = null
    var bestDist = maxDist
    entities.forEach { e ->
        val d = when (e) {
            is CadEntity.PointEntity -> hypot(e.pos.x - wx, e.pos.y - wy)
            is CadEntity.LineEntity -> minOf(hypot(e.start.x - wx, e.start.y - wy), hypot(e.end.x - wx, e.end.y - wy))
            is CadEntity.PolylineEntity -> e.vertices.minOfOrNull { hypot(it.x - wx, it.y - wy) } ?: Double.MAX_VALUE
            is CadEntity.CircleEntity -> kotlin.math.abs(hypot(e.center.x - wx, e.center.y - wy) - e.radius)
            is CadEntity.ArcEntity -> kotlin.math.abs(hypot(e.center.x - wx, e.center.y - wy) - e.radius)
            is CadEntity.TextEntity -> hypot(e.pos.x - wx, e.pos.y - wy)
        }
        if (d < bestDist) {
            bestDist = d
            best = e
        }
    }
    return best
}

private fun fmt(v: Double): String = String.format(Locale.US, "%.3f", v)
