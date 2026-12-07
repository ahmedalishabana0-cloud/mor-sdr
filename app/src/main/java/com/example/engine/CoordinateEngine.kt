package com.example.engine

import java.util.Locale
import kotlin.math.*

data class Ellipsoid(
    val name: String,
    val a: Double,
    val invF: Double
) {
    val f: Double get() = 1.0 / invF
    val b: Double get() = a * (1.0 - f)
    val e2: Double get() = 2 * f - f * f
    val ep2: Double get() = e2 / (1.0 - e2)

    companion object {
        val WGS84 = Ellipsoid("WGS 84", 6378137.0, 298.257223563)
        val HELMERT_1906 = Ellipsoid("Helmert 1906", 6378200.0, 298.3)
        val INTERNATIONAL_1924 = Ellipsoid("International 1924 (Hayford)", 6378388.0, 297.0)
        val CLARKE_1880 = Ellipsoid("Clarke 1880", 6378249.145, 293.465)

        val ALL = listOf(WGS84, HELMERT_1906, INTERNATIONAL_1924, CLARKE_1880)
    }
}

/**
 * 3-Parameter Geocentric Datum Shift from the Datum to WGS84 (Delta X, Y, Z in meters).
 * Old Egyptian 1907 (EPSG:4229 / NIMA TR8350.2) uses: dX = -130.0, dY = +110.0, dZ = -13.0 m.
 */
data class DatumDefinition(
    val id: String,
    val name: String,
    val ellipsoid: Ellipsoid,
    val dxToWgs84: Double,
    val dyToWgs84: Double,
    val dzToWgs84: Double,
    val documentationNote: String
) {
    companion object {
        val WGS84 = DatumDefinition(
            id = "WGS84",
            name = "WGS 84",
            ellipsoid = Ellipsoid.WGS84,
            dxToWgs84 = 0.0,
            dyToWgs84 = 0.0,
            dzToWgs84 = 0.0,
            documentationNote = "Global geocentric reference datum (EPSG:4326)."
        )
        val OLD_EGYPTIAN_1907 = DatumDefinition(
            id = "EGYPT1907",
            name = "Old Egyptian 1907 (EPSG:4229)",
            ellipsoid = Ellipsoid.HELMERT_1906,
            dxToWgs84 = -130.0,
            dyToWgs84 = 110.0,
            dzToWgs84 = -13.0,
            documentationNote = "Helmert 1906 ellipsoid. Standard NIMA/EPSG:1141 shift to WGS84: dX=-130m, dY=+110m, dZ=-13m (±3-5m regional accuracy)."
        )
        val ED50 = DatumDefinition(
            id = "ED50",
            name = "European Datum 1950",
            ellipsoid = Ellipsoid.INTERNATIONAL_1924,
            dxToWgs84 = -87.0,
            dyToWgs84 = -98.0,
            dzToWgs84 = -121.0,
            documentationNote = "International 1924 ellipsoid, standard Mediterranean mean shift."
        )
        val ALL = listOf(WGS84, OLD_EGYPTIAN_1907, ED50)
    }
}

data class TmProjectionParams(
    val id: String,
    val name: String,
    val centralMeridianDeg: Double,
    val originLatDeg: Double,
    val scaleFactor: Double,
    val falseEasting: Double,
    val falseNorthing: Double,
    val datum: DatumDefinition,
    val isVerifiedStandard: Boolean = true,
    val notes: String = ""
)

