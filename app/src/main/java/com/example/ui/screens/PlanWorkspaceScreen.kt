package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.firebase.PlanDraftEntryInput
import com.example.data.model.ALL_SUBJECTS_FILTER
import com.example.data.model.ExportFileFormat
import com.example.data.model.MonthlyPlan
import com.example.data.model.PatrakFilterHelper
import com.example.data.model.PlanEntry
import com.example.data.model.UserProfile
import com.example.ui.viewmodel.UiState

private enum class WorkspaceSubView(val label: String) {
  TABLE("१० स्तंभी तक्ता"),
  UNIT_EDITOR("घटकवार संपादन"),
  QUALITY("गुणवत्ता अहवाल"),
}

private data class CellEditRequest(
  val entry: PlanEntry,
  val fieldKey: String,
  val label: String,
  val value: String,
)

@Composable
fun PlanWorkspaceScreen(
  plan: MonthlyPlan?,
  profile: UserProfile?,
  entriesState: UiState<List<PlanEntry>>,
  isBusy: Boolean,
  isOnline: Boolean,
  refiningEntryId: String?,
  unitRefineError: String?,
  onGoToCreate: () -> Unit,
  onGoToSaved: () -> Unit,
  onClearUnitRefineError: () -> Unit,
  onUpdatePlanHeader: (
    title: String,
    monthIndex: Int,
    monthName: String,
    academicYear: String,
    standard: String,
    subjectsList: List<String>,
    combinedMode: Boolean,
    schoolName: String,
    kendra: String,
    taluka: String,
    district: String,
    workingDays: Int,
    notes: String,
    onDone: () -> Unit,
  ) -> Unit,
  onInlineCellUpdate: (entryId: String, fieldKey: String, value: String, onDone: () -> Unit) -> Unit,
  onSaveEntry: (entryId: String?, input: PlanDraftEntryInput, existing: List<PlanEntry>, onDone: () -> Unit) -> Unit,
  onToggleEntryCompleted: (entryId: String, completed: Boolean, existing: List<PlanEntry>) -> Unit,
  onRefineUnitWithAi: (entry: PlanEntry, existing: List<PlanEntry>, instruction: String, onSuccess: () -> Unit) -> Unit,
  onDeleteEntry: (entryId: String, existing: List<PlanEntry>) -> Unit,
  onImportCsvRows: (uri: Uri, existing: List<PlanEntry>) -> Unit,
  onExportFormat: (entries: List<PlanEntry>, format: ExportFileFormat, selectedSubjectFilter: String) -> Unit,
  onCopyToClipboard: (entries: List<PlanEntry>, selectedSubjectFilter: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (plan == null) {
    Box(modifier = modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
      Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.widthIn(max = 500.dp).fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(24.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Icon(Icons.Rounded.TableChart, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
          Text("सध्या कोणतेही नियोजन उघडलेले नाही", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
          Text("नवीन १० स्तंभी मासिक नियोजन तयार करा किंवा जतन केलेल्या नियोजनांमधून पत्रक उघडा.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = onGoToCreate, modifier = Modifier.height(48.dp)) { Text("नियोजन निर्मिती") }
            OutlinedButton(onClick = onGoToSaved, modifier = Modifier.height(48.dp)) { Text("जतन नियोजने") }
          }
        }
      }
    }
    return
  }

  val allEntries = (entriesState as? UiState.Success)?.data.orEmpty()
  var selectedSubView by remember { mutableStateOf(WorkspaceSubView.TABLE) }
  var selectedSubjectFilter by remember(plan.id) { mutableStateOf(ALL_SUBJECTS_FILTER) }
  var cellEditReq by remember { mutableStateOf<CellEditRequest?>(null) }
  var editingEntryDialog by remember { mutableStateOf<PlanEntry?>(null) }
  var refineTargetEntry by remember { mutableStateOf<PlanEntry?>(null) }
  var showAddEntryDialog by remember { mutableStateOf(false) }
  var showEditHeaderDialog by remember { mutableStateOf(false) }

  val csvPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) onImportCsvRows(uri, allEntries)
  }

  val planSubjects = remember(plan, allEntries) {
    (plan.effectiveSubjects + allEntries.map { it.subjectName }.filter { it.isNotBlank() }).distinct()
  }
  val filteredEntries = remember(allEntries, selectedSubjectFilter, planSubjects) {
    PatrakFilterHelper.filterEntriesBySubject(
      entries = allEntries,
      selectedSubjectFilter = selectedSubjectFilter,
      fallbackSubject = planSubjects.firstOrNull().orEmpty(),
    )
  }
  val canDeleteRow = allEntries.size > 1

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 980.dp),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // Plan Academic Header Card
      item {
        Card(
          shape = MaterialTheme.shapes.medium,
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                  Text("${plan.monthName} • ${plan.academicYear}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                  Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = CircleShape) {
                    Text(
                      text = "${plan.statusEnum.marathiLabel} (${plan.completedEntries}/${plan.totalEntries})",
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSecondaryContainer,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                  }
                }
                Text("${plan.standard}  |  विषय: ${plan.subject}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
              }
              IconButton(onClick = { showEditHeaderDialog = true }, modifier = Modifier.testTag("edit_header_button")) {
                Icon(Icons.Rounded.Edit, contentDescription = "पत्रक तपशील बदला")
              }
            }
            val school = plan.schoolName.ifBlank { profile?.schoolName.orEmpty() }.ifBlank { "—" }
            val kendra = plan.kendra.ifBlank { profile?.kendra.orEmpty() }.ifBlank { "—" }
            val place = listOf(plan.taluka, plan.district).filter { it.isNotBlank() }.joinToString(", ")
              .ifBlank { profile?.talukaDistrict.orEmpty() }.ifBlank { "—" }
            Text("शाळा: $school  |  केंद्र: $kendra  |  तालुका/जिल्हा: $place  |  कामाचे दिवस: ${plan.workingDays}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (plan.workingDaysInfo.isNotBlank()) {
              Text(plan.workingDaysInfo, style = MaterialTheme.typography.bodySmall)
            }

            if (selectedSubjectFilter != ALL_SUBJECTS_FILTER) {
              Text(
                text = "निर्यात फिल्टर सक्रिय: फक्त '$selectedSubjectFilter' विषयाचे ${filteredEntries.size} घटक PDF/Word/CSV/कॉपीमध्ये येतील.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }

            // Export Actions Row (PDF, CSV, Word .doc, Copy, CSV Import)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Button(
                onClick = { onExportFormat(filteredEntries, ExportFileFormat.PDF, selectedSubjectFilter) },
                enabled = !isBusy,
                modifier = Modifier.height(48.dp).testTag("export_pdf_button"),
              ) {
                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("PDF (A4)", style = MaterialTheme.typography.labelMedium)
              }
              OutlinedButton(
                onClick = { onExportFormat(filteredEntries, ExportFileFormat.DOC, selectedSubjectFilter) },
                enabled = !isBusy,
                modifier = Modifier.height(48.dp).testTag("export_doc_button"),
              ) {
                Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Word (.doc)", style = MaterialTheme.typography.labelMedium)
              }
              OutlinedButton(
                onClick = { onExportFormat(filteredEntries, ExportFileFormat.CSV, selectedSubjectFilter) },
                enabled = !isBusy,
                modifier = Modifier.height(48.dp).testTag("export_csv_button"),
              ) {
                Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("CSV", style = MaterialTheme.typography.labelMedium)
              }
              OutlinedButton(
                onClick = { onCopyToClipboard(filteredEntries, selectedSubjectFilter) },
                enabled = !isBusy,
                modifier = Modifier.height(48.dp).testTag("copy_plan_button"),
              ) {
                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("कॉपी", style = MaterialTheme.typography.labelMedium)
              }
              OutlinedButton(
                onClick = { csvPicker.launch(arrayOf("text/csv", "text/plain", "application/json", "*/*")) },
                enabled = !isBusy,
                modifier = Modifier.height(48.dp).testTag("import_csv_rows_button"),
              ) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("फाइल ओळी जोडा", style = MaterialTheme.typography.labelMedium)
              }
            }
          }
        }
      }

      // 3 Workspace View Tabs
      item {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          WorkspaceSubView.entries.forEachIndexed { idx, view ->
            SegmentedButton(
              selected = selectedSubView == view,
              onClick = { selectedSubView = view },
              shape = SegmentedButtonDefaults.itemShape(index = idx, count = WorkspaceSubView.entries.size),
            ) {
              Text(view.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
          }
        }
      }

      // Subject Filter for Combined Plans
      if ((plan.combinedMode || planSubjects.size > 1) && selectedSubView != WorkspaceSubView.QUALITY) {
        item {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            (listOf(ALL_SUBJECTS_FILTER) + planSubjects).forEach { subj ->
              FilterChip(
                selected = selectedSubjectFilter == subj,
                onClick = { selectedSubjectFilter = subj },
                label = { Text(subj) },
              )
            }
          }
        }
      }

      when (entriesState) {
        is UiState.Loading -> item {
          Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
          }
        }
        is UiState.Error -> item {
          Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.small) {
            Text(entriesState.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(14.dp))
          }
        }
        is UiState.Success -> {
          when (selectedSubView) {
            WorkspaceSubView.TABLE -> item {
              TenColumnRegisterTable(
                entries = filteredEntries,
                canDeleteRow = canDeleteRow,
                onTapCell = { entry, fieldKey, label, currentVal ->
                  cellEditReq = CellEditRequest(entry, fieldKey, label, currentVal)
                },
                onAddRow = { showAddEntryDialog = true },
                onDeleteRow = { entry -> onDeleteEntry(entry.id, allEntries) },
              )
            }

            WorkspaceSubView.UNIT_EDITOR -> {
              item {
                Button(
                  onClick = { showAddEntryDialog = true },
                  modifier = Modifier.fillMaxWidth().height(48.dp).testTag("unit_editor_add_button"),
                ) {
                  Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("नवीन घटक / ओळ जोडा")
                }
              }
              itemsIndexed(filteredEntries, key = { _, e -> e.id }) { idx, entry ->
                UnitDetailCard(
                  index = idx,
                  entry = entry,
                  canDeleteRow = canDeleteRow,
                  isRefining = refiningEntryId == entry.id,
                  onEdit = { editingEntryDialog = entry },
                  onDelete = { onDeleteEntry(entry.id, allEntries) },
                  onToggleCompleted = { nextVal ->
                    onToggleEntryCompleted(entry.id, nextVal, allEntries)
                  },
                  onRefineWithAi = {
                    onClearUnitRefineError()
                    refineTargetEntry = entry
                  },
                )
              }
            }

            WorkspaceSubView.QUALITY -> item {
              QualityAndSourcesReportView(plan = plan)
            }
          }
        }
      }
    }
  }

  cellEditReq?.let { req ->
    InlineCellEditDialog(
      title = req.label,
      initialValue = req.value,
      isBusy = isBusy,
      onDismiss = { cellEditReq = null },
      onSave = { updated ->
        onInlineCellUpdate(req.entry.id, req.fieldKey, updated) {
          cellEditReq = null
        }
      },
    )
  }

  refineTargetEntry?.let { entry ->
    RefineUnitDialog(
      entry = entry,
      isBusy = refiningEntryId == entry.id,
      errorMessage = unitRefineError,
      onDismiss = {
        onClearUnitRefineError()
        refineTargetEntry = null
      },
      onRefine = { instruction ->
        if (!isOnline) {
          onRefineUnitWithAi(entry, allEntries, instruction) { refineTargetEntry = null }
        } else {
          onRefineUnitWithAi(entry, allEntries, instruction) {
            refineTargetEntry = null
          }
        }
      },
    )
  }

  if (showAddEntryDialog || editingEntryDialog != null) {
    CreateOrEditEntryDialog(
      existingEntry = editingEntryDialog,
      defaultSubject = if (selectedSubjectFilter != ALL_SUBJECTS_FILTER) selectedSubjectFilter else planSubjects.firstOrNull().orEmpty(),
      availableSubjects = planSubjects,
      isBusy = isBusy,
      onDismiss = {
        showAddEntryDialog = false
        editingEntryDialog = null
      },
      onConfirm = { input ->
        onSaveEntry(editingEntryDialog?.id, input, allEntries) {
          showAddEntryDialog = false
          editingEntryDialog = null
        }
      },
    )
  }

  if (showEditHeaderDialog) {
    EditPlanHeaderDialog(
      plan = plan,
      isBusy = isBusy,
      onDismiss = { showEditHeaderDialog = false },
      onConfirm = { title, mIdx, mName, year, std, subjects, combined, school, kendra, taluka, dist, days, notes ->
        onUpdatePlanHeader(title, mIdx, mName, year, std, subjects, combined, school, kendra, taluka, dist, days, notes) {
          showEditHeaderDialog = false
        }
      },
    )
  }
}
