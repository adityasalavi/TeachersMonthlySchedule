package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ExportFileFormat
import com.example.data.model.MonthlyPlan
import com.example.data.model.PlanEntry
import com.example.data.model.UserProfile
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlanDetailScreen(
  plan: MonthlyPlan,
  profile: UserProfile?,
  entriesState: UiState<List<PlanEntry>>,
  isBusy: Boolean,
  snackbarHostState: SnackbarHostState,
  onBack: () -> Unit,
  onUpdatePlan: (
    title: String,
    monthIndex: Int,
    monthName: String,
    academicYear: String,
    standard: String,
    subject: String,
    workingDays: Int,
    notes: String,
    onDone: () -> Unit,
  ) -> Unit,
  onDeletePlan: () -> Unit,
  onSaveEntry: (
    entryId: String?,
    weekLabel: String,
    unitName: String,
    subUnit: String,
    learningOutcomes: String,
    teachingMethod: String,
    teachingAids: String,
    evaluationMethod: String,
    homeworkActivity: String,
    periodsCount: Int,
    completed: Boolean,
    existingEntries: List<PlanEntry>,
    onDone: () -> Unit,
  ) -> Unit,
  onToggleEntryCompleted: (entryId: String, completed: Boolean, existingEntries: List<PlanEntry>) -> Unit,
  onDeleteEntry: (entryId: String, existingEntries: List<PlanEntry>) -> Unit,
  onImportFile: (uri: Uri, existingEntries: List<PlanEntry>) -> Unit,
  onExportPatrak: (entries: List<PlanEntry>, format: ExportFileFormat) -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler { onBack() }

  val entries = (entriesState as? UiState.Success)?.data.orEmpty()
  var showEditPlanDialog by remember { mutableStateOf(false) }
  var showDeletePlanConfirm by remember { mutableStateOf(false) }
  var editingEntry by remember { mutableStateOf<PlanEntry?>(null) }
  var showAddEntryDialog by remember { mutableStateOf(false) }

  val filePickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri ->
    if (uri != null) {
      onImportFile(uri, entries)
    }
  }

  val launchImportFile = {
    filePickerLauncher.launch(
      arrayOf(
        "text/csv",
        "text/comma-separated-values",
        "text/tab-separated-values",
        "text/plain",
        "application/json",
        "*/*",
      )
    )
  }

  Scaffold(
    modifier = modifier.fillMaxSize(),
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(
              text = "${plan.monthName} • ${plan.standard}",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "${plan.subject} (${plan.academicYear})",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
            )
          }
        },
        navigationIcon = {
          IconButton(
            onClick = onBack,
            modifier = Modifier.testTag("plan_detail_back_button"),
          ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "मागे जा")
          }
        },
        actions = {
          IconButton(
            onClick = { showEditPlanDialog = true },
            modifier = Modifier.testTag("edit_plan_metadata_button"),
          ) {
            Icon(Icons.Rounded.Edit, contentDescription = "पत्रक तपशील बदला")
          }
          IconButton(
            onClick = { showDeletePlanConfirm = true },
            modifier = Modifier.testTag("delete_plan_button"),
          ) {
            Icon(
              Icons.Rounded.Delete,
              contentDescription = "पत्रक हटवा",
              tint = MaterialTheme.colorScheme.error,
            )
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.surface,
        ),
      )
    },
    floatingActionButton = {
      ExtendedFloatingActionButton(
        onClick = { showAddEntryDialog = true },
        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
        text = { Text("घटक जोडा") },
        containerColor = MaterialTheme.colorScheme.secondary,
        contentColor = MaterialTheme.colorScheme.onSecondary,
        modifier = Modifier.testTag("add_entry_fab"),
      )
    },
  ) { innerPadding ->
    Box(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 760.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // Export & Metadata Summary Card
        item {
          Card(
            shape = MaterialTheme.shapes.medium,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Text(
                text = plan.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
              )
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  text = "कामाचे दिवस: ${plan.workingDays}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                  text = "एकूण तासिका: ${entries.sumOf { it.periodsCount }}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              if (plan.notes.isNotBlank()) {
                Text(
                  text = "टीप: ${plan.notes}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Button(
                  onClick = { onExportPatrak(entries, ExportFileFormat.PDF) },
                  enabled = !isBusy,
                  colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                  ),
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("export_pdf_button"),
                ) {
                  Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("PDF तयार करा", style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                  onClick = { onExportPatrak(entries, ExportFileFormat.CSV) },
                  enabled = !isBusy,
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("export_csv_button"),
                ) {
                  Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("CSV फाइल", style = MaterialTheme.typography.labelLarge)
                }
              }

              FilledTonalButton(
                onClick = launchImportFile,
                enabled = !isBusy,
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .testTag("upload_file_into_plan_button"),
              ) {
                Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("फाइल अपलोड करा (CSV / TXT / JSON)", style = MaterialTheme.typography.labelLarge)
              }
            }
          }
        }

        when (entriesState) {
          is UiState.Loading -> {
            item {
              Box(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 32.dp),
                contentAlignment = Alignment.Center,
              ) {
                CircularProgressIndicator()
              }
            }
          }

          is UiState.Error -> {
            item {
              Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(
                  text = entriesState.message,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.error,
                  modifier = Modifier.padding(14.dp),
                )
              }
            }
          }

          is UiState.Success -> {
            if (entries.isEmpty()) {
              item {
                Card(
                  shape = MaterialTheme.shapes.medium,
                  colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                  ),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    Text(
                      text = "अद्याप कोणताही पाठ किंवा घटक जोडलेला नाही",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                    )
                    Text(
                      text = "खालील 'घटक जोडा' बटणावर टॅप करा किंवा वरून CSV / TXT / JSON फाइल अपलोड करा.",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                      onClick = launchImportFile,
                      enabled = !isBusy,
                      modifier = Modifier
                        .height(48.dp)
                        .testTag("empty_plan_upload_file_button"),
                    ) {
                      Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                      Spacer(modifier = Modifier.width(6.dp))
                      Text("फाइल अपलोड करा")
                    }
                  }
                }
              }
            } else {
              items(entries, key = { it.id }) { entry ->
                PlanEntryCard(
                  entry = entry,
                  onToggleCompleted = { checked ->
                    onToggleEntryCompleted(entry.id, checked, entries)
                  },
                  onEdit = { editingEntry = entry },
                  onDelete = { onDeleteEntry(entry.id, entries) },
                )
              }
            }
          }
        }
      }
    }
  }

  if (showEditPlanDialog) {
    CreateOrEditPlanDialog(
      existingPlan = plan,
      defaultAcademicYear = profile?.academicYear ?: plan.academicYear,
      isBusy = isBusy,
      onDismiss = { showEditPlanDialog = false },
      onConfirm = { title, monthIndex, monthName, academicYear, standard, subject, workingDays, notes ->
        onUpdatePlan(title, monthIndex, monthName, academicYear, standard, subject, workingDays, notes) {
          showEditPlanDialog = false
        }
      },
    )
  }

  if (showAddEntryDialog || editingEntry != null) {
    CreateOrEditEntryDialog(
      existingEntry = editingEntry,
      isBusy = isBusy,
      onDismiss = {
        showAddEntryDialog = false
        editingEntry = null
      },
      onConfirm = { weekLabel, unitName, subUnit, outcomes, method, aids, evalMethod, homework, periods, completed ->
        onSaveEntry(
          editingEntry?.id,
          weekLabel,
          unitName,
          subUnit,
          outcomes,
          method,
          aids,
          evalMethod,
          homework,
          periods,
          completed,
          entries,
        ) {
          showAddEntryDialog = false
          editingEntry = null
        }
      },
    )
  }

  if (showDeletePlanConfirm) {
    AlertDialog(
      onDismissRequest = { showDeletePlanConfirm = false },
      title = { Text("पत्रक हटवायचे का?") },
      text = { Text("हे मासिक नियोजन पत्रक व त्यातील सर्व आठवडावार घटक कायमचे हटवले जातील.") },
      confirmButton = {
        Button(
          onClick = {
            showDeletePlanConfirm = false
            onDeletePlan()
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) {
          Text("होय, हटवा")
        }
      },
      dismissButton = {
        TextButton(onClick = { showDeletePlanConfirm = false }) {
          Text("रद्द करा")
        }
      },
    )
  }
}

