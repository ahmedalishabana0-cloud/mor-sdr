package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.MoreSdrApplication
import com.example.data.db.BenchmarkEntity
import com.example.data.db.FileHistoryEntity
import com.example.data.db.ObservationEntity
import com.example.data.db.ProjectEntity
import com.example.data.db.SurveyPointEntity
import com.example.data.prefs.AppSettings
import com.example.engine.BenchmarkAnalysisResult
import com.example.engine.BenchmarkObservationInput
import com.example.engine.DelimitedImportConfig
import com.example.engine.DxfDocument
import com.example.engine.DxfEngine
import com.example.engine.PointFileEngine
import com.example.engine.SdrEngine
import com.example.engine.SdrExportConfig
import com.example.engine.SdrParseResult
import com.example.engine.SurveyMathEngine
import com.example.ui.audio.SurveyAudioManager
import com.example.ui.billing.PlayBillingManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as MoreSdrApplication
    val repo = app.repository
    val prefs = app.preferences
    val audioManager = SurveyAudioManager(application)

    val billingManager = PlayBillingManager(application) { expiryMillis ->
        viewModelScope.launch { prefs.applyVerifiedPlayPurchase(expiryMillis) }
    }

    val settings: StateFlow<AppSettings> = prefs.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AppSettings()
    )

    val projects: StateFlow<List<ProjectEntity>> = repo.allProjects.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val activeProject: StateFlow<ProjectEntity?> = settings
        .flatMapLatest { s -> repo.observeProject(s.activeProjectId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activePoints: StateFlow<List<SurveyPointEntity>> = settings
        .flatMapLatest { s -> repo.observePoints(s.activeProjectId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activePointCount: StateFlow<Int> = activePoints
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val activeObservations: StateFlow<List<ObservationEntity>> = settings
        .flatMapLatest { s -> repo.observeObservations(s.activeProjectId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeBenchmarks: StateFlow<List<BenchmarkEntity>> = settings
        .flatMapLatest { s -> repo.observeBenchmarks(s.activeProjectId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeHistory: StateFlow<List<FileHistoryEntity>> = settings
        .flatMapLatest { s -> repo.observeHistory(s.activeProjectId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _gpsActive = MutableStateFlow(false)
    val gpsActive: StateFlow<Boolean> = _gpsActive.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _loadedDxf = MutableStateFlow<DxfDocument?>(null)
    val loadedDxf: StateFlow<DxfDocument?> = _loadedDxf.asStateFlow()

    private val _lastSdrImport = MutableStateFlow<SdrParseResult?>(null)
    val lastSdrImport: StateFlow<SdrParseResult?> = _lastSdrImport.asStateFlow()

    init {
        viewModelScope.launch {
            val defaultId = repo.ensureDefaultProject()
            val cur = settings.value
            if (cur.activeProjectId <= 0L) {
                prefs.setActiveProjectId(defaultId)
            }
            billingManager.startConnection()
        }
    }

    fun setGpsActive(active: Boolean) {
        _gpsActive.value = active
    }

    fun showMessage(msg: String) {
        _statusBanner.value = msg
    }

    fun clearMessage() {
        _statusBanner.value = null
    }

    fun triggerWelcomeIfNeeded() {
        val current = settings.value
        audioManager.speakFirstLaunchWelcomeIfNeeded(current.welcomePlayed) {
            viewModelScope.launch { prefs.markWelcomePlayed() }
        }
    }

    fun startTrial() {
        viewModelScope.launch {
            val started = prefs.startThreeDayTrial()
            showMessage(if (started) "3-Day Free Trial Activated!" else "Trial already used; subscribe via Google Play.")
        }
    }

    fun switchProject(projectId: Long) {
        viewModelScope.launch {
            prefs.setActiveProjectId(projectId)
            _loadedDxf.value = null
        }
    }

    fun createProject(project: ProjectEntity) {
        viewModelScope.launch {
            val id = repo.createProject(project)
            prefs.setActiveProjectId(id)
            showMessage("Project '${project.name}' created")
        }
    }

    fun updateProject(project: ProjectEntity) {
        viewModelScope.launch {
            repo.updateProject(project)
            showMessage("Project updated")
        }
    }

    fun duplicateProject(sourceId: Long, newName: String) {
        viewModelScope.launch {
            val id = repo.duplicateProject(sourceId, newName)
            prefs.setActiveProjectId(id)
            showMessage("Duplicated as '$newName'")
        }
    }

    fun archiveProject(id: Long, archived: Boolean) {
        viewModelScope.launch {
            repo.archiveProject(id, archived)
        }
    }

    fun deleteProject(id: Long) {
        viewModelScope.launch {
            repo.deleteProject(id)
            val fallback = repo.ensureDefaultProject()
            prefs.setActiveProjectId(fallback)
            showMessage("Project deleted")
        }
    }

    fun addOrUpdatePoint(point: SurveyPointEntity) {
        viewModelScope.launch {
            val pid = settings.value.activeProjectId
            val stamped = point.copy(
                projectId = pid,
                date = point.date.ifBlank { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) },
                time = point.time.ifBlank { SimpleDateFormat("HH:mm:ss", Locale.US).format(Date()) }
            )
            if (stamped.id == 0L) {
                repo.addPoint(stamped)
                audioManager.playPointSavedBeep(settings.value.soundEnabled)
            } else {
                repo.updatePoint(stamped)
            }
        }
    }

    fun deletePoints(ids: List<Long>) {
        viewModelScope.launch {
            repo.deletePointsByIds(settings.value.activeProjectId, ids)
        }
    }

    fun importPointsBatch(points: List<SurveyPointEntity>, format: String, fileName: String, summary: String = "") {
        viewModelScope.launch {
            val pid = settings.value.activeProjectId
            val stamped = points.map { it.copy(id = 0L, projectId = pid) }
            repo.addPoints(stamped)
            repo.logFileHistory(
                FileHistoryEntity(
                    projectId = pid,
                    operation = "IMPORT",
                    format = format,
                    fileName = fileName,
                    pointCount = stamped.size,
                    status = "SUCCESS",
                    details = summary
                )
            )
            audioManager.playPointSavedBeep(settings.value.soundEnabled)
            showMessage("Imported ${stamped.size} points from $fileName")
        }
    }

    fun importSdrTexts(files: List<Pair<String, String>>) {
        viewModelScope.launch {
            val pid = settings.value.activeProjectId
            var totalPts = 0
            var lastRes: SdrParseResult? = null
            files.forEach { (name, text) ->
                val res = withContext(Dispatchers.Default) {
                    SdrEngine.parseSdr(text, projectId = pid, fileName = name)
                }
                lastRes = res
                if (res.points.isNotEmpty()) {
                    repo.addPoints(res.points)
                    totalPts += res.points.size
                }
                repo.logFileHistory(
                    FileHistoryEntity(
                        projectId = pid,
                        operation = "IMPORT",
                        format = res.header.sdrVersion,
                        fileName = name,
                        pointCount = res.points.size,
                        status = if (res.warnings.isEmpty()) "SUCCESS" else "WITH_WARNINGS",
                        details = "${res.warnings.size} warnings"
                    )
                )
            }
            _lastSdrImport.value = lastRes
            audioManager.playPointSavedBeep(settings.value.soundEnabled)
            showMessage("SDR Import complete: $totalPts points from ${files.size} file(s)")
        }
    }

    fun exportSdrToUri(context: Context, uri: Uri, config: SdrExportConfig, pointsToExport: List<SurveyPointEntity>) {
        viewModelScope.launch {
            val (sdrText, roundTripOk) = withContext(Dispatchers.Default) {
                SdrEngine.exportSdr(pointsToExport, config)
            }
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { os ->
                        os.write(sdrText.toByteArray(Charsets.UTF_8))
                    }
                    true
                }.getOrDefault(false)
            }
            if (ok) {
                repo.logFileHistory(
                    FileHistoryEntity(
                        projectId = settings.value.activeProjectId,
                        operation = "EXPORT",
                        format = config.sdrVersion,
                        fileName = "${config.jobName}.sdr",
                        pointCount = pointsToExport.size,
                        status = if (roundTripOk) "VERIFIED" else "EXPORTED",
                        details = "Round-trip re-read: $roundTripOk"
                    )
                )
                showMessage("Exported ${pointsToExport.size} pts (Verified: $roundTripOk)")
            } else {
                showMessage("Failed to write SDR file")
            }
        }
    }

    fun loadDxfContent(content: String, alsoImportPoints: Boolean = false, fileName: String = "drawing.dxf") {
        viewModelScope.launch {
            val doc = withContext(Dispatchers.Default) { DxfEngine.parseDxf(content) }
            _loadedDxf.value = doc
            if (alsoImportPoints) {
                val pts = doc.extractPoints()
                if (pts.isNotEmpty()) importPointsBatch(pts, "DXF", fileName)
            }
        }
    }

    fun buildDxfFromActivePoints(): DxfDocument {
        val pts = activePoints.value
        val dxfText = DxfEngine.exportDxf(pts)
        val doc = DxfEngine.parseDxf(dxfText)
        _loadedDxf.value = doc
        return doc
    }

    fun importDelimitedText(text: String, config: DelimitedImportConfig, fileName: String) {
        viewModelScope.launch {
            val pid = settings.value.activeProjectId
            val report = withContext(Dispatchers.Default) {
                PointFileEngine.parseDelimited(text, config, pid, fileName)
            }
            if (report.points.isNotEmpty()) {
                repo.addPoints(report.points)
            }
            repo.logFileHistory(
                FileHistoryEntity(
                    projectId = pid,
                    operation = "IMPORT",
                    format = "CSV/TXT",
                    fileName = fileName,
                    pointCount = report.points.size,
                    status = if (report.skippedRows.isEmpty()) "SUCCESS" else "PARTIAL",
                    details = "${report.skippedRows.size} skipped rows"
                )
            )
            showMessage("Imported ${report.points.size} pts (${report.skippedRows.size} skipped)")
        }
    }

    fun saveObservation(obs: ObservationEntity, savePointToProject: Boolean) {
        viewModelScope.launch {
            val pid = settings.value.activeProjectId
            repo.addObservation(obs.copy(projectId = pid))
            if (savePointToProject) {
                repo.addPoint(
                    SurveyPointEntity(
                        projectId = pid,
                        pointNumber = obs.targetName,
                        code = "OBS",
                        northing = obs.computedN,
                        easting = obs.computedE,
                        elevation = obs.computedZ,
                        description = "OBS from ${obs.stationName}",
                        source = "OBS"
                    )
                )
                audioManager.playPointSavedBeep(settings.value.soundEnabled)
            }
            showMessage("Observation saved")
        }
    }

    fun saveBenchmarkAnalysis(
        bmName: String,
        refN: Double,
        refE: Double,
        refZ: Double,
        inputs: List<BenchmarkObservationInput>,
        result: BenchmarkAnalysisResult,
        savePointToProject: Boolean
    ) {
        viewModelScope.launch {
            val pid = settings.value.activeProjectId
            val obsJson = inputs.joinToString(prefix = "[", postfix = "]") {
                """{"id":${it.id},"n":${it.n},"e":${it.e},"z":${it.z},"w":${it.weight}}"""
            }
            repo.addBenchmark(
                BenchmarkEntity(
                    projectId = pid,
                    bmName = bmName,
                    refN = refN,
                    refE = refE,
                    refZ = refZ,
                    finalN = result.weightedN,
                    finalE = result.weightedE,
                    finalZ = result.weightedZ,
                    stdDevN = result.stdDevN,
                    stdDevE = result.stdDevE,
                    stdDevZ = result.stdDevZ,
                    qualityStatus = result.qualityVerdict,
                    observationCount = inputs.size,
                    observationsJson = obsJson,
                    reportSummary = result.reportText
                )
            )
            if (savePointToProject) {
                repo.addPoint(
                    SurveyPointEntity(
                        projectId = pid,
                        pointNumber = bmName,
                        code = "BM",
                        northing = result.weightedN,
                        easting = result.weightedE,
                        elevation = result.weightedZ,
                        description = result.qualityVerdict.take(40),
                        source = "BM"
                    )
                )
                audioManager.playPointSavedBeep(settings.value.soundEnabled)
            }
            showMessage("Benchmark saved")
        }
    }

    fun copyPointsFromProject(sourceProjectId: Long) {
        viewModelScope.launch {
            val count = repo.copyPointsBetweenProjects(sourceProjectId, settings.value.activeProjectId)
            showMessage("Copied $count points into active project")
        }
    }

    fun exportActiveProjectBackup(context: Context, uri: Uri) {
        viewModelScope.launch {
            val pid = settings.value.activeProjectId
            val json = repo.exportProjectBackupJson(pid)
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            }
            showMessage("Project backup exported")
        }
    }

    fun restoreProjectBackup(jsonText: String) {
        viewModelScope.launch {
            val newId = repo.importProjectBackupJson(jsonText)
            prefs.setActiveProjectId(newId)
            showMessage("Backup restored as Project #$newId")
        }
    }

    override fun onCleared() {
        super.onCleared()
        audioManager.release()
        billingManager.endConnection()
    }
}