object EgyptianAtmZones {
    val RED_BELT = TmProjectionParams(
        id = "EGY_RED",
        name = "Egyptian Red Belt (ETM)",
        centralMeridianDeg = 31.0,
        originLatDeg = 30.0,
        scaleFactor = 1.0,
        falseEasting = 615000.0,
        falseNorthing = 810000.0,
        datum = DatumDefinition.OLD_EGYPTIAN_1907,
        isVerifiedStandard = true,
        notes = "EPSG:22992 | Nile Valley & Delta | CM=31°E, Lat0=30°N, k0=1.0, FE=615000, FN=810000, Helmert 1906"
    )
    val PURPLE_BELT = TmProjectionParams(
        id = "EGY_PURPLE",
        name = "Egyptian Purple Belt (ETM)",
        centralMeridianDeg = 27.0,
        originLatDeg = 30.0,
        scaleFactor = 1.0,
        falseEasting = 700000.0,
        falseNorthing = 200000.0,
        datum = DatumDefinition.OLD_EGYPTIAN_1907,
        isVerifiedStandard = true,
        notes = "EPSG:22991 | Western Desert | CM=27°E, Lat0=30°N, k0=1.0, FE=700000, FN=200000, Helmert 1906"
    )
    val BLUE_BELT = TmProjectionParams(
        id = "EGY_BLUE",
        name = "Egyptian Blue Belt (ETM)",
        centralMeridianDeg = 35.0,
        originLatDeg = 30.0,
        scaleFactor = 1.0,
        falseEasting = 300000.0,
        falseNorthing = 1100000.0,
        datum = DatumDefinition.OLD_EGYPTIAN_1907,
        isVerifiedStandard = true,
        notes = "EPSG:22993 | Eastern Desert & Sinai | CM=35°E, Lat0=30°N, k0=1.0, FE=300000, FN=1100000, Helmert 1906"
    )
    val MTM_SINAI = TmProjectionParams(
        id = "EGY_MTM",
        name = "Egyptian MTM (Modified TM)",
        centralMeridianDeg = 31.0,
        originLatDeg = 0.0,
        scaleFactor = 0.9999,
        falseEasting = 300000.0,
        falseNorthing = 0.0,
        datum = DatumDefinition.WGS84,
        isVerifiedStandard = false,
        notes = "Project-specific Modified TM. Verify CM, k0, FE, and FN with project specs before field use!"
    )

    val ALL = listOf(RED_BELT, PURPLE_BELT, BLUE_BELT, MTM_SINAI)
}

data class GeodeticPoint(val latDeg: Double, val lonDeg: Double, val height: Double = 0.0)
data class ProjectedPoint(val easting: Double, val northing: Double, val elevation: Double = 0.0)
data class DmsValue(val degrees: Int, val minutes: Int, val seconds: Double, val isNegative: Boolean) {
    fun format(isLat: Boolean? = null): String {
        val hemi = when (isLat) {
            true -> if (isNegative) "S" else "N"
            false -> if (isNegative) "W" else "E"
            null -> if (isNegative) "-" else ""
        }
        val prefix = if (isLat == null && isNegative) "-" else ""
        val suffix = if (isLat != null) " $hemi" else ""
        return String.format(Locale.US, "%s%d° %02d' %06.3f\"%s", prefix, abs(degrees), abs(minutes), abs(seconds), suffix)
    }
}

object CoordinateEngine {

    fun ddToDms(decimalDeg: Double): DmsValue {
        val neg = decimalDeg < 0
        val absVal = abs(decimalDeg)
        var d = floor(absVal).toInt()
        val minFloat = (absVal - d) * 60.0
        var m = floor(minFloat).toInt()
        var s = (minFloat - m) * 60.0
        if (s >= 59.9999) {
            s = 0.0
            m += 1
        }
        if (m >= 60) {
            m = 0
            d += 1
        }
        return DmsValue(d, m, s, neg)
    }

    fun dmsToDd(degrees: Int, minutes: Int, seconds: Double, isNegative: Boolean = false): Double {
        val sign = if (isNegative || degrees < 0) -1.0 else 1.0
        return sign * (abs(degrees) + abs(minutes) / 60.0 + abs(seconds) / 3600.0)
    }

    fun parseDmsString(input: String): Double? {
        val clean = input.trim().uppercase(Locale.US)
        clean.toDoubleOrNull()?.let { return it }
        val neg = clean.startsWith("-") || clean.contains("S") || clean.contains("W")
        val nums = Regex("""\d+(?:\.\d+)?""").findAll(clean).map { it.value.toDouble() }.toList()
        if (nums.isEmpty()) return null
        val d = nums[0]
        val m = nums.getOrElse(1) { 0.0 }
        val s = nums.getOrElse(2) { 0.0 }
        val valAbs = d + m / 60.0 + s / 3600.0
        return if (neg) -valAbs else valAbs
    }

    fun transformDatum(point: GeodeticPoint, from: DatumDefinition, to: DatumDefinition): GeodeticPoint {
        if (from.id == to.id) return point
        // Geodetic (from) -> Geocentric XYZ
        val (x1, y1, z1) = geodeticToGeocentric(point.latDeg, point.lonDeg, point.height, from.ellipsoid)
        // Shift to WGS84
        val xWgs = x1 + from.dxToWgs84
        val yWgs = y1 + from.dyToWgs84
        val zWgs = z1 + from.dzToWgs84
        // Shift from WGS84 to target
        val x2 = xWgs - to.dxToWgs84
        val y2 = yWgs - to.dyToWgs84
        val z2 = zWgs - to.dzToWgs84
        // Geocentric XYZ -> Geodetic (to)
        return geocentricToGeodetic(x2, y2, z2, to.ellipsoid)
    }

