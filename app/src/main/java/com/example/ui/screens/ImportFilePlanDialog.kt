package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.MarathiCurriculumDefaults

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportFilePlanDialog(
  fileUri: Uri,
  defaultAcademicYear: String,
  isBusy: Boolean,
  onDismiss: () -> Unit,
  onConfirm: (
    monthIndex: Int,
    monthName: String,
    academicYear: String,
    standard: String,
    subject: String,
    workingDays: Int,
  ) -> Unit,
) {
  var selectedMonth by remember { mutableStateOf(MarathiCurriculumDefaults.academicMonths.first()) }
  var selectedStandard by remember { mutableStateOf(MarathiCurriculumDefaults.standards[4]) }
  var selectedSubject by remember { mutableStateOf(MarathiCurriculumDefaults.subjects.first()) }
  var customSubject by remember { mutableStateOf("") }
  var academicYear by remember { mutableStateOf(defaultAcademicYear.ifBlank { "२०२६-२७" }) }
  var workingDaysText by remember { mutableStateOf("22") }

  val effectiveSubject = customSubject.trim().ifBlank { selectedSubject }
  val displayName = remember(fileUri) {
    fileUri.lastPathSegment?.substringAfterLast('/') ?: "निवडलेली फाइल"
  }

  AlertDialog(
    onDismissRequest = { if (!isBusy) onDismiss() },
    title = {
      Text(
        text = "अपलोड फाइलपासून मासिक अहवाल",
        style = MaterialTheme.typography.headlineSmall,
      )
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = "निवडलेली फाइल: $displayName",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary,
          fontWeight = FontWeight.SemiBold,
        )

        Text(
          text = "महिना निवडा",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          MarathiCurriculumDefaults.academicMonths.forEach { month ->
            FilterChip(
              selected = selectedMonth.index == month.index,
              onClick = { selectedMonth = month },
              label = { Text(month.name, style = MaterialTheme.typography.labelMedium) },
            )
          }
        }

        Text(
          text = "इयत्ता निवडा",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          MarathiCurriculumDefaults.standards.forEach { std ->
            FilterChip(
              selected = selectedStandard == std,
              onClick = { selectedStandard = std },
              label = { Text(std, style = MaterialTheme.typography.labelMedium) },
            )
          }
        }

        Text(
          text = "विषय निवडा",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          MarathiCurriculumDefaults.subjects.forEach { subj ->
            FilterChip(
              selected = selectedSubject == subj && customSubject.isBlank(),
              onClick = {
                selectedSubject = subj
                customSubject = ""
              },
              label = { Text(subj, style = MaterialTheme.typography.labelMedium) },
            )
          }
        }

        OutlinedTextField(
          value = customSubject,
          onValueChange = { if (it.length <= 80) customSubject = it },
          label = { Text("किंवा वेगळा विषय लिहा (ऐच्छिक)") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          OutlinedTextField(
            value = academicYear,
            onValueChange = { if (it.length <= 30) academicYear = it },
            label = { Text("शैक्षणिक वर्ष") },
            singleLine = true,
            modifier = Modifier.weight(1.2f),
          )
          OutlinedTextField(
            value = workingDaysText,
            onValueChange = { input ->
              if (input.all { it.isDigit() } && input.length <= 2) {
                workingDaysText = input
              }
            },
            label = { Text("कामाचे दिवस") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val days = (workingDaysText.toIntOrNull() ?: 22).coerceIn(0, 31)
          onConfirm(
            selectedMonth.index,
            selectedMonth.name,
            academicYear.trim().ifBlank { "२०२६-२७" },
            selectedStandard,
            effectiveSubject,
            days,
          )
        },
        enabled = !isBusy,
        modifier = Modifier.testTag("confirm_import_file_plan_button"),
      ) {
        Text("अहवाल तयार करा")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isBusy) {
        Text("रद्द करा")
      }
    },
  )
}
