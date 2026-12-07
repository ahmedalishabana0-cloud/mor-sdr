package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.SurveyPointEntity
import com.example.engine.*
import com.example.ui.i18n.LocalStrings
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SurveyAmber
import com.example.ui.theme.SurveyGreen
import com.example.ui.viewmodel.MainViewModel
import java.util.Locale
import kotlin.math.abs

enum class SurveyCalcTool(val label: String) {
    INVERSE("Inverse"),
    POLAR("Polar / Coord"),
    AREA("Area"),
    INTERSECTION("Intersection"),
    RESECTION("Resection"),
    OFFSET("Offset"),
    CURVE("Horz Curve"),
    CUT_FILL("Cut & Fill / Slope"),
    VOLUME("Volume")
}

@Composable
fun SurveyCalculationsScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val s = LocalStrings.current
    val settings by vm.settings.collectAsState()
    var selectedTool by remember { mutableStateOf(SurveyCalcTool.INVERSE) }

    var aN by remember { mutableStateOf("3325200.000") }
    var aE by remember { mutableStateOf("329900.000") }
    var aZ by remember { mutableStateOf("25.000") }
    var bN by remember { mutableStateOf("3325285.000") }
    var bE by remember { mutableStateOf("329950.000") }
    var bZ by remember { mutableStateOf("26.500") }

    var azInput by remember { mutableStateOf("45.0") }
    var distInput by remember { mutableStateOf("100.0") }
    var dzInput by remember { mutableStateOf("1.25") }

    var az2Input by remember { mutableStateOf("315.0") }
    var cN by remember { mutableStateOf("3325220.000") }
    var cE by remember { mutableStateOf("330010.000") }
    var radiusInput by remember { mutableStateOf("150.0") }
    var deltaInput by remember { mutableStateOf("32.5") }
    var area1Input by remember { mutableStateOf("42.5") }
    var areaMidInput by remember { mutableStateOf("48.0") }
    var area2Input by remember { mutableStateOf("55.2") }
    var lenInput by remember { mutableStateOf("25.0") }
    var polyPointsText by remember { mutableStateOf("0,0\n100,0\n100,50\n0,50") }

    var outputLines by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var formulaText by remember { mutableStateOf("") }
    var saveablePoint by remember { mutableStateOf<Triple<Double, Double, Double>?>(null) }

    Scaffold(
        topBar = { MoreSdrTopBar(title = s.toolCalcSurvey, subtitle = "COGO, Curves, Resection, Cut/Fill & Volumes", onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SurveyCalcTool.entries.forEach { tool ->
                    FilterChip(
                        selected = selectedTool == tool,
                        onClick = { selectedTool = tool; outputLines = emptyList(); saveablePoint = null },
                        label = { Text(tool.label) }
                    )
                }
            }

            SectionCard(title = selectedTool.label) {
                when (selectedTool) {
                    SurveyCalcTool.INVERSE -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumericField(aN, { aN = it }, "P1 N", Modifier.weight(1f))
                            NumericField(aE, { aE = it }, "P1 E", Modifier.weight(1f))
                            NumericField(aZ, { aZ = it }, "P1 Z", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumericField(bN, { bN = it }, "P2 N", Modifier.weight(1f))
                            NumericField(bE, { bE = it }, "P2 E", Modifier.weight(1f))
                            NumericField(bZ, { bZ = it }, "P2 Z", Modifier.weight(1f))
                        }
                        Button(onClick = {
                            val r = SurveyMathEngine.inverse(
                                aN.toDoubleOrNull() ?: 0.0, aE.toDoubleOrNull() ?: 0.0, aZ.toDoubleOrNull() ?: 0.0,
                                bN.toDoubleOrNull() ?: 0.0, bE.toDoubleOrNull() ?: 0.0, bZ.toDoubleOrNull() ?: 0.0
                            )
                            formulaText = "Az = atan2(dE, dN) | HD = hypot(dN, dE) | Grade% = (dZ/HD)*100"
                            outputLines = listOf(
                                "Azimuth" to CoordinateEngine.ddToDms(r.azimuthDeg).format(),
                                "Bearing" to r.bearingText,
                                "Horizontal Distance" to "${fmt(r.horizontalDistance)} m",
                                "Slope Distance" to "${fmt(r.slopeDistance)} m",
                                "dN / dE / dZ" to "${fmt(r.deltaN)} / ${fmt(r.deltaE)} / ${fmt(r.deltaZ)} m",
                                "Grade / Slope" to "${String.format(Locale.US, "%.3f", r.gradePercent)}%"
                            )
                        }, modifier = Modifier.fillMaxWidth().testTag("calc_run_btn")) { Text("Calculate Inverse") }
                    }

                    SurveyCalcTool.POLAR -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumericField(aN, { aN = it }, "Base N", Modifier.weight(1f))
                            NumericField(aE, { aE = it }, "Base E", Modifier.weight(1f))
                            NumericField(aZ, { aZ = it }, "Base Z", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumericField(azInput, { azInput = it }, "Azimuth (°)", Modifier.weight(1f))
                            NumericField(distInput, { distInput = it }, "HD (m)", Modifier.weight(1f))
                            NumericField(dzInput, { dzInput = it }, "dZ (m)", Modifier.weight(1f))
                        }
                        Button(onClick = {
                            val res = SurveyMathEngine.polar(
                                aN.toDoubleOrNull() ?: 0.0, aE.toDoubleOrNull() ?: 0.0, aZ.toDoubleOrNull() ?: 0.0,
                                azInput.toDoubleOrNull() ?: 0.0, distInput.toDoubleOrNull() ?: 0.0, dzInput.toDoubleOrNull() ?: 0.0
                            )
                            saveablePoint = res
                            formulaText = "N2 = N1 + HD*cos(Az) | E2 = E1 + HD*sin(Az)"
                            outputLines = listOf("Target N" to fmt(res.first), "Target E" to fmt(res.second), "Target Z" to fmt(res.third))
                        }, modifier = Modifier.fillMaxWidth()) { Text("Calculate Target Point") }
                    }

                    SurveyCalcTool.AREA -> {
                        OutlinedTextField(
                            value = polyPointsText,
                            onValueChange = { polyPointsText = it },
                            label = { Text("Coordinates (N,E per line)") },
                            minLines = 4,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(onClick = {
                            val pts = polyPointsText.lines().mapNotNull { line ->
                                val p = line.split(',', ' ').filter { it.isNotBlank() }
                                val n = p.getOrNull(0)?.toDoubleOrNull()
                                val e = p.getOrNull(1)?.toDoubleOrNull()
                                if (n != null && e != null) e to n else null
                            }
                            val area = SurveyMathEngine.shoelaceArea(pts)
                            val perim = DxfEngine.polylineLength(pts.map { Vec2D(it.first, it.second) }, closed = true)
                            formulaText = "A = 0.5 * |sum(x_i*y_{i+1} - x_{i+1}*y_i)|"
                            outputLines = listOf(
                                "Area (m²)" to fmt(area),
                                "Area (Feddan)" to String.format(Locale.US, "%.4f Feddan", area / 4200.833),
                                "Area (Hectares)" to String.format(Locale.US, "%.4f ha", area / 10000.0),
                                "Perimeter" to "${fmt(perim)} m"
                            )
                        }, modifier = Modifier.fillMaxWidth()) { Text("Compute Shoelace Area") }
                    }

                    SurveyCalcTool.INTERSECTION -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumericField(aN, { aN = it }, "P1 N", Modifier.weight(1f))
                            NumericField(aE, { aE = it }, "P1 E", Modifier.weight(1f))
                            NumericField(azInput, { azInput = it }, "Az1 (°)", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumericField(bN, { bN = it }, "P2 N", Modifier.weight(1f))
                            NumericField(bE, { bE = it }, "P2 E", Modifier.weight(1f))
                            NumericField(az2Input, { az2Input = it }, "Az2 (°)", Modifier.weight(1f))
                        }
                        Button(onClick = {
                            val hit = SurveyMathEngine.bearingBearingIntersection(
                                aN.toDoubleOrNull() ?: 0.0, aE.toDoubleOrNull() ?: 0.0, azInput.toDoubleOrNull() ?: 0.0,
                                bN.toDoubleOrNull() ?: 0.0, bE.toDoubleOrNull() ?: 0.0, az2Input.toDoubleOrNull() ?: 0.0
                            )
                            formulaText = "Two-Ray Azimuth Intersection"
                            outputLines = if (hit != null) {
                                saveablePoint = Triple(hit.first, hit.second, 0.0)
                                listOf("Intersection N" to fmt(hit.first), "Intersection E" to fmt(hit.second))
                            } else listOf("Error" to "Rays are parallel")
                        }, modifier = Modifier.fillMaxWidth()) { Text("Compute Intersection") }
                    }

                    SurveyCalcTool.RESECTION -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumericField(aN, { aN = it }, "A N", Modifier.weight(1f))
                            NumericField(aE, { aE = it }, "A E", Modifier.weight(1f))
                            NumericField(distInput, { distInput = it }, "Dist A (m)", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumericField(bN, { bN = it }, "B N", Modifier.weight(1f))
                            NumericField(bE, { bE = it }, "B E", Modifier.weight(1f))
                            NumericField(lenInput, { lenInput = it }, "Dist B (m)", Modifier.weight(1f))
                        }
                        Button(onClick = {
                            val pair = SurveyMathEngine.twoPointDistanceResection(
                                aN.toDoubleOrNull() ?: 0.0, aE.toDoubleOrNull() ?: 0.0, distInput.toDoubleOrNull() ?: 0.0,
                                bN.toDoubleOrNull() ?: 0.0, bE.toDoubleOrNull() ?: 0.0, lenInput.toDoubleOrNull() ?: 0.0
                            )
                            formulaText = "2-Point Trilateration Resection (Circle-Circle Intersection)"
                            outputLines = if (pair != null) {
                                saveablePoint = Triple(pair.first.first, pair.first.second, 0.0)
                                listOf(
                                    "Candidate 1 (N, E)" to "${fmt(pair.first.first)}, ${fmt(pair.first.second)}",
                                    "Candidate 2 (N, E)" to "${fmt(pair.second.first)}, ${fmt(pair.second.second)}"
                                )
                            } else listOf("Error" to "Circles do not intersect (check distances)")
                        }, modifier = Modifier.fillMaxWidth()) { Text("Compute Station Resection") }
                    }

                    SurveyCalcTool.OFFSET -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumericField(aN, { aN = it }, "Line Start N", Modifier.weight(1f))
                            NumericField(aE, { aE = it }, "Line Start E", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumericField(bN, { bN = it }, "Line End N", Modifier.weight(1f))
                            NumericField(bE, { bE = it }, "Line End E", Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumericField(cN, { cN = it }, "Check Pt N", Modifier.weight(1f))
                            NumericField(cE, { cE = it }, "Check Pt E", Modifier.weight(1f))
                        }
                        Button(onClick = {
                            val (ch, off) = SurveyMathEngine.pointToBaselineOffset(
                                aN.toDoubleOrNull() ?: 0.0, aE.toDoubleOrNull() ?: 0.0,
                                bN.toDoubleOrNull() ?: 0.0, bE.toDoubleOrNull() ?: 0.0,
                                cN.toDoubleOrNull() ?: 0.0, cE.toDoubleOrNull() ?: 0.0
                            )
                            formulaText = "Chainage = d·u | Offset = d × u (+Right / -Left)"
                            outputLines = listOf(
                                "Station / Chainage" to "${fmt(ch)} m",
                                "Perpendicular Offset" to "${fmt(abs(off))} m (${if (off >= 0) "RIGHT" else "LEFT"})"
                            )
                        }, modifier = Modifier.fillMaxWidth()) { Text("Compute Chainage & Offset") }
                    }

                    SurveyCalcTool.CURVE -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumericField(radiusInput, { radiusInput = it }, "Radius R (m)", Modifier.weight(1f))
                            NumericField(deltaInput, { deltaInput = it }, "Deflection Δ (°)", Modifier.weight(1f))
                        }
                        Button(onClick = {
                            val r = SurveyMathEngine.horizontalCurve(radiusInput.toDoubleOrNull() ?: 100.0, deltaInput.toDoubleOrNull() ?: 30.0)
                            formulaText = "T = R*tan(Δ/2) | L = R*Δ(rad) | LC = 2R*sin(Δ/2)"
                            outputLines = listOf(
                                "Tangent (T)" to "${fmt(r.tangentLength)} m",
                                "Curve Length (L)" to "${fmt(r.curveLength)} m",
                                "Long Chord (LC)" to "${fmt(r.longChord)} m",
                                "External (E)" to "${fmt(r.externalDistance)} m",
                                "Mid-Ordinate (M)" to "${fmt(r.midOrdinate)} m"
                            )
                        }, modifier = Modifier.fillMaxWidth()) { Text("Compute Curve Elements") }
                    }

                    SurveyCalcTool.CUT_FILL -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumericField(aZ, { aZ = it }, "Design RL (m)", Modifier.weight(1f))
                            NumericField(bZ, { bZ = it }, "Existing Ground RL (m)", Modifier.weight(1f))
                        }
                        NumericField(distInput, { distInput = it }, "Horizontal Run (m)", Modifier.fillMaxWidth())
                        Button(onClick = {
                            val des = aZ.toDoubleOrNull() ?: 0.0
                            val gnd = bZ.toDoubleOrNull() ?: 0.0
                            val run = distInput.toDoubleOrNull() ?: 100.0
                            val diff = des - gnd
                            val grade = if (run > 1e-9) (diff / run) * 100.0 else 0.0
                            formulaText = "Cut/Fill = Design RL - Existing RL"
                            outputLines = listOf(
                                "Action" to if (diff >= 0) "FILL +${fmt(diff)} m" else "CUT ${fmt(abs(diff))} m",
                                "Slope Grade" to "${String.format(Locale.US, "%.3f", grade)}% (1 : ${if (abs(diff) > 1e-6) fmt(run / abs(diff)) else "∞"})"
                            )
                        }, modifier = Modifier.fillMaxWidth()) { Text("Compute Cut / Fill & Slope") }
                    }

                    SurveyCalcTool.VOLUME -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NumericField(area1Input, { area1Input = it }, "Area 1 (m²)", Modifier.weight(1f))
                            NumericField(areaMidInput, { areaMidInput = it }, "Mid Area (m²)", Modifier.weight(1f))
                            NumericField(area2Input, { area2Input = it }, "Area 2 (m²)", Modifier.weight(1f))
                        }
                        NumericField(lenInput, { lenInput = it }, "Section Length L (m)", Modifier.fillMaxWidth())
                        Button(onClick = {
                            val a1 = area1Input.toDoubleOrNull() ?: 0.0
                            val am = areaMidInput.toDoubleOrNull() ?: 0.0
                            val a2 = area2Input.toDoubleOrNull() ?: 0.0
                            val l = lenInput.toDoubleOrNull() ?: 0.0
                            val endArea = SurveyMathEngine.averageEndAreaVolume(a1, a2, l)
                            val prism = SurveyMathEngine.prismoidalVolume(a1, am, a2, l)
                            formulaText = "End-Area = L*(A1+A2)/2 | Prismoidal = L*(A1+4Am+A2)/6"
                            outputLines = listOf(
                                "Average End-Area Volume" to "${fmt(endArea)} m³",
                                "Prismoidal Volume" to "${fmt(prism)} m³"
                            )
                        }, modifier = Modifier.fillMaxWidth()) { Text("Compute Earthwork Volume") }
                    }
                }
            }

            if (outputLines.isNotEmpty()) {
                SectionCard(title = "Engineering Results") {
                    outputLines.forEach { (k, v) -> MetricRow(k, v, highlight = true) }
                    if (formulaText.isNotBlank()) {
                        Text(formulaText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    saveablePoint?.let { (n, e, z) ->
                        Button(
                            onClick = {
                                vm.addOrUpdatePoint(
                                    SurveyPointEntity(
                                        projectId = settings.activeProjectId,
                                        pointNumber = "COGO_${System.currentTimeMillis() % 1000}",
                                        code = selectedTool.name,
                                        northing = n,
                                        easting = e,
                                        elevation = z,
                                        source = "SurveyCalc"
                                    )
                                )
                                vm.showMessage("Point saved to active project")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SurveyGreen),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Save Result Point to Project") }
                    }
                }
            }
        }
    }
}

