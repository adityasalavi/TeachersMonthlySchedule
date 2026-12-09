package com.example.ui.screens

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
import com.example.data.firebase.PlanDraftEntryInput
import com.example.data.model.MarathiCurriculumDefaults
import com.example.data.model.MonthlyPlan
import com.example.data.model.PlanEntry

@Composable
fun InlineCellEditDialog(
  title: String,
  initialValue: String,
  isBusy: Boolean,
  onDismiss: () -> Unit,
  onSave: (String) -> Unit,
) {
  var value by remember { mutableStateOf(initialValue) }
  AlertDialog(
    onDismissRequest = { if (!isBusy) onDismiss() },
    title = { Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) },
    text = {
      OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= 1200) value = it },
        minLines = 3,
        maxLines = 8,
        modifier = Modifier.fillMaxWidth().testTag("inline_cell_input"),
      )
    },
    confirmButton = {
      Button(onClick = { onSave(value) }, enabled = !isBusy, modifier = Modifier.testTag("inline_cell_save_button")) {
        Text("जतन करा")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isBusy) { Text("रद्द करा") }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateOrEditEntryDialog(
  existingEntry: PlanEntry?,
  defaultSubject: String,
  availableSubjects: List<String>,
  isBusy: Boolean,
  onDismiss: () -> Unit,
  onConfirm: (PlanDraftEntryInput) -> Unit,
) {
  var subjectName by remember { mutableStateOf(existingEntry?.subjectName?.ifBlank { defaultSubject } ?: defaultSubject) }
  var lessonUnit by remember { mutableStateOf(existingEntry?.displayLessonUnit ?: "") }
  var content by remember { mutableStateOf(existingEntry?.displayContent ?: "") }
  var learningOutcomes by remember { mutableStateOf(existingEntry?.learningOutcomes ?: "") }
  var microOutcomes by remember { mutableStateOf(existingEntry?.microOutcomes ?: "") }
  var teacherGuided by remember { mutableStateOf(existingEntry?.teacherGuidedSession?.ifBlank { existingEntry.teachingMethod } ?: "") }
  var groupWork by remember { mutableStateOf(existingEntry?.groupWorkSession ?: "") }
  var individualPractice by remember { mutableStateOf(existingEntry?.displayIndividualPractice ?: "") }
  var materialsPrep by remember { mutableStateOf(existingEntry?.displayMaterials ?: "") }
  var assessment by remember { mutableStateOf(existingEntry?.displayAssessment ?: "") }
  var parentActivities by remember { mutableStateOf(existingEntry?.parentActivities ?: "") }
  var unitError by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = { if (!isBusy) onDismiss() },
    title = {
      Text(
        text = if (existingEntry == null) "नवीन १० स्तंभी ओळ जोडा" else "घटक तपशील संपादित करा",
        style = MaterialTheme.typography.titleLarge,
      )
    },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (availableSubjects.isNotEmpty()) {
          Text("विषय", style = MaterialTheme.typography.labelMedium)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            availableSubjects.forEach { subj ->
              FilterChip(selected = subjectName == subj, onClick = { subjectName = subj }, label = { Text(subj, style = MaterialTheme.typography.labelSmall) })
            }
          }
        }
        OutlinedTextField(
          value = lessonUnit,
          onValueChange = { if (it.length <= 200) lessonUnit = it; if (it.isNotBlank()) unitError = null },
          label = { Text("१. घटक / पाठाचे नाव *") },
          isError = unitError != null,
          supportingText = unitError?.let { err -> { Text(err) } },
          modifier = Modifier.fillMaxWidth().testTag("entry_unit_input"),
        )
        OutlinedTextField(value = content, onValueChange = { if (it.length <= 1000) content = it }, label = { Text("२. आशय") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = learningOutcomes, onValueChange = { if (it.length <= 1000) learningOutcomes = it }, label = { Text("३. अध्ययन निष्पत्ती") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = microOutcomes, onValueChange = { if (it.length <= 1000) microOutcomes = it }, label = { Text("४. सूक्ष्म निष्पत्ती") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = teacherGuided, onValueChange = { if (it.length <= 1200) teacherGuided = it }, label = { Text("५. शिक्षक मार्गदर्शित कृती") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = groupWork, onValueChange = { if (it.length <= 1200) groupWork = it }, label = { Text("६. गटकार्य कृती") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = individualPractice, onValueChange = { if (it.length <= 1200) individualPractice = it }, label = { Text("७. वैयक्तिक सराव") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = materialsPrep, onValueChange = { if (it.length <= 1000) materialsPrep = it }, label = { Text("८. साहित्य व तयारी") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = assessment, onValueChange = { if (it.length <= 1000) assessment = it }, label = { Text("९. मूल्यमापन") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = parentActivities, onValueChange = { if (it.length <= 1000) parentActivities = it }, label = { Text("१०. पालक उपक्रम") }, minLines = 2, modifier = Modifier.fillMaxWidth())
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (lessonUnit.isBlank()) {
            unitError = "कृपया घटक किंवा पाठाचे नाव लिहा."
            return@Button
          }
          onConfirm(
            PlanDraftEntryInput(
              subjectName = subjectName.trim(),
              lessonUnit = lessonUnit.trim(),
              content = content.trim(),
              learningOutcomes = learningOutcomes.trim(),
              microOutcomes = microOutcomes.trim(),
              teacherGuidedSession = teacherGuided.trim(),
              groupWorkSession = groupWork.trim(),
              individualPractice = individualPractice.trim(),
              materialsAndPrep = materialsPrep.trim(),
              assessment = assessment.trim(),
              parentActivities = parentActivities.trim(),
              periodsCount = existingEntry?.periodsCount?.toInt() ?: 4,
              completed = existingEntry?.completed ?: false,
            )
          )
        },
        enabled = !isBusy,
        modifier = Modifier.testTag("confirm_save_entry_button"),
      ) { Text(if (existingEntry == null) "जोडा" else "जतन करा") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isBusy) { Text("रद्द करा") }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditPlanHeaderDialog(
  plan: MonthlyPlan,
  isBusy: Boolean,
  onDismiss: () -> Unit,
  onConfirm: (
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
  ) -> Unit,
) {
  var selectedMonth by remember {
    mutableStateOf(
      MarathiCurriculumDefaults.academicMonths.firstOrNull { it.name == plan.monthName }
        ?: MarathiCurriculumDefaults.academicMonths.first()
    )
  }
  var academicYear by remember { mutableStateOf(plan.academicYear) }
  var schoolName by remember { mutableStateOf(plan.schoolName) }
  var kendra by remember { mutableStateOf(plan.kendra) }
  var taluka by remember { mutableStateOf(plan.taluka) }
  var district by remember { mutableStateOf(plan.district) }
  var workingDaysText by remember { mutableStateOf(plan.workingDays.toString()) }
  var notes by remember { mutableStateOf(plan.notes) }

  AlertDialog(
    onDismissRequest = { if (!isBusy) onDismiss() },
    title = { Text("पत्रक तपशील संपादित करा") },
    text = {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text("महिना", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          MarathiCurriculumDefaults.academicMonths.forEach { m ->
            FilterChip(selected = selectedMonth.index == m.index, onClick = { selectedMonth = m }, label = { Text(m.name, style = MaterialTheme.typography.labelSmall) })
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = academicYear, onValueChange = { if (it.length <= 30) academicYear = it }, label = { Text("वर्ष") }, modifier = Modifier.weight(1f))
          OutlinedTextField(
            value = workingDaysText,
            onValueChange = { s -> if (s.all { it.isDigit() } && s.length <= 2) workingDaysText = s },
            label = { Text("कामाचे दिवस") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.weight(1f),
          )
        }
        OutlinedTextField(value = schoolName, onValueChange = { if (it.length <= 150) schoolName = it }, label = { Text("शाळेचे नाव") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = kendra, onValueChange = { if (it.length <= 100) kendra = it }, label = { Text("केंद्र") }, modifier = Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(value = taluka, onValueChange = { if (it.length <= 100) taluka = it }, label = { Text("तालुका") }, modifier = Modifier.weight(1f))
          OutlinedTextField(value = district, onValueChange = { if (it.length <= 100) district = it }, label = { Text("जिल्हा") }, modifier = Modifier.weight(1f))
        }
        OutlinedTextField(value = notes, onValueChange = { if (it.length <= 2000) notes = it }, label = { Text("विशेष टीप") }, minLines = 2, modifier = Modifier.fillMaxWidth())
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val days = (workingDaysText.toIntOrNull() ?: 22).coerceIn(0, 31)
          val subjects = plan.effectiveSubjects.ifEmpty { listOf("मराठी") }
          val newTitle = "${selectedMonth.name} $academicYear - ${plan.standard} (${subjects.joinToString(", ")})"
          onConfirm(newTitle, selectedMonth.index, selectedMonth.name, academicYear, plan.standard, subjects, plan.combinedMode, schoolName, kendra, taluka, district, days, notes)
        },
        enabled = !isBusy,
      ) { Text("जतन करा") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isBusy) { Text("रद्द करा") }
    },
  )
}
