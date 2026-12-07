package com.example.engine

import com.example.data.db.SurveyPointEntity
import java.util.Locale
import kotlin.math.*

data class InverseResult(
    val azimuthDeg: Double,
    val bearingText: String,
    val horizontalDistance: Double,
    val slopeDistance: Double,
    val deltaN: Double,
    val deltaE: Double,
    val deltaZ: Double,
    val gradePercent: Double
)

data class ObservationCalcResult(
    val horizontalDistance: Double,
    val deltaElevation: Double,
    val targetN: Double,
    val targetE: Double,
    val targetZ: Double,
    val azimuthDeg: Double,
    val formulaUsed: String
)

data class FaceObservationPair(
    val flHzDeg: Double,
    val flVaDeg: Double,
    val flSd: Double,
    val frHzDeg: Double,
    val frVaDeg: Double,
    val frSd: Double
)

data class FaceAverageResult(
    val meanHzDeg: Double,
    val meanVaDeg: Double,
    val meanSd: Double,
    val hzDiffArcSec: Double,
    val vaIndexErrorArcSec: Double,
    val sdDiffMm: Double
)

data class SetOutResult(
    val azimuthToTargetDeg: Double,
    val backsightAzimuthDeg: Double,
    val turnAngleDeg: Double,
    val horizontalDistance: Double,
    val deltaN: Double,
    val deltaE: Double,
    val deltaZ: Double,
    val directionHint: String
)

data class BenchmarkObservationInput(
    val id: Int,
    val n: Double,
    val e: Double,
    val z: Double,
    val weight: Double = 1.0
)

data class BenchmarkAnalysisResult(
    val meanN: Double,
    val meanE: Double,
    val meanZ: Double,
    val weightedN: Double,
    val weightedE: Double,
    val weightedZ: Double,
    val stdDevN: Double,
    val stdDevE: Double,
    val stdDevZ: Double,
    val outlierIndices: List<Int>,
    val residualsMm: List<Double>,
    val qualityVerdict: String,
    val isAcceptable: Boolean,
    val reportText: String
)

data class TraverseLegInput(
    val station: String,
    val observedAngleDeg: Double,
    val distance: Double
)

data class AdjustedTraverseStation(
    val station: String,
    val rawN: Double,
    val rawE: Double,
    val bowditchN: Double,
    val bowditchE: Double,
    val transitN: Double,
    val transitE: Double
)

data class TraverseResult(
    val angularMisclosureDeg: Double,
    val angularMisclosureArcSec: Double,
    val linearMisclosureN: Double,
    val linearMisclosureE: Double,
    val totalMisclosure: Double,
    val totalPerimeter: Double,
    val relativePrecisionDenominator: Double,
    val precisionLabel: String,
    val stations: List<AdjustedTraverseStation>
)

data class HorizontalCurveResult(
    val tangentLength: Double,
    val curveLength: Double,
    val longChord: Double,
    val externalDistance: Double,
    val midOrdinate: Double
)

data class LevelingRowInput(
    val station: String,
    val bs: Double?,
    val isReading: Double?,
    val fs: Double?
)

data class LevelingRowResult(
    val station: String,
    val bs: Double?,
    val isReading: Double?,
    val fs: Double?,
    val hi: Double?,
    val elevation: Double
)

data class LevelingReport(
    val rows: List<LevelingRowResult>,
    val sumBs: Double,
    val sumFs: Double,
    val misclosure: Double
)

object SurveyMathEngine {

    fun normalizeAzimuth(deg: Double): Double {
        var a = deg % 360.0
        if (a < 0) a += 360.0
        return a
    }

    fun azimuthToBearing(azDeg: Double): String {
        val az = normalizeAzimuth(azDeg)
        return when {
            az <= 90.0 -> "N ${CoordinateEngine.ddToDms(az).format()} E"
            az <= 180.0 -> "S ${CoordinateEngine.ddToDms(180.0 - az).format()} E"
            az <= 270.0 -> "S ${CoordinateEngine.ddToDms(az - 180.0).format()} W"
            else -> "N ${CoordinateEngine.ddToDms(360.0 - az).format()} W"
        }
    }

