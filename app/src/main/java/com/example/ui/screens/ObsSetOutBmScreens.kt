package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.ObservationEntity
import com.example.engine.*
import com.example.ui.i18n.LocalStrings
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SurveyAmber
import com.example.ui.theme.SurveyGreen
import com.example.ui.viewmodel.MainViewModel
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ObsScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onNavigateSubscription: () -> Unit
) {
    val s = LocalStrings.current
    val settings by vm.settings.collectAsState()
    val history by vm.activeObservations.collectAsState()

    var stnName by remember { mutableStateOf("STN1") }
    var stnN by remember { mutableStateOf("3325200.000") }
    var stnE by remember { mutableStateOf("329900.000") }
    var stnZ by remember { mutableStateOf("25.000") }
    var bsName by remember { mutableStateOf("BS1") }
    var bsN by remember { mutableStateOf("3325300.000") }
    var bsE by remember { mutableStateOf("329900.000") }
    var tgtName by remember { mutableStateOf("P101") }
    var hi by remember { mutableStateOf("1.520") }
    var ht by remember { mutableStateOf(settings.defaultPrismHeight.toString()) }
    var prismConst by remember { mutableStateOf("0.0") }

    var flHz by remember { mutableStateOf("45.0000") }
    var flVa by remember { mutableStateOf("90.0000") }
    var flSd by remember { mutableStateOf("100.000") }

    var useDualFace by remember { mutableStateOf(false) }
    var frHz by remember { mutableStateOf("225.0005") }
    var frVa by remember { mutableStateOf("270.0000") }
    var frSd by remember { mutableStateOf("100.002") }

    var calcResult by remember { mutableStateOf<ObservationCalcResult?>(null) }
    var faceSummary by remember { mutableStateOf<FaceAverageResult?>(null) }

    Scaffold(
        topBar = { MoreSdrTopBar(title = s.toolObs, subtitle = "Total Station Observation Reduction", onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!settings.isProActive) {
                ProFeatureGateCard(
                    featureName = s.toolObs,
                    onStartTrial = { vm.startTrial() },
                    onOpenSubscription = onNavigateSubscription
                )
            } else {
                SectionCard(title = "Station & Backsight Setup") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(stnName, { stnName = it }, label = { Text("Station ID") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(bsName, { bsName = it }, label = { Text("Backsight ID") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(tgtName, { tgtName = it }, label = { Text("Target ID") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(stnN, { stnN = it }, "Stn N", Modifier.weight(1f))
                        NumericField(stnE, { stnE = it }, "Stn E", Modifier.weight(1f))
                        NumericField(stnZ, { stnZ = it }, "Stn Z", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(bsN, { bsN = it }, "BS N", Modifier.weight(1f))
                        NumericField(bsE, { bsE = it }, "BS E", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(hi, { hi = it }, "HI (m)", Modifier.weight(1f))
                        NumericField(ht, { ht = it }, "HT (m)", Modifier.weight(1f))
                        NumericField(prismConst, { prismConst = it }, "Prism (mm)", Modifier.weight(1f))
                    }
                }

                SectionCard(title = "Angles (DD or DMS) & Slope Distance") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(flHz, { flHz = it }, label = { Text("FL Hz (°)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(flVa, { flVa = it }, label = { Text("FL VA (°)") }, singleLine = true, modifier = Modifier.weight(1f))
                        NumericField(flSd, { flSd = it }, "FL SD (m)", Modifier.weight(1f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = useDualFace, onCheckedChange = { useDualFace = it })
                        Text("Include Face Right (FR) Dual-Face Averaging")
                    }
                    if (useDualFace) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(frHz, { frHz = it }, label = { Text("FR Hz (°)") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(frVa, { frVa = it }, label = { Text("FR VA (°)") }, singleLine = true, modifier = Modifier.weight(1f))
                            NumericField(frSd, { frSd = it }, "FR SD (m)", Modifier.weight(1f))
                        }
                    }

                    Button(
                        onClick = {
                            val sN = stnN.toDoubleOrNull() ?: return@Button
                            val sE = stnE.toDoubleOrNull() ?: return@Button
                            val sZ = stnZ.toDoubleOrNull() ?: 0.0
                            val bN = bsN.toDoubleOrNull() ?: return@Button
                            val bE = bsE.toDoubleOrNull() ?: return@Button
                            val h1 = CoordinateEngine.parseDmsString(flHz) ?: return@Button
                            val v1 = CoordinateEngine.parseDmsString(flVa) ?: return@Button
                            val d1 = flSd.toDoubleOrNull() ?: return@Button
                            val hiV = hi.toDoubleOrNull() ?: 0.0
                            val htV = ht.toDoubleOrNull() ?: 0.0
                            val pcV = prismConst.toDoubleOrNull() ?: 0.0

                            var hzUsed = h1
                            var vaUsed = v1
                            var sdUsed = d1
                            faceSummary = if (useDualFace) {
                                val h2 = CoordinateEngine.parseDmsString(frHz) ?: h1
                                val v2 = CoordinateEngine.parseDmsString(frVa) ?: (360.0 - v1)
                                val d2 = frSd.toDoubleOrNull() ?: d1
                                val avg = SurveyMathEngine.averageFaceLeftRight(FaceObservationPair(h1, v1, d1, h2, v2, d2))
                                hzUsed = avg.meanHzDeg
                                vaUsed = avg.meanVaDeg
                                sdUsed = avg.meanSd
                                avg
                            } else null

                            val res = SurveyMathEngine.computeObservation(sN, sE, sZ, bN, bE, hzUsed, vaUsed, sdUsed, hiV, htV, pcV)
                            calcResult = res
                            vm.saveObservation(
                                ObservationEntity(
                                    projectId = settings.activeProjectId,
                                    stationName = stnName,
                                    backsightName = bsName,
                                    targetName = tgtName,
                                    face = if (useDualFace) "FL+FR" else "FL",
                                    horizontalAngleDeg = hzUsed,
                                    verticalAngleDeg = vaUsed,
                                    slopeDistance = sdUsed,
                                    horizontalDistance = res.horizontalDistance,
                                    deltaElevation = res.deltaElevation,
                                    instrumentHeight = hiV,
                                    prismHeight = htV,
                                    prismConstantMm = pcV,
                                    computedN = res.targetN,
                                    computedE = res.targetE,
                                    computedZ = res.targetZ
                                ),
                                savePointToProject = true
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("obs_compute_btn")
                    ) {
                        Text("Compute & Save Observation + Point")
                    }
                }

                calcResult?.let { res ->
                    SectionCard(title = "Observation Report") {
                        MetricRow("Horizontal Distance (HD)", "${fmt(res.horizontalDistance)} m", highlight = true)
                        MetricRow("Delta Elevation (dZ)", "${fmt(res.deltaElevation)} m")
                        MetricRow("Target Azimuth", CoordinateEngine.ddToDms(res.azimuthDeg).format())
                        MetricRow("Target N", fmt(res.targetN), highlight = true)
                        MetricRow("Target E", fmt(res.targetE), highlight = true)
                        MetricRow("Target Z", fmt(res.targetZ), highlight = true)
                        faceSummary?.let { f ->
                            HorizontalDivider()
                            MetricRow("FL/FR Hz Difference", "${String.format(Locale.US, "%.1f", f.hzDiffArcSec)}\"")
                            MetricRow("VA Index Error", "${String.format(Locale.US, "%.1f", f.vaIndexErrorArcSec)}\"")
                            MetricRow("SD Difference", "${String.format(Locale.US, "%.1f", f.sdDiffMm)} mm")
                        }
                        Text(res.formulaUsed, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                if (history.isNotEmpty()) {
                    SectionCard(title = "Saved Observations (${history.size})") {
                        history.take(10).forEach { ob ->
                            MetricRow("${ob.targetName} (${ob.face})", "N=${fmt(ob.computedN)} E=${fmt(ob.computedE)} Z=${fmt(ob.computedZ)}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SetOutScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onNavigateSubscription: () -> Unit
) {
    val s = LocalStrings.current
    val settings by vm.settings.collectAsState()
    val points by vm.activePoints.collectAsState()

    var stnN by remember { mutableStateOf("3325200.000") }
    var stnE by remember { mutableStateOf("329900.000") }
    var stnZ by remember { mutableStateOf("25.000") }
    var bsN by remember { mutableStateOf("3325300.000") }
    var bsE by remember { mutableStateOf("329900.000") }
    var tgtN by remember { mutableStateOf("3325250.000") }
    var tgtE by remember { mutableStateOf("329960.000") }
    var tgtZ by remember { mutableStateOf("25.450") }
    var hi by remember { mutableStateOf("1.50") }
    var ht by remember { mutableStateOf(settings.defaultPrismHeight.toString()) }
    var curAz by remember { mutableStateOf("") }
    var curHd by remember { mutableStateOf("") }

    val result = remember(stnN, stnE, stnZ, bsN, bsE, tgtN, tgtE, tgtZ, hi, ht, curAz, curHd) {
        val sN = stnN.toDoubleOrNull()
        val sE = stnE.toDoubleOrNull()
        val sZ = stnZ.toDoubleOrNull() ?: 0.0
        val bN = bsN.toDoubleOrNull()
        val bE = bsE.toDoubleOrNull()
        val tN = tgtN.toDoubleOrNull()
        val tE = tgtE.toDoubleOrNull()
        val tZ = tgtZ.toDoubleOrNull() ?: 0.0
        if (sN != null && sE != null && bN != null && bE != null && tN != null && tE != null) {
            SurveyMathEngine.computeSetOut(
                sN, sE, sZ, bN, bE, tN, tE, tZ,
                hi.toDoubleOrNull() ?: 0.0, ht.toDoubleOrNull() ?: 0.0,
                curAz.toDoubleOrNull(), curHd.toDoubleOrNull()
            )
        } else null
    }

    Scaffold(
        topBar = { MoreSdrTopBar(title = s.toolSetOut, subtitle = "Field Stakeout & Visual Guidance", onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!settings.isProActive) {
                ProFeatureGateCard(
                    featureName = s.toolSetOut,
                    onStartTrial = { vm.startTrial() },
                    onOpenSubscription = onNavigateSubscription
                )
            } else {
                if (points.isNotEmpty()) {
                    SectionCard(title = "Quick Pick Target from Active Project") {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            points.take(5).forEach { pt ->
                                AssistChip(
                                    onClick = {
                                        tgtN = pt.northing.toString()
                                        tgtE = pt.easting.toString()
                                        tgtZ = pt.elevation.toString()
                                    },
                                    label = { Text("#${pt.pointNumber}") }
                                )
                            }
                        }
                    }
                }

                SectionCard(title = "Station, Backsight & Target Coordinates") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(stnN, { stnN = it }, "Stn N", Modifier.weight(1f))
                        NumericField(stnE, { stnE = it }, "Stn E", Modifier.weight(1f))
                        NumericField(stnZ, { stnZ = it }, "Stn Z", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(bsN, { bsN = it }, "BS N", Modifier.weight(1f))
                        NumericField(bsE, { bsE = it }, "BS E", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(tgtN, { tgtN = it }, "Target N", Modifier.weight(1f))
                        NumericField(tgtE, { tgtE = it }, "Target E", Modifier.weight(1f))
                        NumericField(tgtZ, { tgtZ = it }, "Target Z", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(hi, { hi = it }, "HI (m)", Modifier.weight(1f))
                        NumericField(ht, { ht = it }, "HT (m)", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(curAz, { curAz = it }, "Measured Az° (opt)", Modifier.weight(1f))
                        NumericField(curHd, { curHd = it }, "Measured HD m (opt)", Modifier.weight(1f))
                    }
                }

                result?.let { r ->
                    SectionCard(title = "Stakeout Guidance") {
                        Text(
                            text = r.directionHint,
                            style = MaterialTheme.typography.titleMedium,
                            color = SurveyGreen,
                            fontWeight = FontWeight.Bold
                        )
                        MetricRow("Horizontal Distance (HD)", "${fmt(r.horizontalDistance)} m", highlight = true)
                        MetricRow("Turn Angle (from BS)", CoordinateEngine.ddToDms(r.turnAngleDeg).format(), highlight = true)
                        MetricRow("Target Azimuth", CoordinateEngine.ddToDms(r.azimuthToTargetDeg).format())
                        MetricRow("Delta N / Delta E / Delta Z", "${fmt(r.deltaN)} / ${fmt(r.deltaE)} / ${fmt(r.deltaZ)} m")

                        // Visual Radar Plot
                        Canvas(modifier = Modifier.fillMaxWidth().height(170.dp)) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            val rad = minOf(size.width, size.height) * 0.4f
                            drawCircle(Color(0xFF94A3B8).copy(alpha = 0.35f), radius = rad, center = Offset(cx, cy), style = Stroke(2f))
                            drawCircle(Color(0xFF94A3B8).copy(alpha = 0.2f), radius = rad * 0.5f, center = Offset(cx, cy), style = Stroke(1.5f))

                            // Station at center
                            drawCircle(Color(0xFF1565C0), radius = 9f, center = Offset(cx, cy))

                            // Backsight vector (gray)
                            val bsRad = Math.toRadians(r.backsightAzimuthDeg)
                            val bsPt = Offset(cx + (rad * 0.85f * sin(bsRad)).toFloat(), cy - (rad * 0.85f * cos(bsRad)).toFloat())
                            drawLine(Color(0xFF64748B), Offset(cx, cy), bsPt, strokeWidth = 3f)
                            drawCircle(Color(0xFF64748B), radius = 7f, center = bsPt)

                            // Target vector (green)
                            val tgtRad = Math.toRadians(r.azimuthToTargetDeg)
                            val tgtPt = Offset(cx + (rad * 0.9f * sin(tgtRad)).toFloat(), cy - (rad * 0.9f * cos(tgtRad)).toFloat())
                            drawLine(SurveyGreen, Offset(cx, cy), tgtPt, strokeWidth = 4f)
                            drawCircle(SurveyGreen, radius = 9f, center = tgtPt)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BenchmarkScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onNavigateSubscription: () -> Unit
) {
    val s = LocalStrings.current
    val settings by vm.settings.collectAsState()
    val savedBms by vm.activeBenchmarks.collectAsState()

    var bmName by remember { mutableStateOf("BM-01") }
    var refN by remember { mutableStateOf("3325200.000") }
    var refE by remember { mutableStateOf("329900.000") }
    var refZ by remember { mutableStateOf("25.000") }
    var toleranceMm by remember { mutableStateOf("15.0") }

    val obsInputs = remember {
        mutableStateListOf(
            BenchmarkObservationInput(1, 3325200.002, 329900.001, 25.001, 1.0),
            BenchmarkObservationInput(2, 3325200.004, 329899.999, 25.002, 1.0),
            BenchmarkObservationInput(3, 3325200.001, 329900.002, 24.999, 1.0)
        )
    }

    var obsN by remember { mutableStateOf("3325200.003") }
    var obsE by remember { mutableStateOf("329900.000") }
    var obsZ by remember { mutableStateOf("25.000") }
    var obsW by remember { mutableStateOf("1.0") }
    var analysis by remember { mutableStateOf<BenchmarkAnalysisResult?>(null) }

    Scaffold(
        topBar = { MoreSdrTopBar(title = s.toolBm, subtitle = "Multi-Observation Benchmark QA & Outlier Analysis", onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!settings.isProActive) {
                ProFeatureGateCard(
                    featureName = s.toolBm,
                    onStartTrial = { vm.startTrial() },
                    onOpenSubscription = onNavigateSubscription
                )
            } else {
                SectionCard(title = "Reference Benchmark & Tolerance") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(bmName, { bmName = it }, label = { Text("BM Name") }, singleLine = true, modifier = Modifier.weight(1f))
                        NumericField(toleranceMm, { toleranceMm = it }, "Max Spread (mm)", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(refN, { refN = it }, "Ref N", Modifier.weight(1f))
                        NumericField(refE, { refE = it }, "Ref E", Modifier.weight(1f))
                        NumericField(refZ, { refZ = it }, "Ref Z", Modifier.weight(1f))
                    }
                }

                SectionCard(title = "Repeated Observations (${obsInputs.size} / 10+)") {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NumericField(obsN, { obsN = it }, "Obs N", Modifier.weight(1f))
                        NumericField(obsE, { obsE = it }, "Obs E", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NumericField(obsZ, { obsZ = it }, "Obs Z", Modifier.weight(1f))
                        NumericField(obsW, { obsW = it }, "Weight", Modifier.weight(0.7f))
                        Button(
                            onClick = {
                                val n = obsN.toDoubleOrNull() ?: return@Button
                                val e = obsE.toDoubleOrNull() ?: return@Button
                                val z = obsZ.toDoubleOrNull() ?: return@Button
                                val w = obsW.toDoubleOrNull() ?: 1.0
                                obsInputs.add(BenchmarkObservationInput(obsInputs.size + 1, n, e, z, w))
                            },
                            modifier = Modifier.align(Alignment.CenterVertically)
                        ) { Text("Add") }
                    }

                    obsInputs.forEachIndexed { idx, ob ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "#${idx + 1}: N=${fmt(ob.n)} E=${fmt(ob.e)} Z=${fmt(ob.z)} (w=${ob.weight})",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { if (obsInputs.size > 1) obsInputs.removeAt(idx) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                            }
                        }
                    }

                    Button(
                        onClick = {
                            val rN = refN.toDoubleOrNull() ?: 0.0
                            val rE = refE.toDoubleOrNull() ?: 0.0
                            val rZ = refZ.toDoubleOrNull() ?: 0.0
                            val tol = toleranceMm.toDoubleOrNull() ?: 15.0
                            val res = SurveyMathEngine.analyzeBenchmark(bmName, rN, rE, rZ, obsInputs.toList(), tol)
                            analysis = res
                            if (res.isAcceptable) {
                                vm.saveBenchmarkAnalysis(bmName, rN, rE, rZ, obsInputs.toList(), res, savePointToProject = true)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("bm_analyze_btn")
                    ) { Text("Analyze Quality & Compute Final BM") }
                }

                analysis?.let { res ->
                    SectionCard(title = "Benchmark Quality Report") {
                        Text(
                            text = res.qualityVerdict,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (res.isAcceptable) SurveyGreen else SurveyAmber,
                            fontWeight = FontWeight.Bold
                        )
                        MetricRow("Arithmetic Mean N / E / Z", "${fmt(res.meanN)} / ${fmt(res.meanE)} / ${fmt(res.meanZ)}")
                        MetricRow("Weighted Mean N / E / Z", "${fmt(res.weightedN)} / ${fmt(res.weightedE)} / ${fmt(res.weightedZ)}", highlight = true)
                        MetricRow("StdDev (mm)", "dN=${String.format(Locale.US, "%.2f", res.stdDevN * 1000)} dE=${String.format(Locale.US, "%.2f", res.stdDevE * 1000)} dZ=${String.format(Locale.US, "%.2f", res.stdDevZ * 1000)}")
                        if (!res.isAcceptable) {
                            OutlinedButton(
                                onClick = {
                                    val rN = refN.toDoubleOrNull() ?: 0.0
                                    val rE = refE.toDoubleOrNull() ?: 0.0
                                    val rZ = refZ.toDoubleOrNull() ?: 0.0
                                    vm.saveBenchmarkAnalysis(bmName, rN, rE, rZ, obsInputs.toList(), res, savePointToProject = false)
                                }
                            ) { Text("Log Audit Report Anyway (Without Point Overwrite)") }
                        }
                    }
                }

                if (savedBms.isNotEmpty()) {
                    SectionCard(title = "Saved BM History (${savedBms.size})") {
                        savedBms.take(6).forEach { b ->
                            MetricRow(b.bmName, "Z=${fmt(b.finalZ)} | ${b.qualityStatus.take(28)}")
                        }
                    }
                }
            }
        }
    }
}

private fun fmt(v: Double): String = String.format(Locale.US, "%.3f", v)
