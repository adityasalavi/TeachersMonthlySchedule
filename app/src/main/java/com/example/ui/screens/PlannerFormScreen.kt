package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.runtime.rememberCoroutineScope
import com.example.BuildConfig
import com.example.data.firebase.copyDebugTokenToClipboard
import com.example.data.firebase.isUsingDebugAppCheckProvider
import com.example.data.firebase.resolveOrGenerateDebugToken
import kotlinx.coroutines.launch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.MonthlyPlannerAiService
import com.example.ai.PlannerGenerationRequest
import com.example.data.model.AnnualReference
import com.example.data.model.MarathiCurriculumDefaults
import com.example.data.model.PlannerValidator
import com.example.data.model.ReferenceFileMetadata
import com.example.data.model.ReferenceFileRole
import com.example.data.model.UploadedRefFile
import com.example.data.model.UserProfile
import com.example.ui.viewmodel.UiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlannerFormScreen(
  profileState: UiState<UserProfile?>,
  annualRefsState: UiState<List<AnnualReference>>,
  referenceFilesState: UiState<List<ReferenceFileMetadata>>,
  pendingLoadedRef: AnnualReference?,
  isBusy: Boolean,
  isOnline: Boolean,
  aiError: String?,
  onConsumeLoadedRef: () -> Unit,
  onClearAiError: () -> Unit,
  onShowMessage: (String) -> Unit,
  onUploadRefFileToCloud: (UploadedRefFile, onUpdatedPath: (String) -> Unit) -> Unit,
  onAttachCloudRefFile: (ReferenceFileMetadata, onReady: (UploadedRefFile) -> Unit) -> Unit,
  onGenerateWithAi: (monthIndex: Int, workingDaysRaw: String, request: PlannerGenerationRequest) -> Unit,
  onCreateManualPlan: (
    monthIndex: Int,
    monthName: String,
    academicYear: String,
    standard: String,
    subjects: List<String>,
    combinedMode: Boolean,
    schoolName: String,
    kendra: String,
    taluka: String,
    district: String,
    workingDays: Int,
    notes: String,
  ) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val profile = (profileState as? UiState.Success)?.data
  val annualRefs = (annualRefsState as? UiState.Success)?.data.orEmpty()
  val cloudRefFiles = (referenceFilesState as? UiState.Success)?.data.orEmpty()

  var academicYear by rememberSaveable { mutableStateOf("२०२६-२७") }
  var selectedGrade by rememberSaveable { mutableStateOf(MarathiCurriculumDefaults.standards[4]) }
  var selectedMonthIdx by rememberSaveable { mutableStateOf(MarathiCurriculumDefaults.academicMonths.first().index) }
  var combinedMode by rememberSaveable { mutableStateOf(false) }
  var singleSubject by rememberSaveable { mutableStateOf("मराठी") }
  val combinedSubjects = remember { mutableStateListOf("मराठी", "गणित") }
  var customSubjectInput by rememberSaveable { mutableStateOf("") }

  var schoolName by rememberSaveable { mutableStateOf("") }
  var kendra by rememberSaveable { mutableStateOf("") }
  var taluka by rememberSaveable { mutableStateOf("") }
  var district by rememberSaveable { mutableStateOf("") }
  var workingDaysText by rememberSaveable { mutableStateOf("22") }
  var workingDaysNotes by rememberSaveable { mutableStateOf("") }

  var annualPlanText by rememberSaveable { mutableStateOf("") }
  var textbookText by rememberSaveable { mutableStateOf("") }
  var teacherInstructions by rememberSaveable { mutableStateOf("") }
  val uploadedFiles = remember { mutableStateListOf<UploadedRefFile>() }
  var loadedRefNotice by rememberSaveable { mutableStateOf<String?>(null) }
  var fieldErrors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
  var showPickAnnualRefDialog by remember { mutableStateOf(false) }
  var showPickCloudFileDialog by remember { mutableStateOf(false) }
  var profileHydrated by rememberSaveable { mutableStateOf(false) }

  LaunchedEffect(profile) {
    if (!profileHydrated && profile != null) {
      if (profile.academicYear.isNotBlank()) academicYear = profile.academicYear
      if (profile.schoolName.isNotBlank()) schoolName = profile.schoolName
      if (profile.kendra.isNotBlank()) kendra = profile.kendra
      if (profile.talukaDistrict.isNotBlank()) {
        val parts = profile.talukaDistrict.split(",").map { it.trim() }
        if (parts.isNotEmpty() && taluka.isBlank()) taluka = parts[0]
        if (parts.size > 1 && district.isBlank()) district = parts[1]
      }
      profileHydrated = true
    }
  }

  LaunchedEffect(pendingLoadedRef) {
    if (pendingLoadedRef != null) {
      selectedGrade = pendingLoadedRef.standard.ifBlank { selectedGrade }
      val subj = pendingLoadedRef.subject.trim()
      if (subj.isNotBlank()) {
        if (!combinedMode) singleSubject = subj
        else if (!combinedSubjects.contains(subj)) combinedSubjects.add(subj)
      }
      annualPlanText = pendingLoadedRef.referenceText
      academicYear = pendingLoadedRef.academicYear.ifBlank { academicYear }
      loadedRefNotice = "'${pendingLoadedRef.title}' (${pendingLoadedRef.standard} • ${pendingLoadedRef.subject} • ${pendingLoadedRef.academicYear}) संदर्भ लोड झाला."
      onConsumeLoadedRef()
    }
  }

  val filePicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
  ) { uri: Uri? ->
    if (uri != null) {
      MonthlyPlannerAiService.readFileMeta(context, uri).fold(
        onSuccess = { uploadedFiles.add(it) },
        onFailure = { onShowMessage(it.localizedMessage ?: "फाइल जोडताना त्रुटी आली.") },
      )
    }
  }

  val selectedMonth = MarathiCurriculumDefaults.academicMonths.firstOrNull { it.index == selectedMonthIdx }
    ?: MarathiCurriculumDefaults.academicMonths.first()
  val gradeSubjects = remember(selectedGrade) { MarathiCurriculumDefaults.subjectsForGrade(selectedGrade) }
  val activeSubjects = if (combinedMode) combinedSubjects.toList() else listOf(singleSubject)
  val combinedError = combinedMode && combinedSubjects.size < 2

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .widthIn(max = 820.dp),
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      if (!loadedRefNotice.isNullOrBlank()) {
        item {
          Surface(
            color = MaterialTheme.colorScheme.tertiaryContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth().testTag("loaded_ref_banner"),
          ) {
            Row(
              modifier = Modifier.padding(12.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(18.dp))
              Text(
                text = loadedRefNotice.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.weight(1f),
              )
              IconButton(onClick = { loadedRefNotice = null }) {
                Icon(Icons.Rounded.Close, contentDescription = "बंद करा", modifier = Modifier.size(16.dp))
              }
            }
          }
        }
      }

      // Section 1: Basic Academic Metadata
      item {
        AcademicCard(title = "१. शैक्षणिक व शाळा तपशील (* आवश्यक)") {
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = academicYear,
              onValueChange = {
                if (it.length <= 30) academicYear = it
                if (it.isNotBlank()) fieldErrors = fieldErrors - "academicYear"
              },
              label = { Text("शैक्षणिक वर्ष *") },
              isError = fieldErrors.containsKey("academicYear"),
              supportingText = fieldErrors["academicYear"]?.let { err -> { Text(err) } },
              singleLine = true,
              modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
              value = workingDaysText,
              onValueChange = { s ->
                if (s.all { it.isDigit() } && s.length <= 2) workingDaysText = s
                if (PlannerValidator.validateWorkingDays(s) != null) fieldErrors = fieldErrors - "workingDays"
              },
              label = { Text("कामाचे दिवस (०–३१) *") },
              isError = fieldErrors.containsKey("workingDays"),
              supportingText = fieldErrors["workingDays"]?.let { err -> { Text(err) } },
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              singleLine = true,
              modifier = Modifier.weight(0.9f),
            )
          }

          Text("इयत्ता निवडा (महाराष्ट्र १ ते ८)", style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            MarathiCurriculumDefaults.standards.forEach { std ->
              FilterChip(
                selected = selectedGrade == std,
                onClick = {
                  selectedGrade = std
                  val allowed = MarathiCurriculumDefaults.subjectsForGrade(std)
                  if (!combinedMode && singleSubject !in allowed) singleSubject = allowed.first()
                },
                label = { Text(std, style = MaterialTheme.typography.labelMedium) },
              )
            }
          }

          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(10.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Rounded.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
              Text(
                text = MarathiCurriculumDefaults.pedagogyFocusForGrade(selectedGrade),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }

          Text("महिना निवडा (जून ते एप्रिल)", style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            MarathiCurriculumDefaults.academicMonths.forEach { month ->
              FilterChip(
                selected = selectedMonthIdx == month.index,
                onClick = { selectedMonthIdx = month.index },
                label = { Text(month.name, style = MaterialTheme.typography.labelMedium) },
              )
            }
          }

          OutlinedTextField(
            value = schoolName,
            onValueChange = {
              if (it.length <= 150) schoolName = it
              if (it.isNotBlank()) fieldErrors = fieldErrors - "schoolName"
            },
            label = { Text("शाळेचे नाव *") },
            isError = fieldErrors.containsKey("schoolName"),
            supportingText = fieldErrors["schoolName"]?.let { err -> { Text(err) } },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("planner_school_input"),
          )
          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
              value = kendra,
              onValueChange = {
                if (it.length <= 100) kendra = it
                if (it.isNotBlank()) fieldErrors = fieldErrors - "kendra"
              },
              label = { Text("केंद्र *") },
              isError = fieldErrors.containsKey("kendra"),
              supportingText = fieldErrors["kendra"]?.let { err -> { Text(err) } },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("planner_kendra_input"),
            )
            OutlinedTextField(
              value = taluka,
              onValueChange = {
                if (it.length <= 100) taluka = it
                if (it.isNotBlank()) fieldErrors = fieldErrors - "taluka"
              },
              label = { Text("तालुका *") },
              isError = fieldErrors.containsKey("taluka"),
              supportingText = fieldErrors["taluka"]?.let { err -> { Text(err) } },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("planner_taluka_input"),
            )
            OutlinedTextField(
              value = district,
              onValueChange = {
                if (it.length <= 100) district = it
                if (it.isNotBlank()) fieldErrors = fieldErrors - "district"
              },
              label = { Text("जिल्हा *") },
              isError = fieldErrors.containsKey("district"),
              supportingText = fieldErrors["district"]?.let { err -> { Text(err) } },
              singleLine = true,
              modifier = Modifier.weight(1f).testTag("planner_district_input"),
            )
          }

          OutlinedTextField(
            value = workingDaysNotes,
            onValueChange = { if (it.length <= 500) workingDaysNotes = it },
            label = { Text("सुट्ट्या / परीक्षा / कामाच्या दिवसांची टीप (ऐच्छिक)") },
            minLines = 2,
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }

      // Section 2: Subject Mode (Single vs Combined)
      item {
        AcademicCard(title = "२. विषय निवड (एकल / संयुक्त)") {
          SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
              selected = !combinedMode,
              onClick = { combinedMode = false },
              shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
            ) {
              Text("एकल विषय")
            }
            SegmentedButton(
              selected = combinedMode,
              onClick = { combinedMode = true },
              shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
            ) {
              Text("संयुक्त विषय (२+)")
            }
          }

          if (!combinedMode) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              (gradeSubjects + singleSubject).filter { it.isNotBlank() }.distinct().forEach { subj ->
                FilterChip(
                  selected = singleSubject == subj,
                  onClick = { singleSubject = subj },
                  label = { Text(subj) },
                )
              }
            }
            OutlinedTextField(
              value = customSubjectInput,
              onValueChange = { if (it.length <= 60) customSubjectInput = it },
              label = { Text("किंवा वेगळा विषय लिहा (ऐच्छिक)") },
              trailingIcon = {
                if (customSubjectInput.isNotBlank()) {
                  TextButton(onClick = {
                    singleSubject = customSubjectInput.trim()
                    customSubjectInput = ""
                  }) { Text("निवडा") }
                }
              },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
          } else {
            Text(
              text = "किमान २ विषय निवडा (सध्या निवडलेले: ${combinedSubjects.size})",
              style = MaterialTheme.typography.bodySmall,
              color = if (combinedError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              (gradeSubjects + combinedSubjects).distinct().forEach { subj ->
                val selected = subj in combinedSubjects
                FilterChip(
                  selected = selected,
                  onClick = {
                    if (selected) combinedSubjects.remove(subj) else combinedSubjects.add(subj)
                  },
                  label = { Text(subj) },
                )
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              OutlinedTextField(
                value = customSubjectInput,
                onValueChange = { if (it.length <= 60) customSubjectInput = it },
                label = { Text("इतर विषय जोडा") },
                singleLine = true,
                modifier = Modifier.weight(1f),
              )
              OutlinedButton(
                onClick = {
                  val clean = customSubjectInput.trim()
                  if (clean.isNotEmpty() && !combinedSubjects.contains(clean)) {
                    combinedSubjects.add(clean)
                  }
                  customSubjectInput = ""
                },
                modifier = Modifier.height(48.dp),
              ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("जोडा")
              }
            }
          }
        }
      }

      // Section 3: References & Multimodal File Uploads
      item {
        AcademicCard(title = "३. संदर्भ मजकूर व फाइल्स अपलोड (१० MB मर्यादा)") {
          if (annualRefs.isNotEmpty()) {
            OutlinedButton(
              onClick = { showPickAnnualRefDialog = true },
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("load_annual_ref_button"),
            ) {
              Icon(Icons.Rounded.BookmarkAdded, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("जतन वार्षिक संदर्भातून लोड करा (${annualRefs.size})")
            }
          }

          if (cloudRefFiles.isNotEmpty()) {
            OutlinedButton(
              onClick = { showPickCloudFileDialog = true },
              enabled = !isBusy,
              modifier = Modifier.fillMaxWidth().height(48.dp).testTag("load_cloud_file_button"),
            ) {
              Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
              Spacer(modifier = Modifier.width(6.dp))
              Text("क्लाउडवर जतन संदर्भ फाइल जोडा (${cloudRefFiles.size})")
            }
          }

          OutlinedTextField(
            value = annualPlanText,
            onValueChange = { if (it.length <= 20000) annualPlanText = it },
            label = { Text("वार्षिक नियोजन मजकूर (ऐच्छिक)") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = textbookText,
            onValueChange = { if (it.length <= 20000) textbookText = it },
            label = { Text("पाठ्यपुस्तक / घटक / अनुक्रमणिका मजकूर (ऐच्छिक)") },
            minLines = 2,
            maxLines = 4,
            modifier = Modifier.fillMaxWidth(),
          )
          OutlinedTextField(
            value = teacherInstructions,
            onValueChange = { if (it.length <= 6000) teacherInstructions = it },
            label = { Text("शिक्षकांच्या विशेष सूचना (ऐच्छिक)") },
            minLines = 2,
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
          )

          OutlinedButton(
            onClick = {
              filePicker.launch(
                arrayOf(
                  "application/pdf",
                  "image/*",
                  "text/plain",
                  "text/csv",
                  "text/comma-separated-values",
                  "text/markdown",
                  "*/*",
                )
              )
            },
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("planner_upload_ref_file_button"),
          ) {
            Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("दस्तऐवज जोडा (PDF, प्रतिमा, TXT, CSV, MD)")
          }

          Text(
            text = "टीप: जोडलेल्या फाइल्स AI नियोजनासाठी वापरल्या जातात; हवे असल्यास आपण 'क्लाउडवर जतन करा' निवडून त्या आपल्या खात्यात सुरक्षित ठेवू शकता.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          uploadedFiles.forEachIndexed { idx, file ->
            UploadedFileRoleCard(
              file = file,
              isBusy = isBusy,
              onRoleChange = { newRole -> uploadedFiles[idx] = file.copy(role = newRole) },
              onSaveToCloud = {
                onUploadRefFileToCloud(file) { storagePath ->
                  val curIdx = uploadedFiles.indexOfFirst { it.id == file.id }
                  if (curIdx >= 0) {
                    uploadedFiles[curIdx] = uploadedFiles[curIdx].copy(cloudStoragePath = storagePath)
                  }
                }
              },
              onRemove = { uploadedFiles.removeAt(idx) },
            )
          }
        }
      }

      if (!aiError.isNullOrBlank()) {
        item {
          val showDebugTokenAction = BuildConfig.DEBUG &&
            isUsingDebugAppCheckProvider() &&
            (aiError.contains("403") || aiError.contains("App Check", ignoreCase = true))
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().testTag("planner_ai_error_banner"),
          ) {
            Column(
              modifier = Modifier.padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = aiError,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.error,
                  modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onClearAiError) {
                  Icon(Icons.Rounded.Close, contentDescription = "बंद करा", tint = MaterialTheme.colorScheme.error)
                }
              }
              if (showDebugTokenAction) {
                OutlinedButton(
                  onClick = {
                    scope.launch {
                      val token = resolveOrGenerateDebugToken(context)
                      if (!token.isNullOrBlank()) {
                        copyDebugTokenToClipboard(context, token)
                        val preview = if (token.length > 12) "${token.take(8)}...${token.takeLast(4)}" else token
                        onShowMessage("डिव्हाइस Debug Token कॉपी झाला ($preview). Firebase Console -> App Check मध्ये नोंदवा.")
                      } else {
                        onShowMessage("Debug Token मिळू शकला नाही; कृपया प्रोफाइल -> AI व App Check निदान तपासा.")
                      }
                    }
                  },
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("copy_appcheck_debug_token_button"),
                ) {
                  Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("डिव्हाइस Debug Token कॉपी करा")
                }
                Text(
                  text = "टीप: कॉपी केलेला Token Firebase Console → App Check → Apps → Manage debug tokens मध्ये एकदाच जोडा; किंवा signed Release APK वापरा (त्यात Debug Token ची गरज नसते).",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onErrorContainer,
                )
              }
            }
          }
        }
      }

      // Generate Buttons
      item {
        val workingDaysSafe = (PlannerValidator.validateWorkingDays(workingDaysText) ?: 22)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Button(
            onClick = {
              val validation = PlannerValidator.validateForAiGeneration(
                academicYear = academicYear,
                standard = selectedGrade,
                monthName = selectedMonth.name,
                subjects = activeSubjects,
                combinedMode = combinedMode,
                schoolName = schoolName,
                kendra = kendra,
                taluka = taluka,
                district = district,
                workingDaysRaw = workingDaysText,
              )
              fieldErrors = validation.fieldErrors
              if (!validation.isValid) {
                onShowMessage(validation.summaryError ?: "कृपया सर्व आवश्यक माहिती भरा.")
                return@Button
              }
              onGenerateWithAi(
                selectedMonth.index,
                workingDaysText,
                PlannerGenerationRequest(
                  academicYear = academicYear.trim(),
                  standard = selectedGrade,
                  monthName = selectedMonth.name,
                  subjects = activeSubjects,
                  combinedMode = combinedMode,
                  schoolName = schoolName.trim(),
                  kendra = kendra.trim(),
                  taluka = taluka.trim(),
                  district = district.trim(),
                  workingDays = workingDaysSafe,
                  workingDaysNotes = workingDaysNotes.trim(),
                  annualPlanText = annualPlanText.trim(),
                  textbookText = textbookText.trim(),
                  teacherInstructions = teacherInstructions.trim(),
                  uploadedFiles = uploadedFiles.toList(),
                ),
              )
            },
            enabled = !isBusy && !combinedError && isOnline,
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("generate_ai_plan_button"),
          ) {
            if (isBusy) {
              CircularProgressIndicator(
                color = MaterialTheme.colorScheme.onPrimary,
                strokeWidth = 2.dp,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("वेगवान Gemini Flash-Lite द्वारे नियोजन तयार होत आहे...")
            } else {
              Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(20.dp))
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                if (isOnline) "AI द्वारे १० स्तंभी नियोजन तयार करा" else "AI निर्मितीसाठी इंटरनेट आवश्यक",
              )
            }
          }

          OutlinedButton(
            onClick = {
              if (combinedError) {
                onShowMessage("संयुक्त विषय मोडमध्ये कृपया किमान २ विषय निवडा.")
                return@OutlinedButton
              }
              onCreateManualPlan(
                selectedMonth.index,
                selectedMonth.name,
                academicYear.trim().ifBlank { "२०२६-२७" },
                selectedGrade,
                activeSubjects,
                combinedMode,
                schoolName.trim(),
                kendra.trim(),
                taluka.trim(),
                district.trim(),
                workingDaysSafe,
                workingDaysNotes.trim(),
              )
            },
            enabled = !isBusy && !combinedError,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("create_manual_plan_button"),
          ) {
            Icon(Icons.Rounded.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("रिकामे / मॅन्युअल १० स्तंभी पत्रक तयार करा")
          }
        }
        Spacer(modifier = Modifier.height(20.dp))
      }
    }
  }

  if (showPickAnnualRefDialog) {
    AlertDialog(
      onDismissRequest = { showPickAnnualRefDialog = false },
      title = { Text("वार्षिक संदर्भ निवडा") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          annualRefs.take(8).forEach { ref ->
            Card(
              onClick = {
                annualPlanText = ref.referenceText
                selectedGrade = ref.standard.ifBlank { selectedGrade }
                academicYear = ref.academicYear.ifBlank { academicYear }
                val subj = ref.subject.trim()
                if (subj.isNotBlank()) {
                  if (!combinedMode) singleSubject = subj
                  else if (!combinedSubjects.contains(subj)) combinedSubjects.add(subj)
                }
                loadedRefNotice = "'${ref.title}' (${ref.standard} • ${ref.subject} • ${ref.academicYear}) संदर्भ लोड झाला."
                showPickAnnualRefDialog = false
              },
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(12.dp)) {
                Text(ref.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("${ref.standard} • ${ref.subject} (${ref.academicYear})", style = MaterialTheme.typography.bodySmall)
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showPickAnnualRefDialog = false }) { Text("बंद करा") }
      },
    )
  }

  if (showPickCloudFileDialog) {
    AlertDialog(
      onDismissRequest = { showPickCloudFileDialog = false },
      title = { Text("क्लाउड संदर्भ फाइल निवडा") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          cloudRefFiles.take(10).forEach { meta ->
            Card(
              onClick = {
                showPickCloudFileDialog = false
                onAttachCloudRefFile(meta) { attached ->
                  if (uploadedFiles.none { it.cloudStoragePath == meta.storagePath }) {
                    uploadedFiles.add(attached)
                  }
                }
              },
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
              colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(12.dp)) {
                Text(meta.fileName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text("${meta.roleEnum.marathiLabel} • ${(meta.sizeBytes / 1024).coerceAtLeast(1)} KB", style = MaterialTheme.typography.bodySmall)
              }
            }
          }
        }
      },
      confirmButton = {
        TextButton(onClick = { showPickCloudFileDialog = false }) { Text("बंद करा") }
      },
    )
  }
}