    fun inverse(n1: Double, e1: Double, z1: Double, n2: Double, e2: Double, z2: Double): InverseResult {
        val dn = n2 - n1
        val de = e2 - e1
        val dz = z2 - z1
        val hd = hypot(dn, de)
        val sd = hypot(hd, dz)
        val az = normalizeAzimuth(Math.toDegrees(atan2(de, dn)))
        val grade = if (hd > 1e-9) (dz / hd) * 100.0 else 0.0
        return InverseResult(az, azimuthToBearing(az), hd, sd, dn, de, dz, grade)
    }

    fun polar(n1: Double, e1: Double, z1: Double, azimuthDeg: Double, hd: Double, dz: Double = 0.0): Triple<Double, Double, Double> {
        val rad = Math.toRadians(normalizeAzimuth(azimuthDeg))
        return Triple(n1 + hd * cos(rad), e1 + hd * sin(rad), z1 + dz)
    }

    fun computeObservation(
        stnN: Double, stnE: Double, stnZ: Double,
        bsN: Double, bsE: Double,
        hzAngleDeg: Double, vaZenithDeg: Double, slopeDist: Double,
        hi: Double, ht: Double, prismConstantMm: Double = 0.0
    ): ObservationCalcResult {
        val bsAz = inverse(stnN, stnE, stnZ, bsN, bsE, stnZ).azimuthDeg
        val targetAz = normalizeAzimuth(bsAz + hzAngleDeg)
        val correctedSd = slopeDist + prismConstantMm / 1000.0
        val vaRad = Math.toRadians(vaZenithDeg)
        val hd = abs(correctedSd * sin(vaRad))
        val dz = correctedSd * cos(vaRad) + hi - ht
        val (tN, tE, tZ) = polar(stnN, stnE, stnZ, targetAz, hd, dz)
        val formula = "Az = Az_BS + Hz | HD = SD_corr * sin(VA) | dZ = SD_corr * cos(VA) + HI - HT"
        return ObservationCalcResult(hd, dz, tN, tE, tZ, targetAz, formula)
    }

    fun averageFaceLeftRight(pair: FaceObservationPair): FaceAverageResult {
        val frHzReduced = normalizeAzimuth(pair.frHzDeg - 180.0)
        var diffHz = frHzReduced - normalizeAzimuth(pair.flHzDeg)
        if (diffHz > 180.0) diffHz -= 360.0
        if (diffHz < -180.0) diffHz += 360.0
        val meanHz = normalizeAzimuth(pair.flHzDeg + diffHz / 2.0)

        val vaSum = pair.flVaDeg + pair.frVaDeg
        val vaIndexErrDeg = (vaSum - 360.0) / 2.0
        val meanVa = pair.flVaDeg - vaIndexErrDeg

        val meanSd = (pair.flSd + pair.frSd) / 2.0
        val sdDiffMm = abs(pair.flSd - pair.frSd) * 1000.0
        return FaceAverageResult(
            meanHzDeg = meanHz,
            meanVaDeg = meanVa,
            meanSd = meanSd,
            hzDiffArcSec = abs(diffHz) * 3600.0,
            vaIndexErrorArcSec = abs(vaIndexErrDeg) * 3600.0,
            sdDiffMm = sdDiffMm
        )
    }

