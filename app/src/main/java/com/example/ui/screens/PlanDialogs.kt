package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.MarathiCurriculumDefaults
import com.example.data.model.MonthlyPlan
import com.example.data.model.PlanEntry

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateOrEditPlanDialog(
  existingPlan: MonthlyPlan?,
  defaultAcademicYear: String,
  isBusy: Boolean,
  onDismiss: () -> Unit,
  onConfirm: (
    title: String,
    monthIndex: Int,
    monthName: String,
    academicYear: String,
    standard: String,
    subject: String,
    workingDays: Int,
    notes: String,
  ) -> Unit,
) {
  val initialMonth = existingPlan?.let {
    MarathiCurriculumDefaults.academicMonths.firstOrNull { m -> m.name == it.monthName }
  } ?: MarathiCurriculumDefaults.academicMonths.first()

  var selectedMonth by remember { mutableStateOf(initialMonth) }
  var selectedStandard by remember {
    mutableStateOf(existingPlan?.standard ?: MarathiCurriculumDefaults.standards[4])
  }
  var selectedSubject by remember {
    mutableStateOf(existingPlan?.subject ?: MarathiCurriculumDefaults.subjects.first())
  }
  var customSubject by remember { mutableStateOf("") }
  var academicYear by remember {
    mutableStateOf(existingPlan?.academicYear ?: defaultAcademicYear.ifBlank { "२०२६-२७" })
  }
  var workingDaysText by remember {
    mutableStateOf((existingPlan?.workingDays ?: 22L).toString())
  }
  var title by remember {
    mutableStateOf(existingPlan?.title ?: "")
  }
  var notes by remember {
    mutableStateOf(existingPlan?.notes ?: "")
  }

  val effectiveSubject = customSubject.trim().ifBlank { selectedSubject }
  val suggestedTitle = "${selectedMonth.name} $academicYear - $selectedStandard ($effectiveSubject)"

  AlertDialog(
    onDismissRequest = { if (!isBusy) onDismiss() },
    title = {
      Text(
        text = if (existingPlan == null) "नवीन मासिक नियोजन" else "नियोजन तपशील संपादित करा",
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

        OutlinedTextField(
          value = title,
          onValueChange = { if (it.length <= 150) title = it },
          label = { Text("पत्रकाचे शीर्षक (ऐच्छिक)") },
          placeholder = { Text(suggestedTitle) },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("plan_title_input"),
        )

        OutlinedTextField(
          value = notes,
          onValueChange = { if (it.length <= 1000) notes = it },
          label = { Text("विशेष सूचना / संदर्भ (ऐच्छिक)") },
          minLines = 2,
          maxLines = 3,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(
        onClick = {
          val days = (workingDaysText.toIntOrNull() ?: 22).coerceIn(0, 31)
          val finalTitle = title.trim().ifBlank { suggestedTitle }.take(150)
          onConfirm(
            finalTitle,
            selectedMonth.index,
            selectedMonth.name,
            academicYear.trim().ifBlank { "२०२६-२७" },
            selectedStandard,
            effectiveSubject,
            days,
            notes,
          )
        },
        enabled = !isBusy,
        modifier = Modifier.testTag("confirm_save_plan_button"),
      ) {
        Text(if (existingPlan == null) "तयार करा" else "जतन करा")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isBusy) {
        Text("रद्द करा")
      }
    },
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateOrEditEntryDialog(
  existingEntry: PlanEntry?,
  isBusy: Boolean,
  onDismiss: () -> Unit,
  onConfirm: (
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
  ) -> Unit,
) {
  var weekLabel by remember { mutableStateOf(existingEntry?.weekLabel ?: "आठवडा १") }
  var unitName by remember { mutableStateOf(existingEntry?.unitName ?: "") }
  var subUnit by remember { mutableStateOf(existingEntry?.subUnit ?: "") }
  var learningOutcomes by remember { mutableStateOf(existingEntry?.learningOutcomes ?: "") }
  var teachingMethod by remember { mutableStateOf(existingEntry?.teachingMethod ?: "") }
  var teachingAids by remember { mutableStateOf(existingEntry?.teachingAids ?: "") }
  var evaluationMethod by remember { mutableStateOf(existingEntry?.evaluationMethod ?: "") }
  var homeworkActivity by remember { mutableStateOf(existingEntry?.homeworkActivity ?: "") }
  var periodsText by remember { mutableStateOf((existingEntry?.periodsCount ?: 4L).toString()) }
  var completed by remember { mutableStateOf(existingEntry?.completed ?: false) }
  var unitError by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = { if (!isBusy) onDismiss() },
    title = {
      Text(
        text = if (existingEntry == null) "नवीन घटक / आठवडा जोडा" else "घटक तपशील संपादित करा",
        style = MaterialTheme.typography.headlineSmall,
      )
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "आठवडा निवडा",
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.SemiBold,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          MarathiCurriculumDefaults.weekLabels.forEach { wk ->
            FilterChip(
              selected = weekLabel == wk,
              onClick = { weekLabel = wk },
              label = { Text(wk, style = MaterialTheme.typography.labelMedium) },
            )
          }
        }

        OutlinedTextField(
          value = unitName,
          onValueChange = {
            if (it.length <= 200) unitName = it
            if (it.isNotBlank()) unitError = null
          },
          label = { Text("घटक / पाठाचे नाव *") },
          placeholder = { Text("उदा. पाठ १ - माय मराठी") },
          isError = unitError != null,
          supportingText = unitError?.let { err -> { Text(err) } },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("entry_unit_input"),
        )

        OutlinedTextField(
          value = subUnit,
          onValueChange = { if (it.length <= 300) subUnit = it },
          label = { Text("उपघटक") },
          placeholder = { Text("उदा. कविता गायन, शब्दार्थ व प्रश्नोत्तरे") },
          modifier = Modifier
            .fillMaxWidth()
            .testTag("entry_subunit_input"),
        )

        OutlinedTextField(
          value = learningOutcomes,
          onValueChange = { if (it.length <= 600) learningOutcomes = it },
          label = { Text("अध्ययन निष्पत्ती (Learning Outcomes)") },
          minLines = 2,
          maxLines = 3,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("entry_outcomes_input"),
        )

        OutlinedTextField(
          value = teachingMethod,
          onValueChange = { if (it.length <= 300) teachingMethod = it },
          label = { Text("अध्यापन पद्धती") },
          modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          MarathiCurriculumDefaults.teachingMethodChips.forEach { chip ->
            SuggestionChip(
              onClick = {
                teachingMethod = if (teachingMethod.isBlank()) chip
                else if (!teachingMethod.contains(chip)) "$teachingMethod, $chip" else teachingMethod
              },
              label = { Text(chip, style = MaterialTheme.typography.labelSmall) },
            )
          }
        }

        OutlinedTextField(
          value = teachingAids,
          onValueChange = { if (it.length <= 300) teachingAids = it },
          label = { Text("शैक्षणिक साहित्य") },
          modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          MarathiCurriculumDefaults.teachingAidChips.forEach { chip ->
            SuggestionChip(
              onClick = {
                teachingAids = if (teachingAids.isBlank()) chip
                else if (!teachingAids.contains(chip)) "$teachingAids, $chip" else teachingAids
              },
              label = { Text(chip, style = MaterialTheme.typography.labelSmall) },
            )
          }
        }

        OutlinedTextField(
          value = evaluationMethod,
          onValueChange = { if (it.length <= 300) evaluationMethod = it },
          label = { Text("मूल्यमापन पद्धती") },
          modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          MarathiCurriculumDefaults.evaluationMethodChips.forEach { chip ->
            SuggestionChip(
              onClick = {
                evaluationMethod = if (evaluationMethod.isBlank()) chip
                else if (!evaluationMethod.contains(chip)) "$evaluationMethod, $chip" else evaluationMethod
              },
              label = { Text(chip, style = MaterialTheme.typography.labelSmall) },
            )
          }
        }

        OutlinedTextField(
          value = homeworkActivity,
          onValueChange = { if (it.length <= 400) homeworkActivity = it },
          label = { Text("स्वाध्याय / उपक्रम") },
          modifier = Modifier.fillMaxWidth(),
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          OutlinedTextField(
            value = periodsText,
            onValueChange = { input ->
              if (input.all { it.isDigit() } && input.length <= 2) {
                periodsText = input
              }
            },
            label = { Text("तासिका संख्या") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
              .weight(1.2f)
              .padding(top = 6.dp),
          ) {
            Checkbox(
              checked = completed,
              onCheckedChange = { completed = it },
            )
            Text("अध्यापन पूर्ण झाले", style = MaterialTheme.typography.bodySmall)
          }
        }
        Spacer(modifier = Modifier.height(4.dp))
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (unitName.isBlank()) {
            unitError = "कृपया घटक किंवा पाठाचे नाव लिहा."
            return@Button
          }
          val periods = (periodsText.toIntOrNull() ?: 4).coerceIn(0, 100)
          onConfirm(
            weekLabel,
            unitName,
            subUnit,
            learningOutcomes,
            teachingMethod,
            teachingAids,
            evaluationMethod,
            homeworkActivity,
            periods,
            completed,
          )
        },
        enabled = !isBusy,
        modifier = Modifier.testTag("confirm_save_entry_button"),
      ) {
        Text(if (existingEntry == null) "जोडा" else "जतन करा")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !isBusy) {
        Text("रद्द करा")
      }
    },
  )
}
