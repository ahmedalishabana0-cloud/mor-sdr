package com.example

import com.example.data.db.SurveyPointEntity
import com.example.engine.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class EnginesUnitTest {

    @Test
    fun sdr_parseExportRoundTrip_andCorruptLines() {
        val sampleSdr = """
            00NMSDR33 V04-01    0000 07-Dec-26 14:30  111111
            01NMSOKKIA SET      SET530R
            10NMROAD_PRJ        12211
            03NM1.5500
            08KISTN1            3325200.1250    329900.4500     25.1200         BM
            CORRUPT_SHORT
            08KIP102            3325245.5000    329935.7500     26.0500         EDGE
            99XXUNKNOWN_LINE
        """.trimIndent()

        val parsed = SdrEngine.parseSdr(sampleSdr, projectId = 1L, fileName = "test.sdr")
        assertTrue(parsed.header.sdrVersion.contains("SDR33"))
        assertEquals("ROAD_PRJ", parsed.header.jobName)
        assertEquals(2, parsed.points.size)
        assertTrue(parsed.warnings.isNotEmpty())
        assertEquals(3325200.125, parsed.points[0].northing, 1e-4)

        val (exported, roundTripOk) = SdrEngine.exportSdr(
            parsed.points,
            SdrExportConfig(jobName = "job 1", prismHeight = 1.55)
        )
        assertTrue("Exported SDR must pass round-trip verification", roundTripOk)
        val reParsed = SdrEngine.parseSdr(exported)
        assertEquals(2, reParsed.points.size)
        assertEquals(3325245.500, reParsed.points[1].northing, 1e-3)
    }

    @Test
    fun sdr_batchCompare_detectsDuplicatesAndDeltas() {
        val a = listOf(
            SurveyPointEntity(projectId = 1, pointNumber = "1", northing = 100.0, easting = 200.0, elevation = 10.0),
            SurveyPointEntity(projectId = 1, pointNumber = "2", northing = 150.0, easting = 250.0, elevation = 12.0)
        )
        val b = listOf(
            SurveyPointEntity(projectId = 1, pointNumber = "1", northing = 100.0, easting = 200.0, elevation = 10.0),
            SurveyPointEntity(projectId = 1, pointNumber = "2", northing = 150.5, easting = 250.0, elevation = 12.0),
            SurveyPointEntity(projectId = 1, pointNumber = "3", northing = 180.0, easting = 280.0, elevation = 14.0)
        )
        val rep = SdrEngine.comparePointSets(a, b)
        assertEquals(2, rep.duplicatePointNumbers.size)
        assertEquals(1, rep.identicalPoints.size)
        assertEquals(1, rep.coordinateDifferences.size)
        assertEquals(0.5, rep.coordinateDifferences.first().dN, 1e-6)
        assertEquals(1, rep.onlyInSecond.size)
    }

    @Test
    fun sdr_performanceThreeThousandPoints() {
        val pts = (1..3000).map { i ->
            SurveyPointEntity(
                projectId = 1,
                pointNumber = "$i",
                code = if (i % 2 == 0) "RD" else "TOPO",
                northing = 3325000.0 + i * 0.5,
                easting = 329000.0 + i * 0.3,
                elevation = 20.0 + (i % 50) * 0.1
            )
        }
        val start = System.currentTimeMillis()
        val (sdr, ok) = SdrEngine.exportSdr(pts)
        val elapsed = System.currentTimeMillis() - start
        assertTrue(ok)
        assertTrue(sdr.length > 50000)
        assertTrue("3000-point SDR round-trip should complete quickly (<5s), took ${elapsed}ms", elapsed < 5000)
    }

    @Test
    fun coordinates_utmEgyptianAtmMgrsDmsRoundTrips() {
        // Cairo reference point: 30.044420 N, 31.235712 E
        val cairo = GeodeticPoint(30.044420, 31.235712, 25.0)
        val (zone, isN) = CoordinateEngine.autoUtmZone(cairo.lonDeg, cairo.latDeg)
        assertEquals(36, zone)
        assertTrue(isN)

        val utmParams = CoordinateEngine.utmParams(zone, isN)
        val utm = CoordinateEngine.geodeticToTm(cairo, utmParams)
        val backUtm = CoordinateEngine.tmToGeodetic(utm, utmParams)
        assertEquals(cairo.latDeg, backUtm.latDeg, 1e-7)
        assertEquals(cairo.lonDeg, backUtm.lonDeg, 1e-7)

        // Egyptian Red Belt (Helmert 1906 / Old Egyptian 1907)
        val redBelt = EgyptianAtmZones.RED_BELT
        val atm = CoordinateEngine.geodeticToTm(cairo, redBelt)
        // Cairo in Red Belt is near E=637km, N=815km
        assertTrue(atm.easting in 620000.0..660000.0)
        assertTrue(atm.northing in 800000.0..830000.0)
        val backAtm = CoordinateEngine.tmToGeodetic(atm, redBelt)
        assertEquals(cairo.latDeg, backAtm.latDeg, 1e-5)
        assertEquals(cairo.lonDeg, backAtm.lonDeg, 1e-5)

        // MGRS Round-trip within 2m
        val mgrs = CoordinateEngine.geodeticToMgrs(cairo.latDeg, cairo.lonDeg)
        assertTrue(mgrs.startsWith("36R"))
        val backMgrs = CoordinateEngine.mgrsToGeodetic(mgrs)
        assertNotNull(backMgrs)
        assertEquals(cairo.latDeg, backMgrs!!.latDeg, 1e-4)
        assertEquals(cairo.lonDeg, backMgrs.lonDeg, 1e-4)

        // DMS conversion
        val dms = CoordinateEngine.ddToDms(30.505)
        assertEquals(30, dms.degrees)
        assertEquals(30, dms.minutes)
        assertEquals(18.0, dms.seconds, 1e-3)
    }

    @Test
    fun cad_dxfParseExportAndDwgInspector() {
        val pts = listOf(
            SurveyPointEntity(projectId = 1, pointNumber = "1", code = "BOUND", northing = 0.0, easting = 0.0, elevation = 10.0),
            SurveyPointEntity(projectId = 1, pointNumber = "2", code = "BOUND", northing = 0.0, easting = 100.0, elevation = 10.5),
            SurveyPointEntity(projectId = 1, pointNumber = "3", code = "BOUND", northing = 50.0, easting = 100.0, elevation = 11.0),
            SurveyPointEntity(projectId = 1, pointNumber = "4", code = "BOUND", northing = 50.0, easting = 0.0, elevation = 10.2)
        )
        val poly = CadEntity.PolylineEntity(
            id = "P1", layer = "PARCEL", colorIndex = 3,
            vertices = pts.map { Vec2D(it.easting, it.northing, it.elevation) },
            isClosed = true
        )
        val dxfText = DxfEngine.exportDxf(pts, listOf(poly))
        val doc = DxfEngine.parseDxf(dxfText)
        assertTrue(doc.layers.containsKey("PARCEL"))
        assertTrue(doc.layers.containsKey("BOUND"))
        assertTrue(doc.entities.any { it is CadEntity.PolylineEntity && it.isClosed })
        assertEquals(5000.0, DxfEngine.polygonArea(poly.vertices), 1e-3)
        assertEquals(300.0, DxfEngine.polylineLength(poly.vertices, closed = true), 1e-3)

        val dwg2018 = DxfEngine.inspectDwgHeader("AC1032\u0000\u0000\u0000\u0000".toByteArray())
        assertTrue(dwg2018.isValidDwg)
        assertEquals("AC1032", dwg2018.versionCode)
    }

    @Test
    fun surveyMath_traverseObsSetOutBmAndCalculator() {
        // Closed square traverse with tiny misclosure
        val trav = SurveyMathEngine.computeClosedTraverse(
            startN = 1000.0, startE = 1000.0, initialBackAzimuthDeg = 180.0,
            legs = listOf(
                TraverseLegInput("A", 90.0, 100.0),
                TraverseLegInput("B", 90.0, 100.0),
                TraverseLegInput("C", 90.0, 100.0),
                TraverseLegInput("D", 90.01, 100.02)
            )
        )
        assertTrue(trav.totalMisclosure > 0.0)
        assertTrue(trav.angularMisclosureArcSec > 0.0)
        assertEquals(4, trav.stations.size)

        // Benchmark outlier rejection
        val bmRes = SurveyMathEngine.analyzeBenchmark(
            "BM1", 1000.0, 2000.0, 25.0,
            observations = listOf(
                BenchmarkObservationInput(1, 1000.001, 2000.001, 25.001, 1.0),
                BenchmarkObservationInput(2, 1000.002, 2000.000, 25.002, 1.0),
                BenchmarkObservationInput(3, 1000.000, 2000.002, 25.000, 1.0),
                BenchmarkObservationInput(4, 1000.150, 2000.000, 25.000, 1.0) // 150mm outlier!
            ),
            toleranceMm = 15.0
        )
        assertFalse(bmRes.isAcceptable)
        assertTrue(bmRes.outlierIndices.contains(3))

        // Dual-face OBS
        val avg = SurveyMathEngine.averageFaceLeftRight(FaceObservationPair(45.0, 90.0, 100.0, 225.001, 270.001, 100.002))
        assertEquals(100.001, avg.meanSd, 1e-6)

        // Calculator
        val calcVal = CalculatorEngine.evaluate("sin(30) + sqrt(16) * 2", CalcAngleMode.DEG)
        assertEquals(8.5, calcVal, 1e-9)
    }
}