    private fun geodeticToGeocentric(latDeg: Double, lonDeg: Double, h: Double, el: Ellipsoid): Triple<Double, Double, Double> {
        val lat = Math.toRadians(latDeg)
        val lon = Math.toRadians(lonDeg)
        val sinLat = sin(lat)
        val cosLat = cos(lat)
        val nu = el.a / sqrt(1.0 - el.e2 * sinLat * sinLat)
        val x = (nu + h) * cosLat * cos(lon)
        val y = (nu + h) * cosLat * sin(lon)
        val z = (nu * (1.0 - el.e2) + h) * sinLat
        return Triple(x, y, z)
    }

    private fun geocentricToGeodetic(x: Double, y: Double, z: Double, el: Ellipsoid): GeodeticPoint {
        val p = hypot(x, y)
        val lon = atan2(y, x)
        var lat = atan2(z, p * (1.0 - el.e2))
        var h = 0.0
        repeat(10) {
            val sinLat = sin(lat)
            val nu = el.a / sqrt(1.0 - el.e2 * sinLat * sinLat)
            h = p / cos(lat) - nu
            lat = atan2(z + el.e2 * nu * sinLat, p)
        }
        return GeodeticPoint(Math.toDegrees(lat), Math.toDegrees(lon), h)
    }

    private fun meridionalArc(latRad: Double, el: Ellipsoid): Double {
        val e2 = el.e2
        val e4 = e2 * e2
        val e6 = e4 * e2
        val a0 = 1.0 - e2 / 4.0 - 3.0 * e4 / 64.0 - 5.0 * e6 / 256.0
        val a2 = 3.0 / 8.0 * (e2 + e4 / 4.0 + 15.0 * e6 / 128.0)
        val a4 = 15.0 / 256.0 * (e4 + 3.0 * e6 / 4.0)
        val a6 = 35.0 * e6 / 3072.0
        return el.a * (a0 * latRad - a2 * sin(2 * latRad) + a4 * sin(4 * latRad) - a6 * sin(6 * latRad))
    }

    fun geodeticToTm(point: GeodeticPoint, params: TmProjectionParams, inputDatum: DatumDefinition = DatumDefinition.WGS84): ProjectedPoint {
        val localGeo = transformDatum(point, inputDatum, params.datum)
        val el = params.datum.ellipsoid
        val lat = Math.toRadians(localGeo.latDeg)
        val lon = Math.toRadians(localGeo.lonDeg)
        val lat0 = Math.toRadians(params.originLatDeg)
        val lon0 = Math.toRadians(params.centralMeridianDeg)

        val e2 = el.e2
        val ep2 = el.ep2
        val sinLat = sin(lat)
        val cosLat = cos(lat)
        val tanLat = tan(lat)

        val nu = el.a / sqrt(1.0 - e2 * sinLat * sinLat)
        val t = tanLat * tanLat
        val c = ep2 * cosLat * cosLat
        val a = (lon - lon0) * cosLat

        val m = meridionalArc(lat, el)
        val m0 = meridionalArc(lat0, el)

        val easting = params.falseEasting + params.scaleFactor * nu * (
            a + (1.0 - t + c) * a.pow(3) / 6.0 +
                (5.0 - 18.0 * t + t * t + 72.0 * c - 58.0 * ep2) * a.pow(5) / 120.0
            )

        val northing = params.falseNorthing + params.scaleFactor * (
            (m - m0) + nu * tanLat * (
                a * a / 2.0 +
                    (5.0 - t + 9.0 * c + 4.0 * c * c) * a.pow(4) / 24.0 +
                    (61.0 - 58.0 * t + t * t + 600.0 * c - 330.0 * ep2) * a.pow(6) / 720.0
                )
            )
        return ProjectedPoint(easting, northing, localGeo.height)
    }

