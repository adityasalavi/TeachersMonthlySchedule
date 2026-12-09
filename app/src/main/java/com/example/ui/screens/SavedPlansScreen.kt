package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.GeneratedFileRecord
import com.example.data.model.MonthlyPlan
import com.example.ui.viewmodel.UiState

@Composable
fun SavedPlansScreen(
  plansState: UiState<List<MonthlyPlan>>,
  filesState: UiState<List<GeneratedFileRecord>>,
  isBusy: Boolean,
  onOpenPlan: (MonthlyPlan) -> Unit,
  onDeletePlan: (String) -> Unit,
  onCreateNewClick: () -> Unit,
  onDownloadCloudFile: (GeneratedFileRecord) -> Unit,
  onDeleteCloudFile: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var showCloudFilesTab by remember { mutableStateOf(false) }
  var searchQuery by remember { mutableStateOf("") }
  var selectedGrade by remember { mutableStateOf("सर्व") }
  var pendingDeletePlan by remember { mutableStateOf<MonthlyPlan?>(null) }

  val plans = (plansState as? UiState.Success)?.data.orEmpty()
  val files = (filesState as? UiState.Success)?.data.orEmpty()

  val standards = remember(plans) { listOf("सर्व") + plans.map { it.standard }.distinct() }
  val filteredPlans = remember(plans, searchQuery, selectedGrade) {
    val q = searchQuery.trim()
    plans.filter { plan ->
      val gradeOk = selectedGrade == "सर्व" || plan.standard == selectedGrade
      val queryOk = q.isBlank() ||
        plan.title.contains(q, true) ||
        plan.monthName.contains(q, true) ||
        plan.subject.contains(q, true) ||
        plan.standard.contains(q, true)
      gradeOk && queryOk
    }
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 820.dp),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
          SegmentedButton(
            selected = !showCloudFilesTab,
            onClick = { showCloudFilesTab = false },
            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
          ) {
            Text("जतन नियोजने (${plans.size})")
          }
          SegmentedButton(
            selected = showCloudFilesTab,
            onClick = { showCloudFilesTab = true },
            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
          ) {
            Text("क्लाउड फाइल्स (${files.size})")
          }
        }
      }

      if (!showCloudFilesTab) {
        item {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("महिना, इयत्ता किंवा विषय शोधा...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("saved_plans_search"),
          )
        }

        if (standards.size > 1) {
          item {
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              standards.forEach { std ->
                FilterChip(
                  selected = selectedGrade == std,
                  onClick = { selectedGrade = std },
                  label = { Text(std) },
                )
              }
            }
          }
        }

        when (plansState) {
          is UiState.Loading -> item {
            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
              CircularProgressIndicator()
            }
          }
          is UiState.Error -> item {
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.small) {
              Text(plansState.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(14.dp))
            }
          }
          is UiState.Success -> {
            if (filteredPlans.isEmpty()) {
              item {
                Card(
                  shape = MaterialTheme.shapes.medium,
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Column(
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                    Text("जतन केलेले नियोजन सापडले नाही", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Button(onClick = onCreateNewClick, modifier = Modifier.height(48.dp)) {
                      Text("नवीन नियोजन तयार करा")
                    }
                  }
                }
              }
            } else {
              items(filteredPlans, key = { it.id }) { plan ->
                Card(
                  shape = MaterialTheme.shapes.medium,
                  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                  modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenPlan(plan) }
                    .testTag("saved_plan_card_${plan.id}"),
                ) {
                  Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                      Text("${plan.monthName} • ${plan.academicYear}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                      Text("${plan.standard}  |  ${plan.subject}", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                      Text(
                        text = "${plan.statusEnum.marathiLabel} • पूर्ण: ${plan.completedEntries}/${plan.totalEntries} • कामाचे दिवस: ${plan.workingDays}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    IconButton(onClick = { pendingDeletePlan = plan }) {
                      Icon(Icons.Rounded.Delete, contentDescription = "पत्रक हटवा", tint = MaterialTheme.colorScheme.error)
                    }
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = "उघडा", tint = MaterialTheme.colorScheme.primary)
                  }
                }
              }
            }
          }
        }
      } else {
        if (files.isEmpty()) {
          item {
            Card(
              shape = MaterialTheme.shapes.medium,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(Icons.Rounded.FolderCopy, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                Text("अद्याप कोणतीही निर्यात फाइल जतन केलेली नाही", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("१० स्तंभी तक्त्यातून PDF, CSV किंवा Word (.doc) तयार केल्यावर ती फाइल येथे क्लाउडवर दिसेल.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
          }
        } else {
          items(files, key = { it.id }) { record ->
            Card(
              shape = MaterialTheme.shapes.medium,
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Text(record.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                  Text("${record.formatEnum.marathiLabel} • ${record.monthName} • ${record.standard}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { onDownloadCloudFile(record) }, enabled = !isBusy) {
                  Icon(Icons.Rounded.Share, contentDescription = "शेअर करा", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = { onDeleteCloudFile(record.id) }, enabled = !isBusy) {
                  Icon(Icons.Rounded.Delete, contentDescription = "हटवा", tint = MaterialTheme.colorScheme.error)
                }
              }
            }
          }
        }
      }
    }
  }

  pendingDeletePlan?.let { target ->
    AlertDialog(
      onDismissRequest = { pendingDeletePlan = null },
      title = { Text("मासिक नियोजन हटवायचे का?") },
      text = {
        Text("'${target.monthName} (${target.standard} - ${target.subject})' हे नियोजन व त्यातील सर्व घटक कायमचे हटवले जातील.")
      },
      confirmButton = {
        Button(
          onClick = {
            onDeletePlan(target.id)
            pendingDeletePlan = null
          },
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
        ) {
          Text("होय, हटवा")
        }
      },
      dismissButton = {
        TextButton(onClick = { pendingDeletePlan = null }) { Text("रद्द करा") }
      },
    )
  }
}
