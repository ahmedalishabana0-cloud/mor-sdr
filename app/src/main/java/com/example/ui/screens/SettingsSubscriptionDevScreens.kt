package com.example.ui.screens

import android.app.Activity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.prefs.SubscriptionTier
import com.example.ui.i18n.LocalStrings
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SurveyAmber
import com.example.ui.theme.SurveyGreen
import com.example.ui.viewmodel.MainViewModel
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@Composable
fun SettingsScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenDeveloperArea: () -> Unit
) {
    val s = LocalStrings.current
    val settings by vm.settings.collectAsState()
    val scope = rememberCoroutineScope()

    var prismInput by remember(settings.defaultPrismHeight) { mutableStateOf(settings.defaultPrismHeight.toString()) }
    var scaleInput by remember(settings.defaultScaleFactor) { mutableStateOf(settings.defaultScaleFactor.toString()) }

    Scaffold(
        topBar = { MoreSdrTopBar(title = s.toolSettings, subtitle = "MORESDR v${BuildConfig.VERSION_NAME}", onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard(title = if (s.isArabic) "اللغة والمظهر" else "Language & Appearance") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.language == "en",
                        onClick = { scope.launch { vm.prefs.setLanguage("en") } },
                        label = { Text("English (LTR)") },
                        modifier = Modifier.testTag("lang_en_chip")
                    )
                    FilterChip(
                        selected = settings.language == "ar",
                        onClick = { scope.launch { vm.prefs.setLanguage("ar") } },
                        label = { Text("العربية (RTL)") },
                        modifier = Modifier.testTag("lang_ar_chip")
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (s.isArabic) "الوضع الليلي الميداني" else "Dark Field Theme")
                    Switch(checked = settings.darkTheme, onCheckedChange = { scope.launch { vm.prefs.setDarkTheme(it) } })
                }
            }

            SectionCard(title = if (s.isArabic) "الوحدات والدقة الهندسية" else "Units & Survey Defaults") {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("UTM", "Egyptian ATM", "Geographic", "MGRS").forEach { cs ->
                        FilterChip(
                            selected = settings.coordinateSystem == cs,
                            onClick = { scope.launch { vm.prefs.setCoordinateSystem(cs) } },
                            label = { Text(cs) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Meters", "Feet").forEach { u ->
                        FilterChip(selected = settings.distanceUnit == u, onClick = { scope.launch { vm.prefs.setDistanceUnit(u); vm.prefs.setElevationUnit(u) } }, label = { Text(u) })
                    }
                    listOf("DMS", "DEG", "GON").forEach { a ->
                        FilterChip(selected = settings.angleUnit == a, onClick = { scope.launch { vm.prefs.setAngleUnit(a) } }, label = { Text(a) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Decimal Precision:", modifier = Modifier.weight(1f))
                    listOf(2, 3, 4, 5).forEach { p ->
                        FilterChip(selected = settings.decimalPrecision == p, onClick = { scope.launch { vm.prefs.setPrecision(p) } }, label = { Text("$p") })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumericField(prismInput, { prismInput = it }, "Default Prism (m)", Modifier.weight(1f))
                    NumericField(scaleInput, { scaleInput = it }, "Default Scale Factor", Modifier.weight(1f))
                }
                Button(onClick = {
                    scope.launch {
                        vm.prefs.setDefaultPrismHeight(prismInput.toDoubleOrNull() ?: 1.55)
                        vm.prefs.setDefaultScaleFactor(scaleInput.toDoubleOrNull() ?: 1.0)
                        vm.showMessage("Survey defaults saved")
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text(s.save) }
            }

            SectionCard(title = if (s.isArabic) "الصوت والتنبيهات" else "Audio & Notifications") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (s.isArabic) "صوت تأكيد تسجيل النقطة" else "Point-Recorded Beep Sound")
                    Switch(checked = settings.soundEnabled, onCheckedChange = { scope.launch { vm.prefs.setSoundEnabled(it) } })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(if (s.isArabic) "إشعارات المشروع والـ GPS" else "Field Notifications")
                    Switch(checked = settings.notificationsEnabled, onCheckedChange = { scope.launch { vm.prefs.setNotificationsEnabled(it) } })
                }
            }

            SectionCard(title = "About MORESDR") {
                MetricRow("Application", "MORESDR – Professional Surveying Tools")
                MetricRow("Developer", "SURVEYOR SHABANA")
                MetricRow("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                MetricRow("Offline Engine", "Room SQLite + Geodetic + SDR + DXF")
                if (settings.devAreaEnabled) {
                    OutlinedButton(onClick = onOpenDeveloperArea, modifier = Modifier.fillMaxWidth()) {
                        Text("Open Developer & SketchUp 3D Activation Area")
                    }
                }
            }
        }
    }
}

@Composable
fun SubscriptionScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onOpenDeveloperArea: () -> Unit
) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    val billingState by vm.billingManager.state.collectAsState()
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = { MoreSdrTopBar(title = s.toolSubscription, subtitle = "Google Play Billing • 10 EGP / Month", onBack = onBack) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionCard(title = "Current License Status") {
                val statusStr = when {
                    settings.subscriptionTier == SubscriptionTier.PRO_MONTHLY && settings.isProActive -> "PRO ACTIVE (Google Play)"
                    settings.subscriptionTier == SubscriptionTier.TRIAL && settings.isProActive -> "3-DAY FREE TRIAL (${settings.trialRemainingDays} days remaining)"
                    else -> "FREE EDITION (Ad Banner Enabled)"
                }
                MetricRow("Plan Status", statusStr, highlight = true)
                MetricRow("Monthly Price", billingState.productPriceLabel)
                MetricRow("Free Trial", "3 Days (Full OBS, SET-OUT, BM Access)")
                if (settings.subscriptionExpiresAt > 0L) {
                    MetricRow("Expires", java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(java.util.Date(settings.subscriptionExpiresAt)))
                }
                if (billingState.statusMessage.isNotBlank()) {
                    Text(billingState.statusMessage, style = MaterialTheme.typography.labelMedium, color = SurveyAmber)
                }
            }

            SectionCard(title = "Plan Comparison") {
                MetricRow("SDR, CAD/DXF, Points, UTM/ATM, MGRS, GPS, Calcs", "FREE", highlight = true)
                MetricRow("OBS, SET-OUT, BM + Ad-Free Workspace", "PRO (10 EGP/mo)", highlight = true)
                MetricRow("SketchUp 3D Module", "Developer Code Only")
            }

            if (settings.trialStartedAt == 0L) {
                Button(
                    onClick = {
                        scope.launch {
                            val ok = vm.prefs.startThreeDayTrial()
                            vm.showMessage(if (ok) "3-Day Free Trial Started!" else "Trial unavailable")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SurveyGreen),
                    modifier = Modifier.fillMaxWidth().testTag("sub_start_trial_btn")
                ) {
                    Text("Start 3-Day Free Trial")
                }
            }

            Button(
                onClick = {
                    val act = context as? Activity
                    if (act != null) vm.billingManager.launchSubscriptionFlow(act)
                },
                modifier = Modifier.fillMaxWidth().testTag("sub_play_buy_btn")
            ) {
                Icon(Icons.Default.WorkspacePremium, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Subscribe via Google Play (${billingState.productPriceLabel})")
            }

            OutlinedButton(
                onClick = { vm.billingManager.restorePurchases() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Restore Google Play Purchases")
            }

            if (settings.devAreaEnabled) {
                TextButton(onClick = onOpenDeveloperArea, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Developer & SketchUp Activation")
                }
            }
        }
    }
}

@Composable
fun DeveloperActivationDialog(
    vm: MainViewModel,
    onDismiss: () -> Unit,
    onOpenSketchUp: () -> Unit
) {
    val settings by vm.settings.collectAsState()
    val scope = rememberCoroutineScope()
    var codeInput by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Developer Area • SURVEYOR SHABANA") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("App: MORESDR v${BuildConfig.VERSION_NAME} (${BuildConfig.APPLICATION_ID})", style = MaterialTheme.typography.labelMedium)
                Text(
                    "SketchUp 3D Modeling Module is cryptographically gated and independent from regular subscriptions.",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it },
                    label = { Text("Developer Activation Code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("dev_code_input")
                )
                feedback?.let {
                    Text(it, style = MaterialTheme.typography.labelMedium, color = if (settings.sketchUpUnlocked) SurveyGreen else SurveyAmber)
                }
                if (settings.sketchUpUnlocked) {
                    Button(
                        onClick = { onDismiss(); onOpenSketchUp() },
                        colors = ButtonDefaults.buttonColors(containerColor = SurveyGreen),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Launch SketchUp 3D Module") }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                scope.launch {
                    val ok = vm.prefs.verifyAndActivateSketchUp(codeInput)
                    feedback = if (ok) "SketchUp 3D unlocked via SHA-256 verification!" else "Invalid developer activation code."
                }
            }, modifier = Modifier.testTag("dev_verify_btn")) { Text("Verify Code") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

data class MeshEdge3D(val a: Triple<Double, Double, Double>, val b: Triple<Double, Double, Double>)

@Composable
fun SketchUp3dScreen(vm: MainViewModel, onBack: () -> Unit) {
    val settings by vm.settings.collectAsState()
    var yawDeg by remember { mutableFloatStateOf(35f) }
    var pitchDeg by remember { mutableFloatStateOf(22f) }
    var extrudeHeight by remember { mutableStateOf("4.0") }
    var scaleFactor by remember { mutableStateOf("1.0") }

    // 3D Edges representing a surveyed building pad + extruded prism
    val edges = remember {
        mutableStateListOf(
            MeshEdge3D(Triple(-10.0, -10.0, 0.0), Triple(10.0, -10.0, 0.0)),
            MeshEdge3D(Triple(10.0, -10.0, 0.0), Triple(10.0, 10.0, 0.0)),
            MeshEdge3D(Triple(10.0, 10.0, 0.0), Triple(-10.0, 10.0, 0.0)),
            MeshEdge3D(Triple(-10.0, 10.0, 0.0), Triple(-10.0, -10.0, 0.0))
        )
    }
    var measureInfo by remember { mutableStateOf("Drag viewport to orbit 3D geometry") }

    Scaffold(
        topBar = { MoreSdrTopBar(title = "SketchUp 3D Studio", subtitle = "Developer 3D Wireframe / Extrude Engine", onBack = onBack) }
    ) { innerPadding ->
        if (!settings.sketchUpUnlocked) {
            Box(Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
                Text("Developer Activation Required", style = MaterialTheme.typography.titleMedium)
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color(0xFF0B192C), RoundedCornerShape(16.dp))
                        .pointerInput(Unit) {
                            detectDragGestures { _, drag ->
                                yawDeg += drag.x * 0.4f
                                pitchDeg = (pitchDeg + drag.y * 0.3f).coerceIn(-80f, 80f)
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val yaw = Math.toRadians(yawDeg.toDouble())
                        val pitch = Math.toRadians(pitchDeg.toDouble())
                        val zoom = minOf(size.width, size.height) / 36f
                        val sf = scaleFactor.toDoubleOrNull() ?: 1.0

                        fun project(p: Triple<Double, Double, Double>): Offset {
                            val x = p.first * sf
                            val y = p.second * sf
                            val z = p.third * sf
                            val rx = x * cos(yaw) - y * sin(yaw)
                            val ry = x * sin(yaw) + y * cos(yaw)
                            val pz = ry * sin(pitch) + z * cos(pitch)
                            return Offset(cx + (rx * zoom).toFloat(), cy - (pz * zoom).toFloat())
                        }

                        edges.forEach { edge ->
                            val a = project(edge.a)
                            val b = project(edge.b)
                            drawLine(Color(0xFF38BDF8), a, b, strokeWidth = 3f)
                            drawCircle(Color(0xFF4ADE80), radius = 4.5f, center = a)
                            drawCircle(Color(0xFF4ADE80), radius = 4.5f, center = b)
                        }
                    }
                    Text(
                        text = "Orbit: Yaw ${yawDeg.toInt()}° Pitch ${pitchDeg.toInt()}° | Edges: ${edges.size}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = Color.White,
                        modifier = Modifier.align(Alignment.TopStart).padding(10.dp)
                    )
                }

                SectionCard(title = "3D Modeling Tools (Point / Line / Extrude / Scale / Measure)") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(extrudeHeight, { extrudeHeight = it }, "Extrude Z (m)", Modifier.weight(1f))
                        NumericField(scaleFactor, { scaleFactor = it }, "Scale", Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = {
                            val h = extrudeHeight.toDoubleOrNull() ?: 4.0
                            val baseEdges = edges.filter { it.a.third == 0.0 && it.b.third == 0.0 }
                            baseEdges.forEach { e ->
                                edges.add(MeshEdge3D(Triple(e.a.first, e.a.second, h), Triple(e.b.first, e.b.second, h)))
                                edges.add(MeshEdge3D(e.a, Triple(e.a.first, e.a.second, h)))
                            }
                            measureInfo = "Extruded ${baseEdges.size} base edges by ${h}m"
                        }) { Text("Extrude Face") }
                        OutlinedButton(onClick = {
                            val totalLen = edges.sumOf { e ->
                                val dx = e.b.first - e.a.first; val dy = e.b.second - e.a.second; val dz = e.b.third - e.a.third
                                hypot(hypot(dx, dy), dz)
                            }
                            measureInfo = "Total 3D Edge Length: ${String.format(Locale.US, "%.3f", totalLen)} m"
                        }) { Text("Measure 3D") }
                        OutlinedButton(onClick = {
                            edges.removeAll { it.a.third != 0.0 || it.b.third != 0.0 }
                            measureInfo = "Reset to base footprint"
                        }) { Text("Reset") }
                    }
                    Text(measureInfo, style = MaterialTheme.typography.labelMedium, color = SurveyGreen)
                    Text(
                        "Note: Binary .SKP import/export requires the licensed Trimble SketchUp C API SDK. DXF 3D export is supported natively.",
                        style = MaterialTheme.typography.labelSmall,
                        color = SurveyAmber
                    )
                }
            }
        }
    }
}