@Composable
private fun AcademicCard(
  title: String,
  content: @Composable () -> Unit,
) {
  Card(
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    elevation = CardDefaults.cardElevation(defaultElevation = 0.5.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
      )
      content()
    }
  }
}

@Composable
private fun UploadedFileRoleCard(
  file: UploadedRefFile,
  isBusy: Boolean,
  onRoleChange: (ReferenceFileRole) -> Unit,
  onSaveToCloud: () -> Unit,
  onRemove: () -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  Surface(
    color = MaterialTheme.colorScheme.surfaceVariant,
    shape = MaterialTheme.shapes.small,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(Icons.Rounded.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(file.fileName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
          Text("${(file.sizeBytes / 1024).coerceAtLeast(1)} KB", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box {
          FilterChip(
            selected = true,
            onClick = { expanded = true },
            label = { Text(file.role.marathiLabel, style = MaterialTheme.typography.labelSmall, maxLines = 1) },
          )
          DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ReferenceFileRole.entries.forEach { role ->
              DropdownMenuItem(
                text = { Text(role.marathiLabel) },
                onClick = {
                  onRoleChange(role)
                  expanded = false
                },
              )
            }
          }
        }
        IconButton(onClick = onRemove) {
          Icon(Icons.Rounded.Close, contentDescription = "फाइल काढा", tint = MaterialTheme.colorScheme.error)
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (file.cloudStoragePath.isNullOrBlank()) {
          TextButton(
            onClick = onSaveToCloud,
            enabled = !isBusy,
            modifier = Modifier.testTag("save_file_to_cloud_${file.id}"),
          ) {
            Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("क्लाउडवर जतन करा (ऐच्छिक)", style = MaterialTheme.typography.labelSmall)
          }
        } else {
          Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Rounded.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(16.dp))
            Text("क्लाउडवर सुरक्षित", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
          }
        }
      }
    }
  }
}