    fun computeSetOut(
        stnN: Double, stnE: Double, stnZ: Double,
        bsN: Double, bsE: Double,
        targetN: Double, targetE: Double, targetZ: Double,
        hi: Double, ht: Double,
        currentAzimuthDeg: Double? = null,
        currentHd: Double? = null
    ): SetOutResult {
        val bsAz = inverse(stnN, stnE, stnZ, bsN, bsE, stnZ).azimuthDeg
        val tgtInv = inverse(stnN, stnE, stnZ, targetN, targetE, targetZ)
        val turn = normalizeAzimuth(tgtInv.azimuthDeg - bsAz)

        val hint = if (currentAzimuthDeg != null && currentHd != null) {
            var dAng = tgtInv.azimuthDeg - normalizeAzimuth(currentAzimuthDeg)
            if (dAng > 180) dAng -= 360
            if (dAng < -180) dAng += 360
            val lr = if (dAng >= 0) "Move RIGHT ${String.format(Locale.US, "%.2f", abs(dAng))}°" else "Move LEFT ${String.format(Locale.US, "%.2f", abs(dAng))}°"
            val fb = tgtInv.horizontalDistance - currentHd
            val fbStr = if (fb >= 0) "BACK ${String.format(Locale.US, "%.3f", abs(fb))} m" else "FORWARD ${String.format(Locale.US, "%.3f", abs(fb))} m"
            "$lr | $fbStr | Cut/Fill dZ=${String.format(Locale.US, "%+.3f", tgtInv.deltaZ + hi - ht)} m"
        } else {
            "Turn ${CoordinateEngine.ddToDms(turn).format()} from BS | HD ${String.format(Locale.US, "%.3f", tgtInv.horizontalDistance)} m"
        }

        return SetOutResult(
            azimuthToTargetDeg = tgtInv.azimuthDeg,
            backsightAzimuthDeg = bsAz,
            turnAngleDeg = turn,
            horizontalDistance = tgtInv.horizontalDistance,
            deltaN = tgtInv.deltaN,
            deltaE = tgtInv.deltaE,
            deltaZ = tgtInv.deltaZ,
            directionHint = hint
        )
    }

    fun analyzeBenchmark(
        bmName: String,
        refN: Double, refE: Double, refZ: Double,
        observations: List<BenchmarkObservationInput>,
        toleranceMm: Double = 15.0
    ): BenchmarkAnalysisResult {
        require(observations.isNotEmpty()) { "At least one observation is required" }
        val count = observations.size
        val meanN = observations.map { it.n }.average()
        val meanE = observations.map { it.e }.average()
        val meanZ = observations.map { it.z }.average()

        val sumW = observations.sumOf { it.weight.coerceAtLeast(1e-6) }
        val wN = observations.sumOf { it.n * it.weight.coerceAtLeast(1e-6) } / sumW
        val wE = observations.sumOf { it.e * it.weight.coerceAtLeast(1e-6) } / sumW
        val wZ = observations.sumOf { it.z * it.weight.coerceAtLeast(1e-6) } / sumW

        fun stdDev(vals: List<Double>, m: Double): Double {
            if (vals.size < 2) return 0.0
            val variance = vals.sumOf { (it - m).pow(2) } / (vals.size - 1)
            return sqrt(variance)
        }
        val sdN = stdDev(observations.map { it.n }, meanN)
        val sdE = stdDev(observations.map { it.e }, meanE)
        val sdZ = stdDev(observations.map { it.z }, meanZ)

        val residualsMm = observations.map { obs ->
            sqrt((obs.n - meanN).pow(2) + (obs.e - meanE).pow(2) + (obs.z - meanZ).pow(2)) * 1000.0
        }
        val meanRes = residualsMm.average()
        val sdRes = stdDev(residualsMm, meanRes).coerceAtLeast(1e-6)

        val outliers = observations.mapIndexedNotNull { idx, _ ->
            if (count >= 3 && (residualsMm[idx] > toleranceMm || (residualsMm[idx] - meanRes) > 2.0 * sdRes)) idx else null
        }

        val maxSpreadMm = (residualsMm.maxOrNull() ?: 0.0)
        val rmseMm = sqrt(sdN * sdN + sdE * sdE + sdZ * sdZ) * 1000.0
        val acceptable = outliers.isEmpty() && maxSpreadMm <= toleranceMm
        val verdict = when {
            count < 2 -> "SINGLE OBS — Repeat at least 3+ observations to verify BM reliability"
            outliers.isNotEmpty() -> "OUTLIERS DETECTED (#${outliers.map { it + 1 }.joinToString()}) — Do not accept blind mean; re-observe or exclude outliers"
            maxSpreadMm > toleranceMm -> "HIGH DISPERSION (Max ${String.format(Locale.US, "%.1f", maxSpreadMm)}mm > ${toleranceMm}mm) — Poor quality"
            else -> "VERIFIED QUALITY (RMSE ${String.format(Locale.US, "%.2f", rmseMm)} mm) — Acceptable"
        }

        val report = buildString {
            appendLine("BM REPORT: $bmName (N_obs=$count)")
            appendLine("Ref: N=${fmt(refN)} E=${fmt(refE)} Z=${fmt(refZ)}")
            appendLine("Arithmetic Mean: N=${fmt(meanN)} E=${fmt(meanE)} Z=${fmt(meanZ)}")
            appendLine("Weighted Mean: N=${fmt(wN)} E=${fmt(wE)} Z=${fmt(wZ)}")
            appendLine("StdDev: dN=${fmt(sdN * 1000)}mm dE=${fmt(sdE * 1000)}mm dZ=${fmt(sdZ * 1000)}mm")
            appendLine("Verdict: $verdict")
        }

        return BenchmarkAnalysisResult(
            meanN, meanE, meanZ, wN, wE, wZ, sdN, sdE, sdZ,
            outliers, residualsMm, verdict, acceptable, report
        )
    }

