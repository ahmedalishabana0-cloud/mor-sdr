package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.SurveyPointEntity
import com.example.engine.DelimitedImportConfig
import com.example.engine.DxfEngine
import com.example.engine.PointFileEngine
import com.example.engine.SurveyMathEngine
import com.example.ui.i18n.LocalStrings
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SurveyAmber
import com.example.ui.theme.SurveyGreen
import com.example.ui.viewmodel.MainViewModel
import java.util.Locale

enum class PointSortMode { NUMBER, CODE, ELEVATION }

@Composable
fun PointManagerScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onViewOnCad: () -> Unit
) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val points by vm.activePoints.collectAsState()
    val settings by vm.settings.collectAsState()
    val precision = settings.decimalPrecision

    var searchQuery by remember { mutableStateOf("") }
    var sortMode by remember { mutableStateOf(PointSortMode.NUMBER) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var editPoint by remember { mutableStateOf<SurveyPointEntity?>(null) }
    var showBulkCodeDialog by remember { mutableStateOf(false) }
    var showRenumberDialog by remember { mutableStateOf(false) }
    var analysisSummary by remember { mutableStateOf<String?>(null) }

    val importCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            val text = context.contentResolver.openInputStream(it)?.bufferedReader()?.readText().orEmpty()
            if (text.isNotBlank()) vm.importDelimitedText(text, DelimitedImportConfig(), it.lastPathSegment ?: "points.csv")
        }
    }

    val importXlsxLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            context.contentResolver.openInputStream(it)?.use { stream ->
                val rep = PointFileEngine.parseXlsx(stream, settings.activeProjectId, it.lastPathSegment ?: "points.xlsx")
                vm.importPointsBatch(rep.points, "XLSX", it.lastPathSegment ?: "points.xlsx", "${rep.skippedRows.size} skipped")
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let {
            val out = PointFileEngine.exportDelimited(points, precision = precision)
            context.contentResolver.openOutputStream(it)?.use { os -> os.write(out.toByteArray()) }
            vm.showMessage("Exported ${points.size} points to CSV")
        }
    }

    val exportXlsxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        uri?.let {
            context.contentResolver.openOutputStream(it)?.use { os -> PointFileEngine.exportXlsx(points, os) }
            vm.showMessage("Exported ${points.size} points to XLSX")
        }
    }

    val exportPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        uri?.let {
            context.contentResolver.openOutputStream(it)?.use { os ->
                PointFileEngine.exportSurveyPdf("Survey Points Schedule", "Total Points: ${points.size}", points, os)
            }
            vm.showMessage("Exported PDF report")
        }
    }

    val filtered = remember(points, searchQuery, sortMode) {
        val q = searchQuery.trim().lowercase(Locale.US)
        val base = if (q.isEmpty()) points else points.filter {
            it.pointNumber.lowercase(Locale.US).contains(q) ||
                it.code.lowercase(Locale.US).contains(q) ||
                it.description.lowercase(Locale.US).contains(q)
        }
        when (sortMode) {
            PointSortMode.NUMBER -> base.sortedBy { it.pointNumber.toIntOrNull() ?: Int.MAX_VALUE }
            PointSortMode.CODE -> base.sortedBy { it.code }
            PointSortMode.ELEVATION -> base.sortedBy { it.elevation }
        }
    }

    val duplicateNumbers = remember(points) {
        points.groupBy { it.pointNumber }.filter { it.value.size > 1 }.keys
    }

    Scaffold(
        topBar = {
            MoreSdrTopBar(
                title = s.toolPoints,
                subtitle = "${filtered.size} / ${points.size} ${s.pointsCountLabel} • ${settings.distanceUnit}",
                onBack = onBack,
                actions = {
                    IconButton(onClick = {
                        vm.buildDxfFromActivePoints()
                        onViewOnCad()
                    }) {
                        Icon(Icons.Default.Architecture, contentDescription = "View on CAD")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    val nextNum = (points.mapNotNull { it.pointNumber.toIntOrNull() }.maxOrNull() ?: 0) + 1
                    editPoint = SurveyPointEntity(
                        projectId = settings.activeProjectId,
                        pointNumber = nextNum.toString(),
                        northing = 0.0,
                        easting = 0.0
                    )
                },
                modifier = Modifier.testTag("add_point_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = s.addLabel)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(s.searchPlaceholder) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("point_search_input")
            )

            // Action chips strip
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = sortMode == PointSortMode.NUMBER,
                    onClick = { sortMode = PointSortMode.NUMBER },
                    label = { Text("Sort: No.") }
                )
                FilterChip(
                    selected = sortMode == PointSortMode.CODE,
                    onClick = { sortMode = PointSortMode.CODE },
                    label = { Text("Sort: Code") }
                )
                FilterChip(
                    selected = sortMode == PointSortMode.ELEVATION,
                    onClick = { sortMode = PointSortMode.ELEVATION },
                    label = { Text("Sort: Elev") }
                )
                AssistChip(onClick = { importCsvLauncher.launch(arrayOf("text/*", "*/*")) }, label = { Text("Import CSV/TXT") })
                AssistChip(onClick = { importXlsxLauncher.launch(arrayOf("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "*/*")) }, label = { Text("Import XLSX") })
                AssistChip(onClick = { exportCsvLauncher.launch("survey_points.csv") }, label = { Text("CSV") })
                AssistChip(onClick = { exportXlsxLauncher.launch("survey_points.xlsx") }, label = { Text("XLSX") })
                AssistChip(onClick = { exportPdfLauncher.launch("survey_points.pdf") }, label = { Text("PDF") })
                AssistChip(onClick = { showBulkCodeDialog = true }, label = { Text("Codes") })
                AssistChip(onClick = { showRenumberDialog = true }, label = { Text("Renumber") })
            }

            // Duplicate Warning + Selection Geometry Bar
            if (duplicateNumbers.isNotEmpty()) {
                Surface(
                    color = SurveyAmber.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Duplicate point numbers detected: ${duplicateNumbers.take(5).joinToString()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = SurveyAmber,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            if (selectedIds.isNotEmpty()) {
                val chosen = points.filter { selectedIds.contains(it.id) }
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("${chosen.size} selected", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (chosen.size == 2) {
                                TextButton(onClick = {
                                    val inv = SurveyMathEngine.inverse(
                                        chosen[0].northing, chosen[0].easting, chosen[0].elevation,
                                        chosen[1].northing, chosen[1].easting, chosen[1].elevation
                                    )
                                    analysisSummary = "Inverse ${chosen[0].pointNumber}→${chosen[1].pointNumber}: HD=${fmt(inv.horizontalDistance, precision)}m | Az=${String.format(Locale.US, "%.4f", inv.azimuthDeg)}° | dZ=${fmt(inv.deltaZ, precision)}m"
                                }) { Text("Distance") }
                            }
                            if (chosen.size >= 3) {
                                TextButton(onClick = {
                                    val area = SurveyMathEngine.shoelaceArea(chosen.map { it.easting to it.northing })
                                    analysisSummary = "Polygon Area (${chosen.size} pts): ${fmt(area, precision)} m²"
                                }) { Text("Area") }
                            }
                            TextButton(onClick = {
                                vm.deletePoints(selectedIds.toList())
                                selectedIds = emptySet()
                            }) { Text(s.delete, color = MaterialTheme.colorScheme.error) }
                            TextButton(onClick = { selectedIds = emptySet() }) { Text("Clear") }
                        }
                    }
                }
            }

            analysisSummary?.let { msg ->
                Surface(
                    color = SurveyGreen.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(msg, style = MaterialTheme.typography.labelMedium, color = SurveyGreen, modifier = Modifier.weight(1f))
                        IconButton(onClick = { analysisSummary = null }, modifier = Modifier.size(20.dp)) {
                            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (s.isArabic) "لا توجد نقاط بعد. أضف نقطة يدوياً أو استورد ملف SDR / CSV / XLSX."
                        else "No points yet. Tap + to add manually or import SDR / CSV / XLSX / DXF.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(filtered, key = { it.id }) { pt ->
                        val isSelected = selectedIds.contains(pt.id)
                        Card(
                            onClick = {
                                selectedIds = if (isSelected) selectedIds - pt.id else selectedIds + pt.id
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                if (isSelected) 2.dp else 1.dp,
                                if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            ),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = "#${pt.pointNumber}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (pt.code.isNotBlank()) {
                                            Surface(
                                                color = MaterialTheme.colorScheme.secondaryContainer,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = pt.code,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    Row {
                                        IconButton(onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(
                                                ClipData.newPlainText(
                                                    "Coord",
                                                    "${pt.pointNumber}, ${fmt(pt.northing, precision)}, ${fmt(pt.easting, precision)}, ${fmt(pt.elevation, precision)}"
                                                )
                                            )
                                            vm.showMessage("Copied coordinates of #${pt.pointNumber}")
                                        }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(16.dp))
                                        }
                                        IconButton(onClick = { editPoint = pt }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                                Text(
                                    text = "N: ${fmt(pt.northing, precision)}   E: ${fmt(pt.easting, precision)}   Z: ${fmt(pt.elevation, precision)}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily)
                                )
                                if (pt.description.isNotBlank() || pt.source.isNotBlank()) {
                                    Text(
                                        text = "${pt.description} • ${pt.source}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editPoint?.let { initial ->
        PointEditorDialog(
            point = initial,
            onDismiss = { editPoint = null },
            onSave = { saved ->
                vm.addOrUpdatePoint(saved)
                editPoint = null
            }
        )
    }

    if (showBulkCodeDialog) {
        var fromCode by remember { mutableStateOf("") }
        var toCode by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBulkCodeDialog = false },
            title = { Text("Bulk Replace Code") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = fromCode, onValueChange = { fromCode = it }, label = { Text("From Code (blank = all)") })
                    OutlinedTextField(value = toCode, onValueChange = { toCode = it }, label = { Text("New Code") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val targets = points.filter { fromCode.isBlank() || it.code.equals(fromCode, ignoreCase = true) }
                    targets.forEach { vm.addOrUpdatePoint(it.copy(code = toCode.trim())) }
                    showBulkCodeDialog = false
                }) { Text(s.save) }
            },
            dismissButton = { TextButton(onClick = { showBulkCodeDialog = false }) { Text(s.cancel) } }
        )
    }

    if (showRenumberDialog) {
        var startNum by remember { mutableStateOf("1") }
        var prefix by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRenumberDialog = false },
            title = { Text("Renumber Points") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericField(value = startNum, onValueChange = { startNum = it }, label = "Starting Number")
                    OutlinedTextField(value = prefix, onValueChange = { prefix = it }, label = { Text("Prefix (optional)") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val start = startNum.toIntOrNull() ?: 1
                    points.forEachIndexed { idx, pt ->
                        vm.addOrUpdatePoint(pt.copy(pointNumber = "$prefix${start + idx}"))
                    }
                    showRenumberDialog = false
                }) { Text(s.save) }
            },
            dismissButton = { TextButton(onClick = { showRenumberDialog = false }) { Text(s.cancel) } }
        )
    }
}

@Composable
fun PointEditorDialog(
    point: SurveyPointEntity,
    onDismiss: () -> Unit,
    onSave: (SurveyPointEntity) -> Unit
) {
    val s = LocalStrings.current
    var ptNum by remember { mutableStateOf(point.pointNumber) }
    var code by remember { mutableStateOf(point.code) }
    var n by remember { mutableStateOf(point.northing.toString()) }
    var e by remember { mutableStateOf(point.easting.toString()) }
    var z by remember { mutableStateOf(point.elevation.toString()) }
    var desc by remember { mutableStateOf(point.description) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (point.id == 0L) "Add Point" else "Edit Point #${point.pointNumber}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = ptNum, onValueChange = { ptNum = it }, label = { Text("Pt No.") }, singleLine = true, modifier = Modifier.weight(1f).testTag("pt_num_input"))
                    OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Code") }, singleLine = true, modifier = Modifier.weight(1f).testTag("pt_code_input"))
                }
                NumericField(value = n, onValueChange = { n = it }, label = "Northing (N)", tag = "pt_n_input")
                NumericField(value = e, onValueChange = { e = it }, label = "Easting (E)", tag = "pt_e_input")
                NumericField(value = z, onValueChange = { z = it }, label = "Elevation (Z)", tag = "pt_z_input")
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val nv = n.toDoubleOrNull()
                    val ev = e.toDoubleOrNull()
                    val zv = z.toDoubleOrNull() ?: 0.0
                    if (ptNum.isNotBlank() && nv != null && ev != null) {
                        onSave(
                            point.copy(
                                pointNumber = ptNum.trim(),
                                code = code.trim(),
                                northing = nv,
                                easting = ev,
                                elevation = zv,
                                description = desc.trim()
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("save_point_btn")
            ) { Text(s.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } }
    )
}

private fun fmt(v: Double, precision: Int): String = String.format(Locale.US, "%.${precision}f", v)