    fun tmToGeodetic(proj: ProjectedPoint, params: TmProjectionParams, outputDatum: DatumDefinition = DatumDefinition.WGS84): GeodeticPoint {
        val el = params.datum.ellipsoid
        val e2 = el.e2
        val ep2 = el.ep2
        val e1 = (1.0 - sqrt(1.0 - e2)) / (1.0 + sqrt(1.0 - e2))
        val m0 = meridionalArc(Math.toRadians(params.originLatDeg), el)

        val m = m0 + (proj.northing - params.falseNorthing) / params.scaleFactor
        val mu = m / (el.a * (1.0 - e2 / 4.0 - 3.0 * e2 * e2 / 64.0 - 5.0 * e2.pow(3) / 256.0))

        val phi1 = mu +
            (3.0 * e1 / 2.0 - 27.0 * e1.pow(3) / 32.0) * sin(2.0 * mu) +
            (21.0 * e1 * e1 / 16.0 - 55.0 * e1.pow(4) / 32.0) * sin(4.0 * mu) +
            (151.0 * e1.pow(3) / 96.0) * sin(6.0 * mu) +
            (1097.0 * e1.pow(4) / 512.0) * sin(8.0 * mu)

        val sinP = sin(phi1)
        val cosP = cos(phi1)
        val tanP = tan(phi1)
        val c1 = ep2 * cosP * cosP
        val t1 = tanP * tanP
        val n1 = el.a / sqrt(1.0 - e2 * sinP * sinP)
        val r1 = el.a * (1.0 - e2) / (1.0 - e2 * sinP * sinP).pow(1.5)
        val d = (proj.easting - params.falseEasting) / (n1 * params.scaleFactor)

        val lat = phi1 - (n1 * tanP / r1) * (
            d * d / 2.0 -
                (5.0 + 3.0 * t1 + 10.0 * c1 - 4.0 * c1 * c1 - 9.0 * ep2) * d.pow(4) / 24.0 +
                (61.0 + 90.0 * t1 + 298.0 * c1 + 45.0 * t1 * t1 - 252.0 * ep2 - 3.0 * c1 * c1) * d.pow(6) / 720.0
            )
        val lon = Math.toRadians(params.centralMeridianDeg) + (
            d - (1.0 + 2.0 * t1 + c1) * d.pow(3) / 6.0 +
                (5.0 - 2.0 * c1 + 28.0 * t1 - 3.0 * c1 * c1 + 8.0 * ep2 + 24.0 * t1 * t1) * d.pow(5) / 120.0
            ) / cosP

        val geoLocal = GeodeticPoint(Math.toDegrees(lat), Math.toDegrees(lon), proj.elevation)
        return transformDatum(geoLocal, params.datum, outputDatum)
    }

    fun utmParams(zone: Int, isNorth: Boolean, datum: DatumDefinition = DatumDefinition.WGS84): TmProjectionParams {
        val cm = (zone - 1) * 6.0 - 180.0 + 3.0
        return TmProjectionParams(
            id = "UTM_${zone}${if (isNorth) "N" else "S"}",
            name = "UTM Zone $zone${if (isNorth) "N" else "S"}",
            centralMeridianDeg = cm,
            originLatDeg = 0.0,
            scaleFactor = 0.9996,
            falseEasting = 500000.0,
            falseNorthing = if (isNorth) 0.0 else 10000000.0,
            datum = datum
        )
    }

    fun autoUtmZone(lonDeg: Double, latDeg: Double): Pair<Int, Boolean> {
        var zone = floor((lonDeg + 180.0) / 6.0).toInt() + 1
        zone = zone.coerceIn(1, 60)
        // Norway / Svalbard special zones
        if (latDeg in 56.0..64.0 && lonDeg in 3.0..12.0) zone = 32
        if (latDeg in 72.0..84.0) {
            zone = when {
                lonDeg in 0.0..9.0 -> 31
                lonDeg in 9.0..21.0 -> 33
                lonDeg in 21.0..33.0 -> 35
                lonDeg in 33.0..42.0 -> 37
                else -> zone
            }
        }
        return zone to (latDeg >= 0.0)
    }

    private const val MGRS_LAT_BANDS = "CDEFGHJKLMNPQRSTUVWXX"
    private const val SET_ORIGIN_COLUMN_LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val SET_ORIGIN_ROW_LETTERS = "ABCDEFGHJKLMNPQRSTUV"

