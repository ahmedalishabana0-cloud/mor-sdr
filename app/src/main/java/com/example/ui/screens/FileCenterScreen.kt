package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.engine.*
import com.example.ui.i18n.LocalStrings
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SurveyAmber
import com.example.ui.theme.SurveyGreen
import com.example.ui.viewmodel.MainViewModel
import java.util.Locale

@Composable
fun FileCenterScreen(vm: MainViewModel, onBack: () -> Unit) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val points by vm.activePoints.collectAsState()
    val settings by vm.settings.collectAsState()
    val history by vm.activeHistory.collectAsState()

    var delimiter by remember { mutableStateOf(',') }
    var decimalSep by remember { mutableStateOf('.') }
    var hasHeader by remember { mutableStateOf(true) }
    var coordOrderPreset by remember { mutableStateOf("Pt, N, E, Z, Code") }

    var previewFileName by remember { mutableStateOf<String?>(null) }
    var previewReport by remember { mutableStateOf<PointImportReport?>(null) }

    fun selectedColumns(): List<PointColumnField> = when (coordOrderPreset) {
        "Pt, E, N, Z, Code" -> listOf(
            PointColumnField.POINT_NUMBER, PointColumnField.EASTING,
            PointColumnField.NORTHING, PointColumnField.ELEVATION, PointColumnField.CODE
        )
        "Pt, N, E, Z, Desc" -> listOf(
            PointColumnField.POINT_NUMBER, PointColumnField.NORTHING,
            PointColumnField.EASTING, PointColumnField.ELEVATION, PointColumnField.DESCRIPTION
        )
        else -> listOf(
            PointColumnField.POINT_NUMBER, PointColumnField.NORTHING,
            PointColumnField.EASTING, PointColumnField.ELEVATION, PointColumnField.CODE
        )
    }

    val openDelimitedLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            val text = context.contentResolver.openInputStream(it)?.bufferedReader()?.readText().orEmpty()
            val name = it.lastPathSegment ?: "points.txt"
            previewFileName = name
            previewReport = PointFileEngine.parseDelimited(
                text,
                DelimitedImportConfig(delimiter, decimalSep, hasHeader, selectedColumns()),
                settings.activeProjectId,
                name
            )
        }
    }

    val openXlsxLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            val name = it.lastPathSegment ?: "points.xlsx"
            previewFileName = name
            context.contentResolver.openInputStream(it)?.use { stream ->
                previewReport = PointFileEngine.parseXlsx(stream, settings.activeProjectId, name)
            }
        }
    }

    val openDxfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            val text = context.contentResolver.openInputStream(it)?.bufferedReader()?.readText().orEmpty()
            val name = it.lastPathSegment ?: "cad.dxf"
            val doc = DxfEngine.parseDxf(text)
            val pts = doc.extractPoints()
            previewFileName = name
            previewReport = PointImportReport(pts, doc.warnings, doc.entities.size)
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let {
            val text = PointFileEngine.exportDelimited(points, delimiter, decimalSep, true, settings.decimalPrecision)
            context.contentResolver.openOutputStream(it)?.use { os -> os.write(text.toByteArray()) }
            vm.showMessage("Exported CSV (${points.size} pts)")
        }
    }

    val exportTxtLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        uri?.let {
            val text = PointFileEngine.exportDelimited(points, '\t', decimalSep, true, settings.decimalPrecision)
            context.contentResolver.openOutputStream(it)?.use { os -> os.write(text.toByteArray()) }
            vm.showMessage("Exported TXT (${points.size} pts)")
        }
    }

    val exportXlsxLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    ) { uri ->
        uri?.let {
            context.contentResolver.openOutputStream(it)?.use { os -> PointFileEngine.exportXlsx(points, os) }
            vm.showMessage("Exported XLSX (${points.size} pts)")
        }
    }

    val exportDxfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/dxf")) { uri ->
        uri?.let {
            val dxf = DxfEngine.exportDxf(points)
            context.contentResolver.openOutputStream(it)?.use { os -> os.write(dxf.toByteArray()) }
            vm.showMessage("Exported DXF (${points.size} pts)")
        }
    }

    val exportPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        uri?.let {
            context.contentResolver.openOutputStream(it)?.use { os ->
                PointFileEngine.exportSurveyPdf("MORESDR Survey Export", "Points: ${points.size}", points, os)
            }
            vm.showMessage("Exported PDF report")
        }
    }

    Scaffold(
        topBar = {
            MoreSdrTopBar(
                title = s.toolFileCenter,
                subtitle = "SAF Zero-Permission • SDR / CSV / TXT / XLSX / DXF / PDF",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard(title = "Import Parser Configuration") {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = delimiter == ',', onClick = { delimiter = ',' }, label = { Text("Comma (,)") })
                    FilterChip(selected = delimiter == ';', onClick = { delimiter = ';' }, label = { Text("Semicolon (;)") })
                    FilterChip(selected = delimiter == '\t', onClick = { delimiter = '\t' }, label = { Text("Tab") })
                    FilterChip(selected = delimiter == ' ', onClick = { delimiter = ' ' }, label = { Text("Space") })
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = decimalSep == '.', onClick = { decimalSep = '.' }, label = { Text("Decimal '.'") })
                    FilterChip(selected = decimalSep == ',', onClick = { decimalSep = ',' }, label = { Text("Decimal ','") })
                    FilterChip(selected = hasHeader, onClick = { hasHeader = !hasHeader }, label = { Text("Skip Header Row") })
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Pt, N, E, Z, Code", "Pt, E, N, Z, Code", "Pt, N, E, Z, Desc").forEach { preset ->
                        FilterChip(selected = coordOrderPreset == preset, onClick = { coordOrderPreset = preset }, label = { Text(preset) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(onClick = { openDelimitedLauncher.launch(arrayOf("text/*", "*/*")) }, modifier = Modifier.weight(1f)) { Text("Preview CSV/TXT") }
                    Button(onClick = { openXlsxLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f)) { Text("Preview XLSX") }
                    OutlinedButton(onClick = { openDxfLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f)) { Text("Preview DXF") }
                }
            }

            previewReport?.let { rep ->
                SectionCard(title = "Import Preview: ${previewFileName ?: ""}") {
                    MetricRow("Valid Points Found", rep.points.size.toString(), highlight = true)
                    MetricRow("Skipped / Error Rows", rep.skippedRows.size.toString())
                    if (rep.skippedRows.isNotEmpty()) {
                        Text(rep.skippedRows.take(3).joinToString("\n"), style = MaterialTheme.typography.labelSmall, color = SurveyAmber)
                    }
                    rep.points.take(5).forEach { pt ->
                        Text(
                            "#${pt.pointNumber} | N=${String.format(Locale.US, "%.3f", pt.northing)} E=${String.format(Locale.US, "%.3f", pt.easting)} Z=${String.format(Locale.US, "%.3f", pt.elevation)} [${pt.code}]",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily)
                        )
                    }
                    Button(
                        onClick = {
                            vm.importPointsBatch(rep.points, "FileCenter", previewFileName ?: "import", "${rep.skippedRows.size} skipped")
                            previewReport = null
                        },
                        enabled = rep.points.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = SurveyGreen),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Confirm & Import ${rep.points.size} Points to Active Project") }
                }
            }

            SectionCard(title = "Export Active Project (${points.size} pts)") {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { exportCsvLauncher.launch("moresdr_points.csv") }) { Text("Export CSV") }
                    FilledTonalButton(onClick = { exportTxtLauncher.launch("moresdr_points.txt") }) { Text("Export TXT") }
                    FilledTonalButton(onClick = { exportXlsxLauncher.launch("moresdr_points.xlsx") }) { Text("Export XLSX") }
                    FilledTonalButton(onClick = { exportDxfLauncher.launch("moresdr_drawing.dxf") }) { Text("Export DXF") }
                    FilledTonalButton(onClick = { exportPdfLauncher.launch("moresdr_report.pdf") }) { Text("Export PDF") }
                }
            }

            if (history.isNotEmpty()) {
                SectionCard(title = "Recent Import / Export Log") {
                    history.take(12).forEach { h ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${h.operation} [${h.format}] ${h.fileName}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text("${h.pointCount} pts • ${h.status}", style = MaterialTheme.typography.labelSmall, color = SurveyGreen, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