    /**
     * Closed-loop Traverse calculation with Angular Misclosure, Linear Misclosure,
     * Relative Precision, Bowditch Adjustment, and Transit Rule.
     */
    fun computeClosedTraverse(
        startN: Double,
        startE: Double,
        initialBackAzimuthDeg: Double,
        legs: List<TraverseLegInput>,
        isInteriorAnglesRight: Boolean = true
    ): TraverseResult {
        require(legs.size >= 3) { "Closed traverse requires at least 3 legs" }
        val n = legs.size
        val theoreticalSumDeg = (n - 2) * 180.0
        val observedSumDeg = legs.sumOf { it.observedAngleDeg }
        val angMisclosureDeg = observedSumDeg - theoreticalSumDeg
        val angCorrectionPerAngle = -angMisclosureDeg / n

        // Adjust angles first so azimuths close
        val adjustedAngles = legs.map { it.observedAngleDeg + angCorrectionPerAngle }
        var currentAz = initialBackAzimuthDeg
        val rawCoords = mutableListOf(startN to startE)
        val dNs = mutableListOf<Double>()
        val dEs = mutableListOf<Double>()

        for (i in legs.indices) {
            val backAz = normalizeAzimuth(currentAz + 180.0)
            currentAz = if (isInteriorAnglesRight) {
                normalizeAzimuth(backAz + adjustedAngles[i])
            } else {
                normalizeAzimuth(backAz - adjustedAngles[i])
            }
            val azRad = Math.toRadians(currentAz)
            val dn = legs[i].distance * cos(azRad)
            val de = legs[i].distance * sin(azRad)
            dNs.add(dn)
            dEs.add(de)
            val prev = rawCoords.last()
            rawCoords.add((prev.first + dn) to (prev.second + de))
        }

        val linearMisN = rawCoords.last().first - startN
        val linearMisE = rawCoords.last().second - startE
        val totalMisclosure = hypot(linearMisN, linearMisE)
        val perimeter = legs.sumOf { it.distance }.coerceAtLeast(1e-9)
        val precisionDenom = if (totalMisclosure > 1e-9) perimeter / totalMisclosure else Double.POSITIVE_INFINITY
        val precisionLabel = if (precisionDenom.isInfinite()) "Exact (0.000m misclosure)" else "1 : ${precisionDenom.roundToInt()}"

        // Bowditch (Compass) & Transit Rule adjustments
        val sumAbsDn = dNs.sumOf { abs(it) }.coerceAtLeast(1e-9)
        val sumAbsDe = dEs.sumOf { abs(it) }.coerceAtLeast(1e-9)

        var bowN = startN
        var bowE = startE
        var trN = startN
        var trE = startE

        val adjustedStations = mutableListOf<AdjustedTraverseStation>()
        adjustedStations.add(AdjustedTraverseStation(legs[0].station, startN, startE, startN, startE, startN, startE))

        for (i in 0 until legs.lastIndex) {
            val legDist = legs[i].distance
            val bowCorrN = -linearMisN * (legDist / perimeter)
            val bowCorrE = -linearMisE * (legDist / perimeter)
            bowN += dNs[i] + bowCorrN
            bowE += dEs[i] + bowCorrE

            val trCorrN = -linearMisN * (abs(dNs[i]) / sumAbsDn)
            val trCorrE = -linearMisE * (abs(dEs[i]) / sumAbsDe)
            trN += dNs[i] + trCorrN
            trE += dEs[i] + trCorrE

            adjustedStations.add(
                AdjustedTraverseStation(
                    station = legs[i + 1].station,
                    rawN = rawCoords[i + 1].first,
                    rawE = rawCoords[i + 1].second,
                    bowditchN = bowN,
                    bowditchE = bowE,
                    transitN = trN,
                    transitE = trE
                )
            )
        }

        return TraverseResult(
            angularMisclosureDeg = angMisclosureDeg,
            angularMisclosureArcSec = angMisclosureDeg * 3600.0,
            linearMisclosureN = linearMisN,
            linearMisclosureE = linearMisE,
            totalMisclosure = totalMisclosure,
            totalPerimeter = perimeter,
            relativePrecisionDenominator = precisionDenom,
            precisionLabel = precisionLabel,
            stations = adjustedStations
        )
    }

