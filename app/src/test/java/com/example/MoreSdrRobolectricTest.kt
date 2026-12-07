package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.MoreSdrDatabase
import com.example.data.db.ProjectEntity
import com.example.data.db.SurveyPointEntity
import com.example.data.repo.SurveyRepository
import com.example.engine.DelimitedImportConfig
import com.example.engine.PointFileEngine
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MoreSdrRobolectricTest {

    private lateinit var db: MoreSdrDatabase
    private lateinit var repo: SurveyRepository
    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MoreSdrDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = SurveyRepository(db)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun database_projectIsolationAndBackupRestore() = runBlocking {
        val p1 = repo.createProject(ProjectEntity(name = "Canal Project", projectNumber = "C-101"))
        val p2 = repo.createProject(ProjectEntity(name = "Port Project", projectNumber = "P-202"))

        repo.addPoint(SurveyPointEntity(projectId = p1, pointNumber = "1", northing = 100.0, easting = 200.0, elevation = 5.0))
        repo.addPoint(SurveyPointEntity(projectId = p2, pointNumber = "9", northing = 900.0, easting = 800.0, elevation = 15.0))

        val p1Points = repo.getPointsOnce(p1)
        val p2Points = repo.getPointsOnce(p2)
        assertEquals(1, p1Points.size)
        assertEquals("1", p1Points.first().pointNumber)
        assertEquals(1, p2Points.size)
        assertEquals("9", p2Points.first().pointNumber)

        val backupJson = repo.exportProjectBackupJson(p1)
        assertTrue(backupJson.contains("Canal Project"))

        val restoredId = repo.importProjectBackupJson(backupJson)
        val restoredPts = repo.getPointsOnce(restoredId)
        assertEquals(1, restoredPts.size)
        assertEquals(100.0, restoredPts.first().northing, 1e-6)
    }

    @Test
    fun pointFiles_xlsxAndCsvRoundTrip() {
        val points = listOf(
            SurveyPointEntity(projectId = 1, pointNumber = "10", code = "BM", northing = 3325200.123, easting = 329900.456, elevation = 25.789, description = "Bench")
        )
        val baos = ByteArrayOutputStream()
        PointFileEngine.exportXlsx(points, baos)
        val parsedXlsx = PointFileEngine.parseXlsx(ByteArrayInputStream(baos.toByteArray()), projectId = 1L)
        assertEquals(1, parsedXlsx.points.size)
        assertEquals("10", parsedXlsx.points.first().pointNumber)
        assertEquals(3325200.123, parsedXlsx.points.first().northing, 1e-3)

        val csv = PointFileEngine.exportDelimited(points, delimiter = ';', decimalSeparator = ',', precision = 3)
        val parsedCsv = PointFileEngine.parseDelimited(csv, DelimitedImportConfig(delimiter = ';', decimalSeparator = ','), projectId = 1L, sourceName = "CSV")
        assertEquals(1, parsedCsv.points.size)
        assertEquals(329900.456, parsedCsv.points.first().easting, 1e-3)
    }

    @Test
    fun appMetadata_stringResourcesMatchMoreSdr() {
        val appName = context.getString(R.string.app_name)
        assertEquals("MoreSDR", appName)
    }
}
