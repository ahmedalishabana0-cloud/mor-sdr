package com.example.data.repo

import com.example.data.db.BenchmarkDao
import com.example.data.db.BenchmarkEntity
import com.example.data.db.FileHistoryDao
import com.example.data.db.FileHistoryEntity
import com.example.data.db.MoreSdrDatabase
import com.example.data.db.ObservationDao
import com.example.data.db.ObservationEntity
import com.example.data.db.PointDao
import com.example.data.db.ProjectDao
import com.example.data.db.ProjectEntity
import com.example.data.db.SurveyPointEntity
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SurveyRepository(private val db: MoreSdrDatabase) {
    private val projectDao: ProjectDao = db.projectDao()
    private val pointDao: PointDao = db.pointDao()
    private val observationDao: ObservationDao = db.observationDao()
    private val benchmarkDao: BenchmarkDao = db.benchmarkDao()
    private val historyDao: FileHistoryDao = db.fileHistoryDao()

    val allProjects: Flow<List<ProjectEntity>> = projectDao.observeAllProjects()

    fun observeProject(id: Long): Flow<ProjectEntity?> = projectDao.observeProject(id)
    fun observePoints(projectId: Long): Flow<List<SurveyPointEntity>> = pointDao.observePointsForProject(projectId)
    fun observePointCount(projectId: Long): Flow<Int> = pointDao.observePointCount(projectId)
    fun observeObservations(projectId: Long): Flow<List<ObservationEntity>> = observationDao.observeObservations(projectId)
    fun observeBenchmarks(projectId: Long): Flow<List<BenchmarkEntity>> = benchmarkDao.observeBenchmarks(projectId)
    fun observeHistory(projectId: Long): Flow<List<FileHistoryEntity>> = historyDao.observeHistory(projectId)

    suspend fun ensureDefaultProject(): Long {
        val existing = projectDao.getAllProjectsOnce()
        if (existing.isNotEmpty()) return existing.first().id
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return projectDao.insertProject(
            ProjectEntity(
                name = "Default Field Project",
                projectNumber = "PRJ-001",
                client = "General Survey",
                location = "Egypt",
                coordinateSystem = "UTM",
                datum = "WGS84",
                projection = "Transverse Mercator",
                zone = "36N",
                units = "Meters",
                scaleFactor = 1.0,
                creationDate = today,
                notes = "Initial workspace project"
            )
        )
    }

    suspend fun createProject(project: ProjectEntity): Long {
        val date = project.creationDate.ifBlank {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        }
        return projectDao.insertProject(project.copy(creationDate = date, updatedAt = System.currentTimeMillis()))
    }

    suspend fun updateProject(project: ProjectEntity) {
        projectDao.updateProject(project.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun duplicateProject(sourceId: Long, newName: String): Long {
        val src = projectDao.getProjectById(sourceId) ?: throw IllegalArgumentException("Project not found")
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val newId = projectDao.insertProject(
            src.copy(
                id = 0,
                name = newName,
                creationDate = today,
                isArchived = false,
                updatedAt = System.currentTimeMillis()
            )
        )
        val pts = pointDao.getPointsForProjectOnce(sourceId)
        if (pts.isNotEmpty()) {
            pointDao.insertPoints(pts.map { it.copy(id = 0, projectId = newId) })
        }
        return newId
    }

    suspend fun archiveProject(id: Long, archived: Boolean) = projectDao.setArchived(id, archived)

    suspend fun deleteProject(id: Long) = projectDao.deleteProjectById(id)

    suspend fun getPointsOnce(projectId: Long): List<SurveyPointEntity> = pointDao.getPointsForProjectOnce(projectId)

    suspend fun addPoint(point: SurveyPointEntity): Long {
        val id = pointDao.insertPoint(point)
        touchProject(point.projectId)
        return id
    }

    suspend fun addPoints(points: List<SurveyPointEntity>) {
        if (points.isEmpty()) return
        pointDao.insertPoints(points)
        touchProject(points.first().projectId)
    }

    suspend fun updatePoint(point: SurveyPointEntity) {
        pointDao.updatePoint(point)
        touchProject(point.projectId)
    }

    suspend fun deletePoint(point: SurveyPointEntity) {
        pointDao.deletePoint(point)
        touchProject(point.projectId)
    }

    suspend fun deletePointsByIds(projectId: Long, ids: List<Long>) {
        if (ids.isEmpty()) return
        pointDao.deletePointsByIds(ids)
        touchProject(projectId)
    }

    suspend fun copyPointsBetweenProjects(fromProjectId: Long, toProjectId: Long): Int {
        if (fromProjectId == toProjectId) return 0
        val sourcePoints = pointDao.getPointsForProjectOnce(fromProjectId)
        if (sourcePoints.isEmpty()) return 0
        pointDao.insertPoints(sourcePoints.map { it.copy(id = 0, projectId = toProjectId, source = "Project #$fromProjectId") })
        touchProject(toProjectId)
        return sourcePoints.size
    }

    suspend fun addObservation(obs: ObservationEntity): Long {
        val id = observationDao.insertObservation(obs)
        touchProject(obs.projectId)
        return id
    }

    suspend fun deleteObservation(id: Long) = observationDao.deleteById(id)

    suspend fun addBenchmark(bm: BenchmarkEntity): Long {
        val id = benchmarkDao.insertBenchmark(bm)
        touchProject(bm.projectId)
        return id
    }

    suspend fun deleteBenchmark(id: Long) = benchmarkDao.deleteById(id)

    suspend fun logFileHistory(entry: FileHistoryEntity) = historyDao.insertHistory(entry)

    private suspend fun touchProject(projectId: Long) {
        val p = projectDao.getProjectById(projectId) ?: return
        projectDao.updateProject(p.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun exportProjectBackupJson(projectId: Long): String {
        val project = projectDao.getProjectById(projectId)
            ?: throw IllegalArgumentException("Project $projectId not found")
        val points = pointDao.getPointsForProjectOnce(projectId)
        val observations = observationDao.getObservationsOnce(projectId)
        val benchmarks = benchmarkDao.getBenchmarksOnce(projectId)

        val root = JSONObject().apply {
            put("backupVersion", 1)
            put("app", "MoreSDR")
            put("exportedAt", System.currentTimeMillis())
            put("project", JSONObject().apply {
                put("name", project.name)
                put("projectNumber", project.projectNumber)
                put("client", project.client)
                put("consultant", project.consultant)
                put("contractor", project.contractor)
                put("location", project.location)
                put("coordinateSystem", project.coordinateSystem)
                put("datum", project.datum)
                put("projection", project.projection)
                put("zone", project.zone)
                put("units", project.units)
                put("scaleFactor", project.scaleFactor)
                put("creationDate", project.creationDate)
                put("notes", project.notes)
                put("isArchived", project.isArchived)
            })
            put("points", JSONArray().apply {
                points.forEach { pt ->
                    put(JSONObject().apply {
                        put("pointNumber", pt.pointNumber)
                        put("code", pt.code)
                        put("northing", pt.northing)
                        put("easting", pt.easting)
                        put("elevation", pt.elevation)
                        put("description", pt.description)
                        put("source", pt.source)
                        put("date", pt.date)
                        put("time", pt.time)
                        if (pt.accuracy != null) put("accuracy", pt.accuracy)
                    })
                }
            })
            put("observations", JSONArray().apply {
                observations.forEach { ob ->
                    put(JSONObject().apply {
                        put("stationName", ob.stationName)
                        put("backsightName", ob.backsightName)
                        put("targetName", ob.targetName)
                        put("face", ob.face)
                        put("horizontalAngleDeg", ob.horizontalAngleDeg)
                        put("verticalAngleDeg", ob.verticalAngleDeg)
                        put("slopeDistance", ob.slopeDistance)
                        put("horizontalDistance", ob.horizontalDistance)
                        put("deltaElevation", ob.deltaElevation)
                        put("instrumentHeight", ob.instrumentHeight)
                        put("prismHeight", ob.prismHeight)
                        put("prismConstantMm", ob.prismConstantMm)
                        put("computedN", ob.computedN)
                        put("computedE", ob.computedE)
                        put("computedZ", ob.computedZ)
                    })
                }
            })
            put("benchmarks", JSONArray().apply {
                benchmarks.forEach { bm ->
                    put(JSONObject().apply {
                        put("bmName", bm.bmName)
                        put("refN", bm.refN)
                        put("refE", bm.refE)
                        put("refZ", bm.refZ)
                        put("finalN", bm.finalN)
                        put("finalE", bm.finalE)
                        put("finalZ", bm.finalZ)
                        put("stdDevN", bm.stdDevN)
                        put("stdDevE", bm.stdDevE)
                        put("stdDevZ", bm.stdDevZ)
                        put("qualityStatus", bm.qualityStatus)
                        put("observationCount", bm.observationCount)
                        put("observationsJson", bm.observationsJson)
                        put("reportSummary", bm.reportSummary)
                    })
                }
            })
        }
        return root.toString(2)
    }

    suspend fun importProjectBackupJson(jsonText: String): Long {
        val root = JSONObject(jsonText)
        val pObj = root.getJSONObject("project")
        val newProjectId = projectDao.insertProject(
            ProjectEntity(
                name = pObj.optString("name", "Imported Project"),
                projectNumber = pObj.optString("projectNumber", ""),
                client = pObj.optString("client", ""),
                consultant = pObj.optString("consultant", ""),
                contractor = pObj.optString("contractor", ""),
                location = pObj.optString("location", ""),
                coordinateSystem = pObj.optString("coordinateSystem", "UTM"),
                datum = pObj.optString("datum", "WGS84"),
                projection = pObj.optString("projection", "Transverse Mercator"),
                zone = pObj.optString("zone", "36N"),
                units = pObj.optString("units", "Meters"),
                scaleFactor = pObj.optDouble("scaleFactor", 1.0),
                creationDate = pObj.optString("creationDate", ""),
                notes = pObj.optString("notes", ""),
                isArchived = pObj.optBoolean("isArchived", false),
                updatedAt = System.currentTimeMillis()
            )
        )

        val ptsArr = root.optJSONArray("points") ?: JSONArray()
        val points = buildList {
            for (i in 0 until ptsArr.length()) {
                val o = ptsArr.getJSONObject(i)
                add(
                    SurveyPointEntity(
                        projectId = newProjectId,
                        pointNumber = o.optString("pointNumber", "${i + 1}"),
                        code = o.optString("code", ""),
                        northing = o.getDouble("northing"),
                        easting = o.getDouble("easting"),
                        elevation = o.optDouble("elevation", 0.0),
                        description = o.optString("description", ""),
                        source = o.optString("source", "Backup"),
                        date = o.optString("date", ""),
                        time = o.optString("time", ""),
                        accuracy = if (o.has("accuracy") && !o.isNull("accuracy")) o.getDouble("accuracy") else null
                    )
                )
            }
        }
        if (points.isNotEmpty()) pointDao.insertPoints(points)

        val obsArr = root.optJSONArray("observations") ?: JSONArray()
        for (i in 0 until obsArr.length()) {
            val o = obsArr.getJSONObject(i)
            observationDao.insertObservation(
                ObservationEntity(
                    projectId = newProjectId,
                    stationName = o.optString("stationName", ""),
                    backsightName = o.optString("backsightName", ""),
                    targetName = o.optString("targetName", ""),
                    face = o.optString("face", "FL"),
                    horizontalAngleDeg = o.optDouble("horizontalAngleDeg", 0.0),
                    verticalAngleDeg = o.optDouble("verticalAngleDeg", 90.0),
                    slopeDistance = o.optDouble("slopeDistance", 0.0),
                    horizontalDistance = o.optDouble("horizontalDistance", 0.0),
                    deltaElevation = o.optDouble("deltaElevation", 0.0),
                    instrumentHeight = o.optDouble("instrumentHeight", 1.5),
                    prismHeight = o.optDouble("prismHeight", 1.55),
                    prismConstantMm = o.optDouble("prismConstantMm", 0.0),
                    computedN = o.optDouble("computedN", 0.0),
                    computedE = o.optDouble("computedE", 0.0),
                    computedZ = o.optDouble("computedZ", 0.0)
                )
            )
        }

        val bmArr = root.optJSONArray("benchmarks") ?: JSONArray()
        for (i in 0 until bmArr.length()) {
            val o = bmArr.getJSONObject(i)
            benchmarkDao.insertBenchmark(
                BenchmarkEntity(
                    projectId = newProjectId,
                    bmName = o.optString("bmName", "BM"),
                    refN = o.optDouble("refN", 0.0),
                    refE = o.optDouble("refE", 0.0),
                    refZ = o.optDouble("refZ", 0.0),
                    finalN = o.optDouble("finalN", 0.0),
                    finalE = o.optDouble("finalE", 0.0),
                    finalZ = o.optDouble("finalZ", 0.0),
                    stdDevN = o.optDouble("stdDevN", 0.0),
                    stdDevE = o.optDouble("stdDevE", 0.0),
                    stdDevZ = o.optDouble("stdDevZ", 0.0),
                    qualityStatus = o.optString("qualityStatus", ""),
                    observationCount = o.optInt("observationCount", 0),
                    observationsJson = o.optString("observationsJson", "[]"),
                    reportSummary = o.optString("reportSummary", "")
                )
            )
        }
        return newProjectId
    }
}