@Composable
fun TraverseScreen(vm: MainViewModel, onBack: () -> Unit) {
    val s = LocalStrings.current
    var startN by remember { mutableStateOf("1000.000") }
    var startE by remember { mutableStateOf("1000.000") }
    var initialBackAz by remember { mutableStateOf("180.000") }
    val legs = remember {
        mutableStateListOf(
            TraverseLegInput("A", 90.000, 100.000),
            TraverseLegInput("B", 90.000, 100.000),
            TraverseLegInput("C", 90.000, 100.000),
            TraverseLegInput("D", 90.005, 100.015)
        )
    }
    var stnName by remember { mutableStateOf("E") }
    var angDeg by remember { mutableStateOf("90.0") }
    var distM by remember { mutableStateOf("100.0") }
    var result by remember { mutableStateOf<TraverseResult?>(null) }

    Scaffold(topBar = { MoreSdrTopBar(title = s.toolTraverse, subtitle = "Closed Traverse • Bowditch & Transit Adjustment", onBack = onBack) }) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard(title = "Start Station & Reference Azimuth") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericField(startN, { startN = it }, "Start N", Modifier.weight(1f))
                    NumericField(startE, { startE = it }, "Start E", Modifier.weight(1f))
                    NumericField(initialBackAz, { initialBackAz = it }, "Ref Az (°)", Modifier.weight(1f))
                }
            }

            SectionCard(title = "Traverse Legs (${legs.size})") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(stnName, { stnName = it }, label = { Text("Stn") }, singleLine = true, modifier = Modifier.weight(0.7f))
                    NumericField(angDeg, { angDeg = it }, "Angle (°)", Modifier.weight(1f))
                    NumericField(distM, { distM = it }, "Dist (m)", Modifier.weight(1f))
                    Button(onClick = {
                        legs.add(TraverseLegInput(stnName, angDeg.toDoubleOrNull() ?: 90.0, distM.toDoubleOrNull() ?: 10.0))
                    }) { Text("+") }
                }
                legs.forEachIndexed { idx, leg ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${leg.station}: ∠=${String.format(Locale.US, "%.4f", leg.observedAngleDeg)}° | L=${fmt(leg.distance)}m", style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily))
                        if (legs.size > 3) {
                            TextButton(onClick = { legs.removeAt(idx) }) { Text("Remove") }
                        }
                    }
                }
                Button(
                    onClick = {
                        result = SurveyMathEngine.computeClosedTraverse(
                            startN.toDoubleOrNull() ?: 1000.0,
                            startE.toDoubleOrNull() ?: 1000.0,
                            initialBackAz.toDoubleOrNull() ?: 180.0,
                            legs.toList()
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("traverse_compute_btn")
                ) { Text("Compute Traverse & Adjust") }
            }

            result?.let { r ->
                SectionCard(title = "Closure & Adjustment Report") {
                    MetricRow("Angular Misclosure", "${String.format(Locale.US, "%+.2f", r.angularMisclosureArcSec)}\"", highlight = true)
                    MetricRow("Linear Misclosure (dN / dE)", "${fmt(r.linearMisclosureN)} / ${fmt(r.linearMisclosureE)} m")
                    MetricRow("Total Linear Misclosure", "${fmt(r.totalMisclosure)} m", highlight = true)
                    MetricRow("Perimeter / Precision", "${fmt(r.totalPerimeter)} m | ${r.precisionLabel}", highlight = true)
                    HorizontalDivider()
                    r.stations.forEach { st ->
                        Text(
                            "${st.station} | Bowditch: N=${fmt(st.bowditchN)} E=${fmt(st.bowditchE)} | Transit: N=${fmt(st.transitN)} E=${fmt(st.transitE)}",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LevelingScreen(vm: MainViewModel, onBack: () -> Unit) {
    val s = LocalStrings.current
    var startBm by remember { mutableStateOf("25.000") }
    val rows = remember {
        mutableStateListOf(
            LevelingRowInput("BM-1", 1.452, null, null),
            LevelingRowInput("TP-1", 1.620, null, 1.310),
            LevelingRowInput("BM-1 Close", null, null, 1.760)
        )
    }
    var stn by remember { mutableStateOf("TP-2") }
    var bs by remember { mutableStateOf("") }
    var isR by remember { mutableStateOf("") }
    var fs by remember { mutableStateOf("") }
    var report by remember { mutableStateOf<LevelingReport?>(null) }

    Scaffold(topBar = { MoreSdrTopBar(title = s.toolLeveling, subtitle = "Differential Leveling (HI Method & Check)", onBack = onBack) }) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding).verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard(title = "Starting Benchmark RL") {
                NumericField(startBm, { startBm = it }, "Start BM Elevation (m)", Modifier.fillMaxWidth())
            }
            SectionCard(title = "Leveling Field Book") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(stn, { stn = it }, label = { Text("Stn") }, singleLine = true, modifier = Modifier.weight(0.8f))
                    NumericField(bs, { bs = it }, "BS", Modifier.weight(0.7f))
                    NumericField(isR, { isR = it }, "IS", Modifier.weight(0.7f))
                    NumericField(fs, { fs = it }, "FS", Modifier.weight(0.7f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = {
                        rows.add(LevelingRowInput(stn, bs.toDoubleOrNull(), isR.toDoubleOrNull(), fs.toDoubleOrNull()))
                        bs = ""; isR = ""; fs = ""
                    }, modifier = Modifier.weight(1f)) { Text("Add Row") }
                    Button(onClick = {
                        report = SurveyMathEngine.computeLeveling(startBm.toDoubleOrNull() ?: 0.0, rows.toList())
                    }, modifier = Modifier.weight(1f)) { Text("Compute Levels") }
                }
                rows.forEachIndexed { idx, row ->
                    Text("${idx + 1}. ${row.station} | BS=${row.bs ?: "-"} IS=${row.isReading ?: "-"} FS=${row.fs ?: "-"}", style = MaterialTheme.typography.labelSmall)
                }
            }
            report?.let { rep ->
                SectionCard(title = "Leveling Results & Arithmetic Check") {
                    MetricRow("Sum BS / Sum FS", "${fmt(rep.sumBs)} / ${fmt(rep.sumFs)} m")
                    MetricRow("Closure Misclosure", "${String.format(Locale.US, "%+.4f", rep.misclosure)} m", highlight = true)
                    HorizontalDivider()
                    rep.rows.forEach { r ->
                        MetricRow(r.station, "HI=${r.hi?.let { fmt(it) } ?: "-"} | RL=${fmt(r.elevation)}")
                    }
                }
            }
        }
    }
}

private fun fmt(v: Double): String = String.format(Locale.US, "%.3f", v)