    fun shoelaceArea(points: List<Pair<Double, Double>>): Double {
        if (points.size < 3) return 0.0
        var sum = 0.0
        for (i in points.indices) {
            val j = (i + 1) % points.size
            sum += points[i].first * points[j].second - points[j].first * points[i].second
        }
        return abs(sum) * 0.5
    }

    fun bearingBearingIntersection(
        n1: Double, e1: Double, az1Deg: Double,
        n2: Double, e2: Double, az2Deg: Double
    ): Pair<Double, Double>? {
        val a1 = Math.toRadians(normalizeAzimuth(az1Deg))
        val a2 = Math.toRadians(normalizeAzimuth(az2Deg))
        val sinDiff = sin(a1 - a2)
        if (abs(sinDiff) < 1e-9) return null
        val dn = n2 - n1
        val de = e2 - e1
        val d1 = (de * cos(a2) - dn * sin(a2)) / sin(a1 - a2)
        return (n1 + d1 * cos(a1)) to (e1 + d1 * sin(a1))
    }

    /**
     * 2-Point Distance-Angle Resection (Station from 2 known points A and B using distances dA, dB).
     * Returns candidate pair (left/right of baseline AB).
     */
    fun twoPointDistanceResection(
        nA: Double, eA: Double, dA: Double,
        nB: Double, eB: Double, dB: Double
    ): Pair<Pair<Double, Double>, Pair<Double, Double>>? {
        val distAB = hypot(nB - nA, eB - eA)
        if (distAB < 1e-6 || dA + dB < distAB || abs(dA - dB) > distAB) return null
        val a = (dA * dA - dB * dB + distAB * distAB) / (2.0 * distAB)
        val h = sqrt((dA * dA - a * a).coerceAtLeast(0.0))
        val midN = nA + a * (nB - nA) / distAB
        val midE = eA + a * (eB - eA) / distAB
        val p1 = (midN + h * (eB - eA) / distAB) to (midE - h * (nB - nA) / distAB)
        val p2 = (midN - h * (eB - eA) / distAB) to (midE + h * (nB - nA) / distAB)
        return p1 to p2
    }

