package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.db.ProjectEntity
import com.example.ui.i18n.LocalStrings
import com.example.ui.theme.SurveyGreen
import com.example.ui.viewmodel.MainViewModel

@Composable
fun ProjectManagerScreen(
    vm: MainViewModel,
    activeProjectId: Long,
    onBack: () -> Unit
) {
    val s = LocalStrings.current
    val context = LocalContext.current
    val projects by vm.projects.collectAsState()

    var showEditorFor by remember { mutableStateOf<ProjectEntity?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<ProjectEntity?>(null) }
    var duplicateCandidate by remember { mutableStateOf<ProjectEntity?>(null) }
    var duplicateName by remember { mutableStateOf("") }
    var showArchived by remember { mutableStateOf(false) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        uri?.let { vm.exportActiveProjectBackup(context, it) }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            val text = context.contentResolver.openInputStream(it)?.bufferedReader()?.readText()
            if (!text.isNullOrBlank()) vm.restoreProjectBackup(text)
        }
    }

    Scaffold(
        topBar = {
            MoreSdrTopBar(
                title = s.toolProjects,
                subtitle = if (s.isArabic) "كل مشروع معزول بقاعدة بيانات مستقلة" else "Isolated database workspace per project",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { importBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }) {
                        Icon(Icons.Default.Restore, contentDescription = "Restore Backup")
                    }
                    IconButton(onClick = {
                        val name = projects.firstOrNull { it.id == activeProjectId }?.name ?: "project"
                        exportBackupLauncher.launch("${name.replace(" ", "_")}_backup.moresdr.json")
                    }) {
                        Icon(Icons.Default.Backup, contentDescription = "Backup Project")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    isCreatingNew = true
                    showEditorFor = ProjectEntity(name = "")
                },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(if (s.isArabic) "مشروع جديد" else "New Project") },
                modifier = Modifier.testTag("new_project_fab")
            )
        }
    ) { innerPadding ->
        val filtered = projects.filter { showArchived || !it.isArchived }
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = showArchived,
                        onClick = { showArchived = !showArchived },
                        label = { Text(if (s.isArabic) "عرض المؤرشف" else "Show Archived") },
                        leadingIcon = { Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    Text(
                        text = "${filtered.size} ${if (s.isArabic) "مشروع" else "projects"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(filtered, key = { it.id }) { project ->
                val isActive = project.id == activeProjectId
                Card(
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        if (isActive) 2.dp else 1.dp,
                        if (isActive) SurveyGreen else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    ),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isActive) SurveyGreen.copy(alpha = 0.06f) else MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("project_card_${project.id}")
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(project.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "${project.projectNumber.ifBlank { "-" }} • ${project.coordinateSystem} (${project.zone}) • ${project.units}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isActive) {
                                AssistChip(
                                    onClick = {},
                                    label = { Text(if (s.isArabic) "نشط" else "Active") },
                                    leadingIcon = { Icon(Icons.Default.CheckCircle, contentDescription = null, tint = SurveyGreen, modifier = Modifier.size(16.dp)) }
                                )
                            } else {
                                Button(
                                    onClick = { vm.switchProject(project.id) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text(if (s.isArabic) "فتح" else "Open")
                                }
                            }
                        }

                        if (project.client.isNotBlank() || project.location.isNotBlank()) {
                            Text(
                                text = listOfNotNull(
                                    project.client.takeIf { it.isNotBlank() }?.let { "Client: $it" },
                                    project.location.takeIf { it.isNotBlank() }?.let { "Loc: $it" }
                                ).joinToString(" | "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            TextButton(onClick = {
                                isCreatingNew = false
                                showEditorFor = project
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (s.isArabic) "تعديل" else "Edit")
                            }
                            TextButton(onClick = {
                                duplicateCandidate = project
                                duplicateName = "${project.name} Copy"
                            }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (s.isArabic) "نسخ" else "Copy")
                            }
                            TextButton(onClick = { vm.archiveProject(project.id, !project.isArchived) }) {
                                Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (project.isArchived) (if (s.isArabic) "فك" else "Unarchive") else (if (s.isArabic) "أرشفة" else "Archive"))
                            }
                            if (!isActive) {
                                TextButton(onClick = { vm.copyPointsFromProject(project.id) }) {
                                    Text(if (s.isArabic) "استيراد نقاط" else "Pull Pts")
                                }
                            }
                            IconButton(onClick = { deleteCandidate = project }) {
                                Icon(Icons.Default.Delete, contentDescription = s.delete, tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    // Create / Edit Project Dialog
    showEditorFor?.let { editing ->
        ProjectEditorDialog(
            initial = editing,
            isNew = isCreatingNew,
            onDismiss = { showEditorFor = null },
            onSave = { updated ->
                if (isCreatingNew) vm.createProject(updated) else vm.updateProject(updated)
                showEditorFor = null
            }
        )
    }

    // Duplicate Dialog
    duplicateCandidate?.let { src ->
        AlertDialog(
            onDismissRequest = { duplicateCandidate = null },
            title = { Text(if (s.isArabic) "نسخ المشروع" else "Duplicate Project") },
            text = {
                OutlinedTextField(
                    value = duplicateName,
                    onValueChange = { duplicateName = it },
                    label = { Text(if (s.isArabic) "اسم المشروع الجديد" else "New Project Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (duplicateName.isNotBlank()) vm.duplicateProject(src.id, duplicateName.trim())
                    duplicateCandidate = null
                }) { Text(s.save) }
            },
            dismissButton = { TextButton(onClick = { duplicateCandidate = null }) { Text(s.cancel) } }
        )
    }

    // Delete Confirmation Dialog
    deleteCandidate?.let { victim ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text(if (s.isArabic) "تأكيد الحذف" else "Confirm Project Deletion") },
            text = {
                Text(
                    if (s.isArabic) "هل أنت متأكد من حذف '${victim.name}' وجميع نقاطه وأرصاده؟ لا يمكن التراجع."
                    else "Delete '${victim.name}' and all its points, observations, and benchmarks? This cannot be undone."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.deleteProject(victim.id)
                        deleteCandidate = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text(s.delete) }
            },
            dismissButton = { TextButton(onClick = { deleteCandidate = null }) { Text(s.cancel) } }
        )
    }
}

@Composable
private fun ProjectEditorDialog(
    initial: ProjectEntity,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onSave: (ProjectEntity) -> Unit
) {
    val s = LocalStrings.current
    var name by remember { mutableStateOf(initial.name) }
    var number by remember { mutableStateOf(initial.projectNumber) }
    var client by remember { mutableStateOf(initial.client) }
    var consultant by remember { mutableStateOf(initial.consultant) }
    var contractor by remember { mutableStateOf(initial.contractor) }
    var location by remember { mutableStateOf(initial.location) }
    var coordSys by remember { mutableStateOf(initial.coordinateSystem) }
    var datum by remember { mutableStateOf(initial.datum) }
    var projection by remember { mutableStateOf(initial.projection) }
    var zone by remember { mutableStateOf(initial.zone) }
    var units by remember { mutableStateOf(initial.units) }
    var sf by remember { mutableStateOf(initial.scaleFactor.toString()) }
    var notes by remember { mutableStateOf(initial.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) (if (s.isArabic) "إنشاء مشروع" else "Create Project") else (if (s.isArabic) "تعديل المشروع" else "Edit Project")) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Project Name *") }, singleLine = true, modifier = Modifier.testTag("project_name_input"))
                OutlinedTextField(value = number, onValueChange = { number = it }, label = { Text("Project Number") }, singleLine = true)
                OutlinedTextField(value = client, onValueChange = { client = it }, label = { Text("Client") }, singleLine = true)
                OutlinedTextField(value = consultant, onValueChange = { consultant = it }, label = { Text("Consultant") }, singleLine = true)
                OutlinedTextField(value = contractor, onValueChange = { contractor = it }, label = { Text("Contractor") }, singleLine = true)
                OutlinedTextField(value = location, onValueChange = { location = it }, label = { Text("Project Location") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = coordSys, onValueChange = { coordSys = it }, label = { Text("Coord Sys") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = datum, onValueChange = { datum = it }, label = { Text("Datum") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = projection, onValueChange = { projection = it }, label = { Text("Projection") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = zone, onValueChange = { zone = it }, label = { Text("Zone") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = units, onValueChange = { units = it }, label = { Text("Units") }, singleLine = true, modifier = Modifier.weight(1f))
                    NumericField(value = sf, onValueChange = { sf = it }, label = "Scale Factor", modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, maxLines = 3)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onSave(
                            initial.copy(
                                name = name.trim(),
                                projectNumber = number.trim(),
                                client = client.trim(),
                                consultant = consultant.trim(),
                                contractor = contractor.trim(),
                                location = location.trim(),
                                coordinateSystem = coordSys.trim().ifBlank { "UTM" },
                                datum = datum.trim().ifBlank { "WGS84" },
                                projection = projection.trim().ifBlank { "Transverse Mercator" },
                                zone = zone.trim().ifBlank { "36N" },
                                units = units.trim().ifBlank { "Meters" },
                                scaleFactor = sf.toDoubleOrNull() ?: 1.0,
                                notes = notes.trim()
                            )
                        )
                    }
                },
                modifier = Modifier.testTag("save_project_button")
            ) { Text(s.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(s.cancel) } }
    )
}