    fun geodeticToMgrs(latDeg: Double, lonDeg: Double, precisionDigits: Int = 5): String {
        val (zone, isNorth) = autoUtmZone(lonDeg, latDeg)
        val utm = geodeticToTm(GeodeticPoint(latDeg, lonDeg), utmParams(zone, isNorth))
        val bandIdx = ((latDeg + 80.0) / 8.0).toInt().coerceIn(0, MGRS_LAT_BANDS.lastIndex)
        val band = MGRS_LAT_BANDS[bandIdx]

        val set = ((zone - 1) % 6) + 1
        val colOrigin = ((set - 1) % 3) * 8
        val colIdx = (colOrigin + floor(utm.easting / 100000.0).toInt() - 1) % 24
        val colLetter = SET_ORIGIN_COLUMN_LETTERS[colIdx]

        val rowOrigin = if (set % 2 == 0) 5 else 0
        val northing100k = floor(utm.northing / 100000.0).toInt()
        val rowIdx = (rowOrigin + northing100k) % 20
        val rowLetter = SET_ORIGIN_ROW_LETTERS[rowIdx]

        val eRem = (utm.easting % 100000.0).toInt().coerceIn(0, 99999)
        val nRem = (utm.northing % 100000.0).toInt().coerceIn(0, 99999)
        val div = 10.0.pow(5 - precisionDigits).toInt().coerceAtLeast(1)
        val eStr = String.format(Locale.US, "%0${precisionDigits}d", eRem / div)
        val nStr = String.format(Locale.US, "%0${precisionDigits}d", nRem / div)

        return "$zone$band $colLetter$rowLetter $eStr $nStr"
    }

    fun mgrsToGeodetic(mgrsRaw: String): GeodeticPoint? {
        val clean = mgrsRaw.replace(" ", "").uppercase(Locale.US)
        val match = Regex("""^(\d{1,2})([C-HJ-NP-X])([A-HJ-NP-Z])([A-HJ-NP-V])(\d+)$""").find(clean) ?: return null
        val zone = match.groupValues[1].toInt()
        val band = match.groupValues[2][0]
        val colLetter = match.groupValues[3][0]
        val rowLetter = match.groupValues[4][0]
        val digits = match.groupValues[5]
        if (digits.length % 2 != 0 || digits.isEmpty()) return null
        val half = digits.length / 2
        val scale = 10.0.pow(5 - half)
        val ePart = digits.substring(0, half).toDouble() * scale + scale * 0.5
        val nPart = digits.substring(half).toDouble() * scale + scale * 0.5

        val set = ((zone - 1) % 6) + 1
        val colOrigin = ((set - 1) % 3) * 8
        val colPos = SET_ORIGIN_COLUMN_LETTERS.indexOf(colLetter)
        val e100k = (((colPos - colOrigin + 24) % 24) + 1) * 100000.0

        val rowOrigin = if (set % 2 == 0) 5 else 0
        val rowPos = SET_ORIGIN_ROW_LETTERS.indexOf(rowLetter)
        val rowOffset = (rowPos - rowOrigin + 20) % 20

        val bandIdx = MGRS_LAT_BANDS.indexOf(band)
        val approxLat = -80.0 + bandIdx * 8.0 + 4.0
        val isNorth = band >= 'N'
        val approxNorthing = geodeticToTm(GeodeticPoint(approxLat, (zone - 1) * 6.0 - 177.0), utmParams(zone, isNorth)).northing

        var bestNorthing = rowOffset * 100000.0 + nPart
        while (bestNorthing + 2_000_000.0 - approxNorthing < 1_000_000.0) {
            bestNorthing += 2_000_000.0
        }
        val finalNorthing = (floor(approxNorthing / 2_000_000.0) * 2_000_000.0 + rowOffset * 100000.0 + nPart).let { candidate ->
            when {
                abs((candidate - 2_000_000.0) - approxNorthing) < abs(candidate - approxNorthing) -> candidate - 2_000_000.0
                abs((candidate + 2_000_000.0) - approxNorthing) < abs(candidate - approxNorthing) -> candidate + 2_000_000.0
                else -> candidate
            }
        }

        val easting = e100k + ePart
        return tmToGeodetic(ProjectedPoint(easting, finalNorthing), utmParams(zone, isNorth))
    }

    fun autoEgyptianBelt(lonDeg: Double): TmProjectionParams = when {
        lonDeg < 29.0 -> EgyptianAtmZones.PURPLE_BELT
        lonDeg <= 33.0 -> EgyptianAtmZones.RED_BELT
        else -> EgyptianAtmZones.BLUE_BELT
    }

    fun nezToEnz(n: Double, e: Double, z: Double): Triple<Double, Double, Double> = Triple(e, n, z)
}