@Composable
private fun PlanEntryCard(
  entry: PlanEntry,
  onToggleCompleted: (Boolean) -> Unit,
  onEdit: () -> Unit,
  onDelete: () -> Unit,
) {
  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("entry_card_${entry.id}"),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.weight(1f),
        ) {
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = CircleShape,
          ) {
            Text(
              text = entry.weekLabel,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = CircleShape,
          ) {
            Text(
              text = "${entry.periodsCount} तासिका",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            )
          }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
          Checkbox(
            checked = entry.completed,
            onCheckedChange = onToggleCompleted,
          )
          IconButton(onClick = onEdit) {
            Icon(Icons.Rounded.Edit, contentDescription = "घटक संपादित करा", modifier = Modifier.size(18.dp))
          }
          IconButton(onClick = onDelete) {
            Icon(
              Icons.Rounded.Delete,
              contentDescription = "घटक हटवा",
              tint = MaterialTheme.colorScheme.error,
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }

      Text(
        text = entry.unitName,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
      )

      if (entry.subUnit.isNotBlank()) {
        EntryInfoLine(label = "उपघटक", value = entry.subUnit)
      }
      if (entry.learningOutcomes.isNotBlank()) {
        EntryInfoLine(label = "अध्ययन निष्पत्ती", value = entry.learningOutcomes)
      }
      if (entry.teachingMethod.isNotBlank()) {
        EntryInfoLine(label = "अध्यापन पद्धती", value = entry.teachingMethod)
      }
      if (entry.teachingAids.isNotBlank()) {
        EntryInfoLine(label = "शैक्षणिक साहित्य", value = entry.teachingAids)
      }
      if (entry.evaluationMethod.isNotBlank()) {
        EntryInfoLine(label = "मूल्यमापन", value = entry.evaluationMethod)
      }
      if (entry.homeworkActivity.isNotBlank()) {
        EntryInfoLine(label = "स्वाध्याय / उपक्रम", value = entry.homeworkActivity)
      }
    }
  }
}

@Composable
private fun EntryInfoLine(label: String, value: String) {
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(
      text = "$label:",
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(1f),
    )
  }
}