    /**
     * 3-Point Tienstra Resection from known points A, B, C (clockwise) with interior angles alpha(at P to BC), beta(CA), gamma(AB).
     */
    fun threePointResectionTienstra(
        nA: Double, eA: Double,
        nB: Double, eB: Double,
        nC: Double, eC: Double,
        angleP_BC_Deg: Double,
        angleP_CA_Deg: Double,
        angleP_AB_Deg: Double
    ): Pair<Double, Double>? {
        val invAB = inverse(nA, eA, 0.0, nB, eB, 0.0)
        val invBC = inverse(nB, eB, 0.0, nC, eC, 0.0)
        val invCA = inverse(nC, eC, 0.0, nA, eA, 0.0)
        val angA = normalizeAzimuth(invAB.azimuthDeg - (invCA.azimuthDeg + 180.0))
        val angB = normalizeAzimuth(invBC.azimuthDeg - (invAB.azimuthDeg + 180.0))
        val angC = normalizeAzimuth(invCA.azimuthDeg - (invBC.azimuthDeg + 180.0))

        fun cot(deg: Double): Double = 1.0 / tan(Math.toRadians(deg))
        val k1 = 1.0 / (cot(angA) - cot(angleP_BC_Deg))
        val k2 = 1.0 / (cot(angB) - cot(angleP_CA_Deg))
        val k3 = 1.0 / (cot(angC) - cot(angleP_AB_Deg))
        val sumK = k1 + k2 + k3
        if (abs(sumK) < 1e-9 || sumK.isNaN()) return null
        val nP = (k1 * nA + k2 * nB + k3 * nC) / sumK
        val eP = (k1 * eA + k2 * eB + k3 * eC) / sumK
        return nP to eP
    }

    fun pointToBaselineOffset(
        n1: Double, e1: Double,
        n2: Double, e2: Double,
        nP: Double, eP: Double
    ): Pair<Double, Double> {
        val baseLen = hypot(n2 - n1, e2 - e1).coerceAtLeast(1e-9)
        val uN = (n2 - n1) / baseLen
        val uE = (e2 - e1) / baseLen
        val dN = nP - n1
        val dE = eP - e1
        val chainage = dN * uN + dE * uE
        val offsetRight = dE * uN - dN * uE
        return chainage to offsetRight
    }

    fun horizontalCurve(radius: Double, deflectionDeg: Double): HorizontalCurveResult {
        val rad = Math.toRadians(deflectionDeg)
        val t = radius * tan(rad / 2.0)
        val l = radius * rad
        val lc = 2.0 * radius * sin(rad / 2.0)
        val e = radius * (1.0 / cos(rad / 2.0) - 1.0)
        val m = radius * (1.0 - cos(rad / 2.0))
        return HorizontalCurveResult(t, l, lc, e, m)
    }

    fun computeLeveling(startBmElevation: Double, inputs: List<LevelingRowInput>): LevelingReport {
        val out = mutableListOf<LevelingRowResult>()
        var currentElev = startBmElevation
        var currentHi: Double? = null
        var sumBs = 0.0
        var sumFs = 0.0

        inputs.forEachIndexed { idx, row ->
            if (row.fs != null && currentHi != null) {
                currentElev = currentHi!! - row.fs
                sumFs += row.fs
            } else if (row.isReading != null && currentHi != null) {
                currentElev = currentHi!! - row.isReading
            }

            if (row.bs != null) {
                currentHi = currentElev + row.bs
                sumBs += row.bs
            }

            out.add(
                LevelingRowResult(
                    station = row.station.ifBlank { "TP${idx + 1}" },
                    bs = row.bs,
                    isReading = row.isReading,
                    fs = row.fs,
                    hi = currentHi,
                    elevation = currentElev
                )
            )
        }
        val misclosure = (out.lastOrNull()?.elevation ?: startBmElevation) - startBmElevation
        return LevelingReport(out, sumBs, sumFs, misclosure)
    }

    fun averageEndAreaVolume(area1: Double, area2: Double, length: Double): Double =
        ((area1 + area2) / 2.0) * length

    fun prismoidalVolume(area1: Double, areaMid: Double, area2: Double, length: Double): Double =
        (length / 6.0) * (area1 + 4.0 * areaMid + area2)

    private fun fmt(v: Double): String = String.format(Locale.US, "%.3f", v)
}
