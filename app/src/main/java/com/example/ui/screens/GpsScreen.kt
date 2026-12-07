package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.GnssStatus
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.db.SurveyPointEntity
import com.example.engine.*
import com.example.ui.i18n.LocalStrings
import com.example.ui.theme.SurveyAmber
import com.example.ui.theme.SurveyGreen
import com.example.ui.viewmodel.MainViewModel
import com.google.android.gms.location.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@SuppressLint("MissingPermission")
@Composable
fun GpsScreen(
    vm: MainViewModel,
    onBack: () -> Unit
) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    val activePoints by vm.activePoints.collectAsState()

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasLocationPermission = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
    }

    var currentLocation by remember { mutableStateOf<Location?>(null) }
    var satTotal by remember { mutableIntStateOf(0) }
    var satUsed by remember { mutableIntStateOf(0) }
    var isLogging by remember { mutableStateOf(false) }

    var pointName by remember { mutableStateOf("GPS_${activePoints.size + 1}") }
    var pointCode by remember { mutableStateOf("GPS") }
    var geoidUndulation by remember { mutableStateOf("") } // User-supplied N (optional); never fake MSL!

    DisposableEffect(hasLocationPermission) {
        if (!hasLocationPermission) {
            vm.setGpsActive(false)
            onDispose { }
        } else {
            vm.setGpsActive(true)
            val fused = LocationServices.getFusedLocationProviderClient(context)
            val req = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1500L)
                .setMinUpdateIntervalMillis(1000L)
                .build()
            val locCallback = object : LocationCallback() {
                override fun onLocationResult(result: LocationResult) {
                    result.lastLocation?.let { loc ->
                        currentLocation = loc
                        if (isLogging) {
                            val (z, isN) = CoordinateEngine.autoUtmZone(loc.longitude, loc.latitude)
                            val utm = CoordinateEngine.geodeticToTm(
                                GeodeticPoint(loc.latitude, loc.longitude, loc.altitude),
                                CoordinateEngine.utmParams(z, isN)
                            )
                            vm.addOrUpdatePoint(
                                SurveyPointEntity(
                                    projectId = settings.activeProjectId,
                                    pointNumber = "LOG_${System.currentTimeMillis() % 10000}",
                                    code = pointCode,
                                    northing = utm.northing,
                                    easting = utm.easting,
                                    elevation = loc.altitude,
                                    description = "GNSS Acc ${String.format(Locale.US, "%.2f", loc.accuracy)}m",
                                    source = "GPS",
                                    accuracy = loc.accuracy.toDouble()
                                )
                            )
                        }
                    }
                }
            }
            fused.requestLocationUpdates(req, locCallback, Looper.getMainLooper())

            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val gnssCallback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                object : GnssStatus.Callback() {
                    override fun onSatelliteStatusChanged(status: GnssStatus) {
                        satTotal = status.satelliteCount
                        var used = 0
                        for (i in 0 until status.satelliteCount) {
                            if (status.usedInFix(i)) used++
                        }
                        satUsed = used
                    }
                }
            } else null

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && gnssCallback != null) {
                runCatching { lm.registerGnssStatusCallback(gnssCallback, null) }
            }

            onDispose {
                vm.setGpsActive(false)
                fused.removeLocationUpdates(locCallback)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && gnssCallback != null) {
                    runCatching { lm.unregisterGnssStatusCallback(gnssCallback) }
                }
            }
        }
    }

    Scaffold(
        topBar = {
            MoreSdrTopBar(
                title = s.toolGps,
                subtitle = if (hasLocationPermission) "GNSS Live Receiver • Used $satUsed / $satTotal Sats" else "Permission Required",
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
            if (!hasLocationPermission) {
                SectionCard(title = "GPS / GNSS Location Access") {
                    Text(
                        if (s.isArabic) "يتطلب رصد الإحداثيات الميدانية السماح بالوصول إلى الموقع (GPS/GNSS)."
                        else "Grant foreground location permission to read live GPS/GNSS coordinates, accuracy, bearing, and satellites.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(
                        onClick = {
                            permLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("grant_gps_btn")
                    ) {
                        Icon(Icons.Default.GpsFixed, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (s.isArabic) "تفعيل GPS" else "Enable GPS / GNSS")
                    }
                }
            } else {
                val loc = currentLocation
                SectionCard(title = "Live GNSS Telemetry") {
                    if (loc == null) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("Acquiring GNSS satellites fix...")
                        }
                    } else {
                        val (utmZ, isN) = CoordinateEngine.autoUtmZone(loc.longitude, loc.latitude)
                        val geoPt = GeodeticPoint(loc.latitude, loc.longitude, loc.altitude)
                        val utm = CoordinateEngine.geodeticToTm(geoPt, CoordinateEngine.utmParams(utmZ, isN))
                        val belt = CoordinateEngine.autoEgyptianBelt(loc.longitude)
                        val atm = CoordinateEngine.geodeticToTm(geoPt, belt)

                        MetricRow("Lat (DD)", String.format(Locale.US, "%.7f°", loc.latitude), highlight = true)
                        MetricRow("Lat (DMS)", CoordinateEngine.ddToDms(loc.latitude).format(true))
                        MetricRow("Lon (DD)", String.format(Locale.US, "%.7f°", loc.longitude), highlight = true)
                        MetricRow("Lon (DMS)", CoordinateEngine.ddToDms(loc.longitude).format(false))
                        MetricRow("Ellipsoidal Height (WGS84)", "${String.format(Locale.US, "%.3f", loc.altitude)} m")

                        val nGeoid = geoidUndulation.toDoubleOrNull()
                        if (nGeoid != null) {
                            MetricRow("MSL Orthometric (h - N)", "${String.format(Locale.US, "%.3f", loc.altitude - nGeoid)} m", highlight = true)
                        } else {
                            Text(
                                "Note: Android GPS provides WGS84 ellipsoidal height. Enter local Geoid Undulation (N) below to compute Orthometric (MSL) elevation.",
                                style = MaterialTheme.typography.labelSmall,
                                color = SurveyAmber
                            )
                        }
                        NumericField(geoidUndulation, { geoidUndulation = it }, "Geoid Undulation N (m, optional)", Modifier.fillMaxWidth())

                        HorizontalDivider()
                        MetricRow("UTM (${utmZ}${if (isN) "N" else "S"})", "N=${fmt(utm.northing)} E=${fmt(utm.easting)}", highlight = true)
                        MetricRow(belt.name, "N=${fmt(atm.northing)} E=${fmt(atm.easting)}")
                        MetricRow("Horizontal Accuracy", "±${String.format(Locale.US, "%.2f", loc.accuracy)} m")
                        MetricRow("Speed / Bearing", "${String.format(Locale.US, "%.2f", loc.speed)} m/s | ${String.format(Locale.US, "%.1f", loc.bearing)}°")
                        MetricRow("Satellites (Used / Total)", "$satUsed / $satTotal")
                        MetricRow("Fix Date / Time", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(loc.time)))

                        // Mini GNSS Accuracy Bullseye Plot
                        Canvas(modifier = Modifier.fillMaxWidth().height(110.dp)) {
                            val cx = size.width / 2f
                            val cy = size.height / 2f
                            drawCircle(Color(0xFF0284C7).copy(alpha = 0.25f), radius = 44f, center = Offset(cx, cy), style = Stroke(2f))
                            drawCircle(SurveyGreen.copy(alpha = 0.45f), radius = 22f, center = Offset(cx, cy), style = Stroke(2f))
                            drawLine(Color.Gray.copy(alpha = 0.4f), Offset(cx - 50f, cy), Offset(cx + 50f, cy), 1.5f)
                            drawLine(Color.Gray.copy(alpha = 0.4f), Offset(cx, cy - 50f), Offset(cx, cy + 50f), 1.5f)
                            drawCircle(SurveyGreen, radius = 6f, center = Offset(cx, cy))
                        }

                        HorizontalDivider()
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = pointName, onValueChange = { pointName = it }, label = { Text("Point Name") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = pointCode, onValueChange = { pointCode = it }, label = { Text("Code") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val elev = if (nGeoid != null) loc.altitude - nGeoid else loc.altitude
                                    vm.addOrUpdatePoint(
                                        SurveyPointEntity(
                                            projectId = settings.activeProjectId,
                                            pointNumber = pointName.ifBlank { "GPS_${activePoints.size + 1}" },
                                            code = pointCode,
                                            northing = utm.northing,
                                            easting = utm.easting,
                                            elevation = elev,
                                            description = "GNSS ±${String.format(Locale.US, "%.2f", loc.accuracy)}m",
                                            source = "GPS",
                                            accuracy = loc.accuracy.toDouble()
                                        )
                                    )
                                    pointName = "GPS_${activePoints.size + 2}"
                                    vm.showMessage("GPS point recorded")
                                },
                                modifier = Modifier.weight(1f).testTag("record_gps_pt_btn")
                            ) {
                                Icon(Icons.Default.AddLocationAlt, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Record Point")
                            }
                            OutlinedButton(
                                onClick = { isLogging = !isLogging },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (isLogging) "Stop Auto-Log" else "Auto-Log Track")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun fmt(v: Double): String = String.format(Locale.US, "%.3f", v)
