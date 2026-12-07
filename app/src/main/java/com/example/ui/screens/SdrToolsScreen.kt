package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.example.engine.SdrComparisonReport
import com.example.engine.SdrEngine
import com.example.engine.SdrExportConfig
import com.example.ui.i18n.LocalStrings
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SurveyAmber
import com.example.ui.theme.SurveyGreen
import com.example.ui.viewmodel.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SdrToolsScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onViewOnCad: () -> Unit
) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val activePoints by vm.activePoints.collectAsState()
    val settings by vm.settings.collectAsState()
    val lastSdr by vm.lastSdrImport.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = if (s.isArabic) listOf("استيراد وعرض", "تصدير SDR", "معالجة مجمعة")
    else listOf("Import & View", "Export SDR", "Batch Tools")

    // Import multiple SDR files via SAF
    val multiSdrLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            val loaded = uris.mapNotNull { uri ->
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
                if (text != null) (uri.lastPathSegment ?: "file.sdr") to text else null
            }
            if (loaded.isNotEmpty()) vm.importSdrTexts(loaded)
        }
    }

    // Export config state
    var jobName by remember { mutableStateOf("job 1") }
    var startPt by remember { mutableStateOf("1") }
    var expDate by remember { mutableStateOf(SimpleDateFormat("dd-MMM-yy", Locale.US).format(Date())) }
    var expTime by remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.US).format(Date())) }
    var deviceType by remember { mutableStateOf("SOKKIA SET") }
    var deviceVer by remember { mutableStateOf("SET530R") }
    var sdrVer by remember { mutableStateOf("SDR33") }
    var prismH by remember { mutableStateOf(settings.defaultPrismHeight.toString()) }
    var scaleFactor by remember { mutableStateOf(settings.defaultScaleFactor.toString()) }
    var coordOrder by remember { mutableStateOf("NEZ") }
    var roundTripStatus by remember { mutableStateOf<String?>(null) }

    val exportSdrLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        uri?.let {
            val cfg = SdrExportConfig(
                jobName = jobName.ifBlank { "job 1" },
                startingPointNumber = startPt.toIntOrNull() ?: 1,
                date = expDate,
                time = expTime,
                deviceType = deviceType,
                deviceVersion = deviceVer,
                sdrVersion = sdrVer,
                scaleFactor = scaleFactor.toDoubleOrNull() ?: 1.0,
                prismHeight = prismH.toDoubleOrNull() ?: 1.55,
                coordinateOrder = coordOrder
            )
            vm.exportSdrToUri(context, it, cfg, activePoints)
        }
    }

    // Batch compare state
    var compareFileA by remember { mutableStateOf<List<SurveyPointEntity>>(emptyList()) }
    var compareFileB by remember { mutableStateOf<List<SurveyPointEntity>>(emptyList()) }
    var compareReport by remember { mutableStateOf<SdrComparisonReport?>(null) }
    var batchSplitSummary by remember { mutableStateOf<String?>(null) }

    val pickCompareALauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            val txt = context.contentResolver.openInputStream(it)?.bufferedReader()?.readText().orEmpty()
            compareFileA = SdrEngine.parseSdr(txt, fileName = "FileA").points
        }
    }
    val pickCompareBLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            val txt = context.contentResolver.openInputStream(it)?.bufferedReader()?.readText().orEmpty()
            compareFileB = SdrEngine.parseSdr(txt, fileName = "FileB").points
        }
    }

    Scaffold(
        topBar = {
            MoreSdrTopBar(
                title = s.toolSdr,
                subtitle = "Sokkia SDR33 / SDR20 / SDR24 Engine",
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
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(title, maxLines = 1) }
                    )
                }
            }

            when (selectedTab) {
                0 -> {
                    // Import & Viewer
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            SectionCard(title = "Import SDR Files (Multi-File Supported)") {
                                Button(
                                    onClick = { multiSdrLauncher.launch(arrayOf("*/*")) },
                                    modifier = Modifier.fillMaxWidth().testTag("import_sdr_btn")
                                ) {
                                    Icon(Icons.Default.FileOpen, contentDescription = null)
                                    Spacer(Modifier.width(8.dp))
                                    Text(if (s.isArabic) "اختيار ملف أو عدة ملفات SDR" else "Select SDR File(s)")
                                }
                                lastSdr?.let { info ->
                                    HorizontalDivider()
                                    MetricRow("Detected Version", info.header.sdrVersion, highlight = true)
                                    MetricRow("Job Name", info.header.jobName)
                                    MetricRow("Device", "${info.header.deviceType} ${info.header.deviceVersion}".trim().ifBlank { "N/A" })
                                    MetricRow("Date / Time", "${info.header.date} ${info.header.time}".trim().ifBlank { "N/A" })
                                    info.header.prismHeight?.let { MetricRow("Prism Height", "$it m") }
                                    MetricRow("Points Parsed", "${info.points.size} (${info.observations.size} raw obs)")
                                    if (info.warnings.isNotEmpty()) {
                                        Text(
                                            text = "Warnings (${info.warnings.size}): ${info.warnings.take(3).joinToString(" | ")}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = SurveyAmber
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            SectionCard(title = "Active SDR / Project Table (${activePoints.size} pts)") {
                                if (activePoints.isEmpty()) {
                                    Text(
                                        "No points in active project. Import an SDR file above or add points in Point Manager.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text("No.", fontWeight = FontWeight.Bold, modifier = Modifier.width(60.dp))
                                        Text("Code", fontWeight = FontWeight.Bold, modifier = Modifier.width(70.dp))
                                        Text("Northing", fontWeight = FontWeight.Bold, modifier = Modifier.width(105.dp))
                                        Text("Easting", fontWeight = FontWeight.Bold, modifier = Modifier.width(105.dp))
                                        Text("Elev", fontWeight = FontWeight.Bold, modifier = Modifier.width(75.dp))
                                        Text("Desc", fontWeight = FontWeight.Bold, modifier = Modifier.width(110.dp))
                                    }
                                    HorizontalDivider()
                                }
                            }
                        }

                        items(activePoints.take(200), key = { it.id }) { pt ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(pt.pointNumber, fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold, modifier = Modifier.width(60.dp))
                                    Text(pt.code.ifBlank { "-" }, modifier = Modifier.width(70.dp))
                                    Text(String.format(Locale.US, "%.3f", pt.northing), fontFamily = JetBrainsMonoFamily, modifier = Modifier.width(105.dp))
                                    Text(String.format(Locale.US, "%.3f", pt.easting), fontFamily = JetBrainsMonoFamily, modifier = Modifier.width(105.dp))
                                    Text(String.format(Locale.US, "%.3f", pt.elevation), fontFamily = JetBrainsMonoFamily, modifier = Modifier.width(75.dp))
                                    Text(pt.description.ifBlank { "-" }, modifier = Modifier.width(110.dp))
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Export SDR
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SectionCard(title = "SDR Export Configuration") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = jobName, onValueChange = { jobName = it }, label = { Text("Job Name") }, singleLine = true, modifier = Modifier.weight(1f))
                                NumericField(value = startPt, onValueChange = { startPt = it }, label = "Start Pt #", modifier = Modifier.weight(0.7f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = expDate, onValueChange = { expDate = it }, label = { Text("Date") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = expTime, onValueChange = { expTime = it }, label = { Text("Time") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = deviceType, onValueChange = { deviceType = it }, label = { Text("Device Type") }, singleLine = true, modifier = Modifier.weight(1f))
                                OutlinedTextField(value = deviceVer, onValueChange = { deviceVer = it }, label = { Text("Device Version") }, singleLine = true, modifier = Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(selected = sdrVer == "SDR33", onClick = { sdrVer = "SDR33" }, label = { Text("SDR33 V04-01") })
                                FilterChip(selected = sdrVer == "SDR20", onClick = { sdrVer = "SDR20" }, label = { Text("SDR20 V03-01") })
                                FilterChip(selected = coordOrder == "NEZ", onClick = { coordOrder = "NEZ" }, label = { Text("NEZ") })
                                FilterChip(selected = coordOrder == "ENZ", onClick = { coordOrder = "ENZ" }, label = { Text("ENZ") })
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NumericField(value = prismH, onValueChange = { prismH = it }, label = "Prism Height (m)", modifier = Modifier.weight(1f))
                                NumericField(value = scaleFactor, onValueChange = { scaleFactor = it }, label = "Scale Factor", modifier = Modifier.weight(1f))
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = {
                                        val cfg = SdrExportConfig(
                                            jobName = jobName,
                                            startingPointNumber = startPt.toIntOrNull() ?: 1,
                                            date = expDate,
                                            time = expTime,
                                            deviceType = deviceType,
                                            deviceVersion = deviceVer,
                                            sdrVersion = sdrVer,
                                            scaleFactor = scaleFactor.toDoubleOrNull() ?: 1.0,
                                            prismHeight = prismH.toDoubleOrNull() ?: 1.55,
                                            coordinateOrder = coordOrder
                                        )
                                        val (text, ok) = SdrEngine.exportSdr(activePoints, cfg)
                                        roundTripStatus = "Round-trip verify: ${if (ok) "PASSED" else "MISMATCH"} (${text.lines().size} lines, ${activePoints.size} pts)"
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Verify Preview")
                                }
                                Button(
                                    onClick = { exportSdrLauncher.launch("${jobName.replace(" ", "_")}.sdr") },
                                    enabled = activePoints.isNotEmpty(),
                                    modifier = Modifier.weight(1f).testTag("export_sdr_btn")
                                ) {
                                    Icon(Icons.Default.Save, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text(s.exportLabel)
                                }
                            }

                            roundTripStatus?.let { msg ->
                                Text(msg, style = MaterialTheme.typography.labelMedium, color = SurveyGreen, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                2 -> {
                    // Batch Processing
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SectionCard(title = "Batch SDR Merge, Split & Compare") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(onClick = { pickCompareALauncher.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f)) {
                                    Text("Load File A (${compareFileA.size})")
                                }
                                OutlinedButton(onClick = { pickCompareBLauncher.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f)) {
                                    Text("Load File B (${compareFileB.size})")
                                }
                            }
                            Button(
                                onClick = {
                                    val setA = compareFileA.ifEmpty { activePoints }
                                    val setB = compareFileB.ifEmpty { activePoints }
                                    compareReport = SdrEngine.comparePointSets(setA, setB)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Compare Points (Duplicates / Identical / Deltas)")
                            }
                            OutlinedButton(
                                onClick = {
                                    val groups = SdrEngine.splitByCode(activePoints)
                                    batchSplitSummary = groups.entries.joinToString("\n") { (code, list) ->
                                        "Code '$code': ${list.size} points"
                                    }.ifBlank { "No points in active project" }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Split Active Points by Code")
                            }

                            batchSplitSummary?.let { summary ->
                                Text(summary, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily))
                            }

                            compareReport?.let { rep ->
                                HorizontalDivider()
                                MetricRow("Duplicate Point Numbers", rep.duplicatePointNumbers.size.toString())
                                MetricRow("Identical Coordinates", rep.identicalPoints.size.toString(), highlight = true)
                                MetricRow("Coordinate Differences", rep.coordinateDifferences.size.toString())
                                MetricRow("Only in First / Second", "${rep.onlyInFirst.size} / ${rep.onlyInSecond.size}")
                                rep.coordinateDifferences.take(10).forEach { d ->
                                    Text(
                                        text = "#${d.pointNumber}: dN=${String.format(Locale.US, "%+.3f", d.dN)} dE=${String.format(Locale.US, "%+.3f", d.dE)} dZ=${String.format(Locale.US, "%+.3f", d.dZ)}",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
