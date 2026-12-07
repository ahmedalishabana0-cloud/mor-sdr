package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.SurveyPointEntity
import com.example.engine.*
import com.example.ui.i18n.LocalStrings
import com.example.ui.theme.SurveyAmber
import com.example.ui.theme.SurveyGreen
import com.example.ui.viewmodel.MainViewModel
import java.util.Locale

enum class CoordTabMode { GEO_ALL, ATM_UTM, MGRS }

@Composable
fun CoordinateConverterScreen(
    vm: MainViewModel,
    initialMode: CoordTabMode = CoordTabMode.GEO_ALL,
    onBack: () -> Unit
) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val activePoints by vm.activePoints.collectAsState()

    var selectedMode by remember { mutableStateOf(initialMode) }

    // Default known Cairo reference point: 30.0444 N, 31.2357 E
    var latInput by remember { mutableStateOf("30.044420") }
    var lonInput by remember { mutableStateOf("31.235712") }
    var heightInput by remember { mutableStateOf("25.0") }

    var utmEInput by remember { mutableStateOf("329932.273") }
    var utmNInput by remember { mutableStateOf("3325209.615") }
    var utmZoneInput by remember { mutableStateOf("36") }
    var utmNorth by remember { mutableStateOf(true) }

    var selectedBelt by remember { mutableStateOf(EgyptianAtmZones.RED_BELT) }
    var customCm by remember { mutableStateOf("31.0") }
    var customFe by remember { mutableStateOf("615000.0") }
    var customFn by remember { mutableStateOf("810000.0") }
    var customK0 by remember { mutableStateOf("1.0") }

    var mgrsInput by remember { mutableStateOf("36R UU 29932 25209") }
    var coordOrder by remember { mutableStateOf("NEZ") }

    var resultLines by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var batchSummary by remember { mutableStateOf<String?>(null) }

    val exportBatchCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let {
            val sb = StringBuilder("Point,Src_N,Src_E,Lat_WGS84,Lon_WGS84,UTM_Zone,UTM_E,UTM_N,ATM_Belt,ATM_E,ATM_N,MGRS\n")
            activePoints.forEach { pt ->
                val geo = CoordinateEngine.tmToGeodetic(
                    ProjectedPoint(pt.easting, pt.northing, pt.elevation),
                    CoordinateEngine.utmParams(utmZoneInput.toIntOrNull() ?: 36, utmNorth)
                )
                val atm = CoordinateEngine.geodeticToTm(geo, selectedBelt)
                val mgrs = CoordinateEngine.geodeticToMgrs(geo.latDeg, geo.lonDeg)
                sb.appendLine("${pt.pointNumber},${pt.northing},${pt.easting},${geo.latDeg},${geo.lonDeg},${utmZoneInput}${if (utmNorth) "N" else "S"},${pt.easting},${pt.northing},${selectedBelt.name},${atm.easting},${atm.northing},$mgrs")
            }
            context.contentResolver.openOutputStream(it)?.use { os -> os.write(sb.toString().toByteArray()) }
            vm.showMessage("Exported batch coordinate conversion CSV")
        }
    }

    fun activeEgyptianParams(): TmProjectionParams {
        return if (selectedBelt.id == "EGY_MTM") {
            selectedBelt.copy(
                centralMeridianDeg = customCm.toDoubleOrNull() ?: 31.0,
                falseEasting = customFe.toDoubleOrNull() ?: 300000.0,
                falseNorthing = customFn.toDoubleOrNull() ?: 0.0,
                scaleFactor = customK0.toDoubleOrNull() ?: 0.9999
            )
        } else selectedBelt
    }

    fun convertFromGeodetic() {
        val lat = CoordinateEngine.parseDmsString(latInput) ?: return
        val lon = CoordinateEngine.parseDmsString(lonInput) ?: return
        val h = heightInput.toDoubleOrNull() ?: 0.0
        val geo = GeodeticPoint(lat, lon, h)

        val (autoZ, isN) = CoordinateEngine.autoUtmZone(lon, lat)
        utmZoneInput = autoZ.toString()
        utmNorth = isN
        val utmPt = CoordinateEngine.geodeticToTm(geo, CoordinateEngine.utmParams(autoZ, isN))
        utmEInput = String.format(Locale.US, "%.3f", utmPt.easting)
        utmNInput = String.format(Locale.US, "%.3f", utmPt.northing)

        val atmParams = activeEgyptianParams()
        val atmPt = CoordinateEngine.geodeticToTm(geo, atmParams)
        val mgrs = CoordinateEngine.geodeticToMgrs(lat, lon)
        mgrsInput = mgrs

        resultLines = listOf(
            "Lat (DD / DMS)" to "${String.format(Locale.US, "%.6f", lat)} | ${CoordinateEngine.ddToDms(lat).format(true)}",
            "Lon (DD / DMS)" to "${String.format(Locale.US, "%.6f", lon)} | ${CoordinateEngine.ddToDms(lon).format(false)}",
            "UTM (${autoZ}${if (isN) "N" else "S"})" to if (coordOrder == "NEZ") "N=${fmt(utmPt.northing)} E=${fmt(utmPt.easting)}" else "E=${fmt(utmPt.easting)} N=${fmt(utmPt.northing)}",
            atmParams.name to if (coordOrder == "NEZ") "N=${fmt(atmPt.northing)} E=${fmt(atmPt.easting)}" else "E=${fmt(atmPt.easting)} N=${fmt(atmPt.northing)}",
            "MGRS (1m)" to mgrs
        )
    }

    Scaffold(
        topBar = {
            MoreSdrTopBar(
                title = when (selectedMode) {
                    CoordTabMode.GEO_ALL -> s.toolConverter
                    CoordTabMode.ATM_UTM -> s.toolAtmUtm
                    CoordTabMode.MGRS -> s.toolMgrs
                },
                subtitle = "WGS84 • Helmert 1906 • Old Egyptian 1907 • MGRS",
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
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(selected = selectedMode == CoordTabMode.GEO_ALL, onClick = { selectedMode = CoordTabMode.GEO_ALL }, label = { Text("All Systems") })
                FilterChip(selected = selectedMode == CoordTabMode.ATM_UTM, onClick = { selectedMode = CoordTabMode.ATM_UTM }, label = { Text("Egyptian ATM & UTM") })
                FilterChip(selected = selectedMode == CoordTabMode.MGRS, onClick = { selectedMode = CoordTabMode.MGRS }, label = { Text("MGRS") })
                FilterChip(selected = coordOrder == "NEZ", onClick = { coordOrder = "NEZ" }, label = { Text("NEZ") })
                FilterChip(selected = coordOrder == "ENZ", onClick = { coordOrder = "ENZ" }, label = { Text("ENZ") })
            }

            // Egyptian Belt Selector & Full Documented Parameters
            SectionCard(title = "Egyptian ATM / ETM Projection & Datum Parameters") {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EgyptianAtmZones.ALL.forEach { belt ->
                        FilterChip(
                            selected = selectedBelt.id == belt.id,
                            onClick = { selectedBelt = belt },
                            label = { Text(belt.name.removePrefix("Egyptian ")) }
                        )
                    }
                }
                val activeP = activeEgyptianParams()
                Text(activeP.notes, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(activeP.datum.documentationNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                if (!activeP.isVerifiedStandard) {
                    Text(
                        "WARNING: Custom/MTM parameters are project-dependent. Verify CM, k0, FE, and FN before conversion.",
                        style = MaterialTheme.typography.labelMedium,
                        color = SurveyAmber,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(customCm, { customCm = it }, "CM (°E)", Modifier.weight(1f))
                        NumericField(customK0, { customK0 = it }, "Scale k0", Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(customFe, { customFe = it }, "False E", Modifier.weight(1f))
                        NumericField(customFn, { customFn = it }, "False N", Modifier.weight(1f))
                    }
                }
            }

            if (selectedMode == CoordTabMode.GEO_ALL || selectedMode == CoordTabMode.ATM_UTM) {
                SectionCard(title = "Geographic (DD or DMS) → UTM / Egyptian ATM / MGRS") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = latInput, onValueChange = { latInput = it }, label = { Text("Latitude") }, singleLine = true, modifier = Modifier.weight(1f).testTag("conv_lat_input"))
                        OutlinedTextField(value = lonInput, onValueChange = { lonInput = it }, label = { Text("Longitude") }, singleLine = true, modifier = Modifier.weight(1f).testTag("conv_lon_input"))
                    }
                    NumericField(value = heightInput, onValueChange = { heightInput = it }, label = "Height (m)", modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = { convertFromGeodetic() },
                        modifier = Modifier.fillMaxWidth().testTag("conv_geo_btn")
                    ) { Text("Convert from Geographic") }
                }

                SectionCard(title = "UTM / ATM Inverse → Geographic & Cross-System") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(value = utmNInput, onValueChange = { utmNInput = it }, label = "Northing (N)", modifier = Modifier.weight(1f))
                        NumericField(value = utmEInput, onValueChange = { utmEInput = it }, label = "Easting (E)", modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumericField(value = utmZoneInput, onValueChange = { utmZoneInput = it }, label = "UTM Zone", modifier = Modifier.weight(1f))
                        FilterChip(selected = utmNorth, onClick = { utmNorth = !utmNorth }, label = { Text(if (utmNorth) "North (N)" else "South (S)") })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val e = utmEInput.toDoubleOrNull() ?: return@OutlinedButton
                                val n = utmNInput.toDoubleOrNull() ?: return@OutlinedButton
                                val z = utmZoneInput.toIntOrNull()?.coerceIn(1, 60) ?: 36
                                val geo = CoordinateEngine.tmToGeodetic(ProjectedPoint(e, n), CoordinateEngine.utmParams(z, utmNorth))
                                latInput = String.format(Locale.US, "%.6f", geo.latDeg)
                                lonInput = String.format(Locale.US, "%.6f", geo.lonDeg)
                                convertFromGeodetic()
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("From UTM") }

                        Button(
                            onClick = {
                                val e = utmEInput.toDoubleOrNull() ?: return@Button
                                val n = utmNInput.toDoubleOrNull() ?: return@Button
                                val geo = CoordinateEngine.tmToGeodetic(ProjectedPoint(e, n), activeEgyptianParams())
                                latInput = String.format(Locale.US, "%.6f", geo.latDeg)
                                lonInput = String.format(Locale.US, "%.6f", geo.lonDeg)
                                convertFromGeodetic()
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("From ATM") }
                    }
                }
            }

            if (selectedMode == CoordTabMode.MGRS || selectedMode == CoordTabMode.GEO_ALL) {
                SectionCard(title = "MGRS Forward & Inverse") {
                    OutlinedTextField(
                        value = mgrsInput,
                        onValueChange = { mgrsInput = it },
                        label = { Text("MGRS Coordinate (e.g. 36R UU 29932 25209)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("conv_mgrs_input")
                    )
                    Button(
                        onClick = {
                            val geo = CoordinateEngine.mgrsToGeodetic(mgrsInput)
                            if (geo != null) {
                                latInput = String.format(Locale.US, "%.6f", geo.latDeg)
                                lonInput = String.format(Locale.US, "%.6f", geo.lonDeg)
                                convertFromGeodetic()
                            } else {
                                vm.showMessage("Invalid MGRS string")
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("conv_mgrs_btn")
                    ) { Text("Decode MGRS → Lat/Lon / UTM / ATM") }
                }
            }

            if (resultLines.isNotEmpty()) {
                SectionCard(title = "Conversion Results") {
                    resultLines.forEach { (k, v) -> MetricRow(k, v, highlight = true) }
                }
            }

            SectionCard(title = "Batch Convert Active Project (${activePoints.size} pts)") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val z = utmZoneInput.toIntOrNull() ?: 36
                            val preview = activePoints.take(5).joinToString("\n") { pt ->
                                val geo = CoordinateEngine.tmToGeodetic(ProjectedPoint(pt.easting, pt.northing), CoordinateEngine.utmParams(z, utmNorth))
                                val atm = CoordinateEngine.geodeticToTm(geo, activeEgyptianParams())
                                "#${pt.pointNumber} → ATM E=${fmt(atm.easting)} N=${fmt(atm.northing)}"
                            }.ifBlank { "No points in active project" }
                            batchSummary = preview
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Preview UTM→ATM") }
                    Button(
                        onClick = { exportBatchCsvLauncher.launch("converted_coordinates.csv") },
                        enabled = activePoints.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) { Text("Export Batch CSV") }
                }
                batchSummary?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = SurveyGreen) }
            }
        }
    }
}

private fun fmt(v: Double): String = String.format(Locale.US, "%.3f", v)
