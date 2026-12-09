package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.MonthlyPlannerAiService
import com.example.ai.PlannerGenerationRequest
import com.example.ai.UnitRefinementRequest
import com.example.data.firebase.PatrakRepository
import com.example.data.firebase.PlanDraftEntryInput
import com.example.data.firebase.QualityReportInput
import com.example.data.firebase.ReferenceStorageRepository
import com.example.data.firebase.toMarathiFirestoreError
import com.example.data.model.ALL_SUBJECTS_FILTER
import com.example.data.model.AnnualReference
import com.example.data.model.ExportFileFormat
import com.example.data.model.GeneratedFileRecord
import com.example.data.model.MonthlyPlan
import com.example.data.model.PatrakFilterHelper
import com.example.data.model.PlanEntry
import com.example.data.model.PlannerValidator
import com.example.data.model.ReferenceFileMetadata
import com.example.data.model.ReferenceFileRole
import com.example.data.model.UploadedRefFile
import com.example.data.model.UserProfile
import com.example.export.FileImportParser
import com.example.export.PatrakExporter
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}

@OptIn(ExperimentalCoroutinesApi::class)
class PatrakViewModel(
  private val repository: PatrakRepository,
  private val storageRepository: ReferenceStorageRepository,
  private val currentUserId: String,
) : ViewModel() {

  private val _selectedPlanId = MutableStateFlow<String?>(null)
  val selectedPlanId: StateFlow<String?> = _selectedPlanId.asStateFlow()

  private val _actionMessage = MutableStateFlow<String?>(null)
  val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

  private val _isBusy = MutableStateFlow(false)
  val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

  private val _aiGenerationError = MutableStateFlow<String?>(null)
  val aiGenerationError: StateFlow<String?> = _aiGenerationError.asStateFlow()

  private val _refiningEntryId = MutableStateFlow<String?>(null)
  val refiningEntryId: StateFlow<String?> = _refiningEntryId.asStateFlow()

  private val _unitRefineError = MutableStateFlow<String?>(null)
  val unitRefineError: StateFlow<String?> = _unitRefineError.asStateFlow()

  private val _pendingLoadedReference = MutableStateFlow<AnnualReference?>(null)
  val pendingLoadedReference: StateFlow<AnnualReference?> = _pendingLoadedReference.asStateFlow()

  val profileState: StateFlow<UiState<UserProfile?>> =
    repository.observeUserProfile(currentUserId)
      .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
      .catch { emit(UiState.Error(unwrapFirestoreError(it, "profile"))) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

  val plansState: StateFlow<UiState<List<MonthlyPlan>>> =
    repository.observeMonthlyPlans(currentUserId)
      .map<List<MonthlyPlan>, UiState<List<MonthlyPlan>>> { UiState.Success(it) }
      .catch { emit(UiState.Error(unwrapFirestoreError(it, "monthly_plans"))) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

  val annualRefsState: StateFlow<UiState<List<AnnualReference>>> =
    repository.observeAnnualReferences(currentUserId)
      .map<List<AnnualReference>, UiState<List<AnnualReference>>> { UiState.Success(it) }
      .catch { emit(UiState.Error(unwrapFirestoreError(it, "annual_references"))) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

  val filesState: StateFlow<UiState<List<GeneratedFileRecord>>> =
    repository.observeGeneratedFiles(currentUserId)
      .map<List<GeneratedFileRecord>, UiState<List<GeneratedFileRecord>>> { UiState.Success(it) }
      .catch { emit(UiState.Error(unwrapFirestoreError(it, "generated_files"))) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

  val referenceFilesState: StateFlow<UiState<List<ReferenceFileMetadata>>> =
    storageRepository.observeReferenceFiles(currentUserId)
      .map<List<ReferenceFileMetadata>, UiState<List<ReferenceFileMetadata>>> { UiState.Success(it) }
      .catch { emit(UiState.Error(unwrapFirestoreError(it, "reference_files"))) }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

  val activeEntriesState: StateFlow<UiState<List<PlanEntry>>> =
    _selectedPlanId.flatMapLatest { planId ->
      if (planId.isNullOrBlank()) {
        flowOf(UiState.Success(emptyList()))
      } else {
        repository.observePlanEntries(currentUserId, planId)
          .map<List<PlanEntry>, UiState<List<PlanEntry>>> { UiState.Success(it) }
          .catch { emit(UiState.Error(unwrapFirestoreError(it, "plan_entries"))) }
      }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

  private fun unwrapFirestoreError(error: Throwable, tag: String): String {
    val firestoreError = generateSequence(error) { it.cause }
      .filterIsInstance<FirebaseFirestoreException>()
      .firstOrNull()
    if (firestoreError == null && error is CancellationException) throw error
    val rootError = firestoreError ?: error
    Log.w(TAG, "Error observing $tag", rootError)
    return toMarathiFirestoreError(rootError)
  }

  fun ensureProfileInitialized(user: FirebaseUser) {
    viewModelScope.launch { repository.ensureUserProfile(user) }
  }

  fun selectPlan(planId: String) {
    _selectedPlanId.value = planId
  }

  fun clearActionMessage() {
    _actionMessage.value = null
  }

  fun clearAiError() {
    _aiGenerationError.value = null
  }

  fun clearUnitRefineError() {
    _unitRefineError.value = null
  }

  fun loadAnnualReferenceIntoPlanner(ref: AnnualReference) {
    _pendingLoadedReference.value = ref
  }

  fun consumeLoadedAnnualReference() {
    _pendingLoadedReference.value = null
  }

  fun updateProfile(
    fullName: String,
    email: String,
    designation: String,
    schoolName: String,
    kendra: String,
    udiseCode: String,
    talukaDistrict: String,
    academicYear: String,
    defaultClasses: String,
  ) {
    if (fullName.isBlank()) {
      _actionMessage.value = "कृपया शिक्षकाचे पूर्ण नाव प्रविष्ट करा."
      return
    }
    viewModelScope.launch {
      _isBusy.value = true
      val res = repository.updateUserProfile(
        userId = currentUserId,
        fullName = fullName,
        email = email,
        designation = designation,
        schoolName = schoolName,
        kendra = kendra,
        udiseCode = udiseCode,
        talukaDistrict = talukaDistrict,
        academicYear = academicYear,
        defaultClasses = defaultClasses,
      )
      _isBusy.value = false
      _actionMessage.value = res.fold(
        onSuccess = { "प्रोफाइल माहिती क्लाउडवर जतन झाली." },
        onFailure = { toMarathiFirestoreError(it) },
      )
    }
  }

  fun generatePlanWithAi(
    context: Context,
    monthIndex: Int,
    workingDaysRaw: String,
    request: PlannerGenerationRequest,
    isOnline: Boolean,
    onPlanReady: () -> Unit,
  ) {
    _aiGenerationError.value = null
    val validation = PlannerValidator.validateForAiGeneration(
      academicYear = request.academicYear,
      standard = request.standard,
      monthName = request.monthName,
      subjects = request.subjects,
      combinedMode = request.combinedMode,
      schoolName = request.schoolName,
      kendra = request.kendra,
      taluka = request.taluka,
      district = request.district,
      workingDaysRaw = workingDaysRaw,
    )
    if (!validation.isValid) {
      val msg = validation.summaryError ?: "कृपया सर्व आवश्यक माहिती भरा."
      _aiGenerationError.value = msg
      _actionMessage.value = msg
      return
    }
    if (!isOnline) {
      val offlineMsg = "इंटरनेट संपर्क नाही. Gemini AI द्वारे मासिक नियोजन तयार करण्यासाठी इंटरनेट आवश्यक आहे."
      _aiGenerationError.value = offlineMsg
      _actionMessage.value = offlineMsg
      return
    }
    viewModelScope.launch {
      _isBusy.value = true
      val aiResult = MonthlyPlannerAiService.generateMonthlyPlan(context, request)
      aiResult.fold(
        onSuccess = { generated ->
          if (generated.units.isEmpty()) {
            _isBusy.value = false
            val emptyErr = "AI मधून घटक ओळी तयार होऊ शकल्या नाहीत. कृपया संदर्भ माहिती तपासून पुन्हा प्रयत्न करा."
            _aiGenerationError.value = emptyErr
            _actionMessage.value = emptyErr
            return@launch
          }
          val saveRes = repository.createPlanWithEntries(
            userId = currentUserId,
            title = "${request.monthName} ${request.academicYear} - ${request.standard} (${request.subjects.joinToString(", ")})",
            monthIndex = monthIndex,
            monthName = request.monthName,
            academicYear = request.academicYear,
            standard = request.standard,
            subjectsList = request.subjects,
            combinedMode = request.combinedMode,
            schoolName = request.schoolName,
            kendra = request.kendra,
            taluka = request.taluka,
            district = request.district,
            workingDays = request.workingDays,
            workingDaysInfo = generated.workingDaysInfo,
            summaryNote = generated.summaryNote,
            notes = request.workingDaysNotes,
            qualityReport = generated.qualityReport,
            entries = generated.units,
          )
          _isBusy.value = false
          saveRes.fold(
            onSuccess = { newId ->
              _selectedPlanId.value = newId
              _actionMessage.value = "Gemini AI द्वारे ${generated.units.size} घटकांचा १० स्तंभी तक्ता तयार झाला!"
              onPlanReady()
            },
            onFailure = {
              val msg = toMarathiFirestoreError(it)
              _aiGenerationError.value = msg
              _actionMessage.value = msg
            },
          )
        },
        onFailure = { err ->
          _isBusy.value = false
          val msg = err.localizedMessage ?: "AI नियोजन तयार करताना त्रुटी आली."
          _aiGenerationError.value = msg
          _actionMessage.value = msg
        },
      )
    }
  }

  fun refineUnitWithAi(
    plan: MonthlyPlan,
    entry: PlanEntry,
    existingEntries: List<PlanEntry>,
    instruction: String,
    isOnline: Boolean,
    onSuccess: () -> Unit,
  ) {
    _unitRefineError.value = null
    if (!isOnline) {
      val msg = "इंटरनेट संपर्क नाही. घटक सुधारण्यासाठी इंटरनेट आवश्यक आहे. मूळ घटक सुरक्षित आहे."
      _unitRefineError.value = msg
      _actionMessage.value = msg
      return
    }
    viewModelScope.launch {
      _refiningEntryId.value = entry.id
      val result = MonthlyPlannerAiService.refineSingleUnit(
        UnitRefinementRequest(
          plan = plan,
          existingEntry = entry,
          teacherInstruction = instruction,
        )
      )
      result.fold(
        onSuccess = { refinedInput ->
          val saveRes = repository.savePlanEntry(
            userId = currentUserId,
            planId = plan.id,
            entryId = entry.id,
            input = refinedInput,
            existingEntries = existingEntries,
          )
          _refiningEntryId.value = null
          saveRes.fold(
            onSuccess = {
              _actionMessage.value = "'${refinedInput.lessonUnit}' हा घटक AI द्वारे यशस्वीरित्या सुधारला!"
              onSuccess()
            },
            onFailure = { err ->
              val msg = toMarathiFirestoreError(err)
              _unitRefineError.value = msg
              _actionMessage.value = msg
            },
          )
        },
        onFailure = { err ->
          _refiningEntryId.value = null
          val msg = err.localizedMessage ?: "घटक सुधारताना त्रुटी आली. मूळ घटक सुरक्षित आहे."
          _unitRefineError.value = msg
          _actionMessage.value = msg
        },
      )
    }
  }

  fun createManualPlan(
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
    onPlanReady: () -> Unit,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val cleanSubjects = subjects.ifEmpty { listOf("मराठी") }
      val starterEntries = cleanSubjects.map { subj ->
        PlanDraftEntryInput(
          subjectName = subj,
          lessonUnit = "घटक १ - $subj",
          content = "",
          learningOutcomes = "",
          microOutcomes = "",
          teacherGuidedSession = "",
          groupWorkSession = "",
          individualPractice = "",
          materialsAndPrep = "",
          assessment = "",
          parentActivities = "",
        )
      }
      val safeDays = workingDays.coerceIn(0, 31)
      val res = repository.createPlanWithEntries(
        userId = currentUserId,
        title = "$monthName $academicYear - $standard (${cleanSubjects.joinToString(", ")})",
        monthIndex = monthIndex,
        monthName = monthName,
        academicYear = academicYear,
        standard = standard,
        subjectsList = cleanSubjects,
        combinedMode = combinedMode,
        schoolName = schoolName,
        kendra = kendra,
        taluka = taluka,
        district = district,
        workingDays = safeDays,
        workingDaysInfo = "$monthName महिन्याचे $safeDays कामाचे दिवस.",
        summaryNote = "शिक्षकांनी स्वतः तयार केलेले नियोजन.",
        notes = notes,
        qualityReport = QualityReportInput(
          annualPlanProvided = false,
          annualPlanStatus = "मॅन्युअल मसुदा तयार केला आहे.",
          missingInfoNotices = listOf("हा तक्ता मॅन्युअल पद्धतीने तयार केला आहे; आवश्यक असल्यास घटक संपादित करा."),
        ),
        entries = starterEntries,
      )
      _isBusy.value = false
      res.fold(
        onSuccess = { newId ->
          _selectedPlanId.value = newId
          _actionMessage.value = "नवीन १० स्तंभी नियोजन तयार झाले."
          onPlanReady()
        },
        onFailure = { _actionMessage.value = toMarathiFirestoreError(it) },
      )
    }
  }

  fun updatePlanHeader(
    planId: String,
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
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val res = repository.updatePlanHeader(
        userId = currentUserId,
        planId = planId,
        title = title,
        monthIndex = monthIndex,
        monthName = monthName,
        academicYear = academicYear,
        standard = standard,
        subjectsList = subjectsList,
        combinedMode = combinedMode,
        schoolName = schoolName,
        kendra = kendra,
        taluka = taluka,
        district = district,
        workingDays = workingDays,
        notes = notes,
      )
      _isBusy.value = false
      res.fold(
        onSuccess = {
          _actionMessage.value = "पत्रक तपशील अद्ययावत केले."
          onDone()
        },
        onFailure = { _actionMessage.value = toMarathiFirestoreError(it) },
      )
    }
  }

  fun deletePlan(planId: String) {
    viewModelScope.launch {
      _isBusy.value = true
      val res = repository.deleteMonthlyPlan(currentUserId, planId)
      _isBusy.value = false
      res.fold(
        onSuccess = {
          if (_selectedPlanId.value == planId) _selectedPlanId.value = null
          _actionMessage.value = "मासिक नियोजन पत्रक हटवले."
        },
        onFailure = { _actionMessage.value = toMarathiFirestoreError(it) },
      )
    }
  }

  fun updateCellInline(planId: String, entryId: String, fieldKey: String, newValue: String, onDone: () -> Unit) {
    viewModelScope.launch {
      _isBusy.value = true
      val res = repository.updateEntrySingleField(currentUserId, planId, entryId, fieldKey, newValue)
      _isBusy.value = false
      res.fold(
        onSuccess = { onDone() },
        onFailure = { _actionMessage.value = toMarathiFirestoreError(it) },
      )
    }
  }

  fun toggleEntryCompleted(
    planId: String,
    entryId: String,
    completed: Boolean,
    existingEntries: List<PlanEntry>,
  ) {
    viewModelScope.launch {
      val res = repository.toggleEntryCompleted(currentUserId, planId, entryId, completed, existingEntries)
      res.fold(
        onSuccess = {
          _actionMessage.value = if (completed) "घटक पूर्ण म्हणून नोंदवला." else "घटक प्रगतीपथावर म्हणून नोंदवला."
        },
        onFailure = { _actionMessage.value = toMarathiFirestoreError(it) },
      )
    }
  }

  fun saveEntry(
    planId: String,
    entryId: String?,
    input: PlanDraftEntryInput,
    existingEntries: List<PlanEntry>,
    onDone: () -> Unit,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val res = repository.savePlanEntry(currentUserId, planId, entryId, input, existingEntries)
      _isBusy.value = false
      res.fold(
        onSuccess = {
          _actionMessage.value = if (entryId == null) "नवीन ओळ तक्त्यात जोडली." else "घटक तपशील अद्ययावत केला."
          onDone()
        },
        onFailure = { _actionMessage.value = toMarathiFirestoreError(it) },
      )
    }
  }

  fun deleteEntry(planId: String, entryId: String, existingEntries: List<PlanEntry>) {
    if (existingEntries.size <= 1) {
      _actionMessage.value = "तक्त्यातील शेवटची ओळ हटवता येत नाही."
      return
    }
    viewModelScope.launch {
      val res = repository.deletePlanEntry(currentUserId, planId, entryId, existingEntries)
      res.fold(
        onSuccess = { _actionMessage.value = "ओळ तक्त्यातून काढली." },
        onFailure = { _actionMessage.value = toMarathiFirestoreError(it) },
      )
    }
  }

  fun importCsvIntoExistingPlan(context: Context, uri: Uri, planId: String, existingEntries: List<PlanEntry>) {
    viewModelScope.launch {
      _isBusy.value = true
      val parsed = FileImportParser.readAndParseUri(context, uri)
      parsed.fold(
        onSuccess = { imported ->
          val res = repository.importPlanEntries(currentUserId, planId, imported.rows, existingEntries)
          _isBusy.value = false
          res.fold(
            onSuccess = { count -> _actionMessage.value = "${imported.fileName} मधून $count ओळी जोडल्या." },
            onFailure = { _actionMessage.value = toMarathiFirestoreError(it) },
          )
        },
        onFailure = { err ->
          _isBusy.value = false
          _actionMessage.value = err.localizedMessage ?: "फाइल वाचताना त्रुटी आली."
        },
      )
    }
  }

  fun saveAnnualReference(
    refId: String?,
    title: String,
    standard: String,
    subject: String,
    academicYear: String,
    referenceText: String,
    fileName: String,
    onDone: () -> Unit,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val res = repository.saveAnnualReference(
        userId = currentUserId,
        refId = refId,
        title = title,
        standard = standard,
        subject = subject,
        academicYear = academicYear,
        referenceText = referenceText,
        fileName = fileName,
      )
      _isBusy.value = false
      res.fold(
        onSuccess = {
          _actionMessage.value = if (refId.isNullOrBlank()) {
            "नवीन वार्षिक संदर्भ क्लाउडवर जतन झाला."
          } else {
            "वार्षिक संदर्भ अद्ययावत झाला."
          }
          onDone()
        },
        onFailure = { _actionMessage.value = toMarathiFirestoreError(it) },
      )
    }
  }

  fun deleteAnnualReference(refId: String) {
    viewModelScope.launch {
      val res = repository.deleteAnnualReference(currentUserId, refId)
      res.fold(
        onSuccess = { _actionMessage.value = "वार्षिक संदर्भ हटवला." },
        onFailure = { _actionMessage.value = toMarathiFirestoreError(it) },
      )
    }
  }

  fun uploadLocalRefFileToCloud(
    context: Context,
    file: UploadedRefFile,
    onUpdatedPath: (String) -> Unit,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val res = storageRepository.uploadReferenceFile(
        context = context,
        userId = currentUserId,
        uri = file.uri,
        role = file.role,
        explicitFileName = file.fileName,
        explicitMimeType = file.mimeType,
      )
      _isBusy.value = false
      res.fold(
        onSuccess = { meta ->
          _actionMessage.value = "'${meta.fileName}' फाइल सुरक्षितपणे क्लाउड स्टोरेजवर जतन झाली."
          onUpdatedPath(meta.storagePath)
        },
        onFailure = { err ->
          _actionMessage.value = err.localizedMessage ?: "क्लाउडवर अपलोड करताना त्रुटी आली."
        },
      )
    }
  }

  fun uploadUriToReferenceStorage(
    context: Context,
    uri: Uri,
    role: ReferenceFileRole,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val res = storageRepository.uploadReferenceFile(
        context = context,
        userId = currentUserId,
        uri = uri,
        role = role,
      )
      _isBusy.value = false
      res.fold(
        onSuccess = { meta ->
          _actionMessage.value = "'${meta.fileName}' दस्तऐवज क्लाउडवर जतन झाला."
        },
        onFailure = { err ->
          _actionMessage.value = err.localizedMessage ?: "फाइल अपलोड करताना त्रुटी आली."
        },
      )
    }
  }

  fun attachCloudRefToPlanner(
    context: Context,
    fileMeta: ReferenceFileMetadata,
    onReady: (UploadedRefFile) -> Unit,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val res = storageRepository.downloadReferenceToCacheUri(context, currentUserId, fileMeta)
      _isBusy.value = false
      res.fold(
        onSuccess = { cachedUri ->
          onReady(
            UploadedRefFile(
              id = fileMeta.id,
              uri = cachedUri,
              fileName = fileMeta.fileName,
              mimeType = fileMeta.mimeType,
              sizeBytes = fileMeta.sizeBytes,
              role = fileMeta.roleEnum,
              cloudStoragePath = fileMeta.storagePath,
            )
          )
          _actionMessage.value = "'${fileMeta.fileName}' दस्तऐवज नियोजनासाठी जोडला."
        },
        onFailure = { err ->
          _actionMessage.value = err.localizedMessage ?: "क्लाउड दस्तऐवज डाउनलोड करताना त्रुटी आली."
        },
      )
    }
  }

  fun deleteCloudReferenceFile(fileMeta: ReferenceFileMetadata) {
    viewModelScope.launch {
      _isBusy.value = true
      val res = storageRepository.deleteReferenceFile(currentUserId, fileMeta)
      _isBusy.value = false
      res.fold(
        onSuccess = { _actionMessage.value = "संदर्भ दस्तऐवज क्लाउडवरून हटवला." },
        onFailure = { err -> _actionMessage.value = err.localizedMessage ?: "फाइल हटवताना त्रुटी आली." },
      )
    }
  }

  fun exportAndSyncPatrak(
    context: Context,
    plan: MonthlyPlan,
    entries: List<PlanEntry>,
    profile: UserProfile?,
    format: ExportFileFormat,
    selectedSubjectFilter: String = ALL_SUBJECTS_FILTER,
  ) {
    val exportPlan = PatrakFilterHelper.effectiveExportPlan(plan, selectedSubjectFilter)
    val exportEntries = PatrakFilterHelper.filterEntriesBySubject(
      entries = entries,
      selectedSubjectFilter = selectedSubjectFilter,
      fallbackSubject = plan.effectiveSubjects.firstOrNull().orEmpty(),
    )
    if (exportEntries.isEmpty()) {
      _actionMessage.value = "निवडलेल्या विषयासाठी निर्यात करण्याकरिता कोणतेही घटक उपलब्ध नाहीत."
      return
    }
    viewModelScope.launch {
      _isBusy.value = true
      try {
        val csvContent = PatrakExporter.buildCsvContent(exportPlan, exportEntries, profile)
        val file = when (format) {
          ExportFileFormat.PDF -> PatrakExporter.exportPdfFile(context, exportPlan, exportEntries, profile)
          ExportFileFormat.CSV -> PatrakExporter.exportCsvFile(
            context,
            "${exportPlan.monthName}_${exportPlan.academicYear}_${exportPlan.standard}_${exportPlan.subject}",
            csvContent,
          )
          ExportFileFormat.DOC -> PatrakExporter.exportWordDocFile(context, exportPlan, exportEntries, profile)
        }
        val record = GeneratedFileRecord(
          userId = currentUserId,
          planId = exportPlan.id,
          title = file.name,
          fileFormat = format.name,
          monthName = exportPlan.monthName,
          academicYear = exportPlan.academicYear,
          standard = exportPlan.standard,
          subject = exportPlan.subject,
          schoolName = exportPlan.schoolName.ifBlank { profile?.schoolName.orEmpty() },
          teacherName = profile?.fullName.orEmpty(),
          rowCount = exportEntries.size.toLong(),
          csvContent = csvContent,
        )
        repository.saveGeneratedFile(currentUserId, record)
        val mime = when (format) {
          ExportFileFormat.PDF -> "application/pdf"
          ExportFileFormat.CSV -> "text/csv"
          ExportFileFormat.DOC -> "application/msword"
        }
        PatrakExporter.shareExportedFile(context, file, mime, "मासिक नियोजन पत्रक शेअर करा")
        _actionMessage.value = "${format.marathiLabel} तयार करून क्लाउडवर जतन केले."
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Export failed", e)
        _actionMessage.value = "फाइल तयार करताना त्रुटी आली: ${e.localizedMessage ?: "अज्ञात"}"
      } finally {
        _isBusy.value = false
      }
    }
  }

  fun copyPlanToClipboard(
    context: Context,
    plan: MonthlyPlan,
    entries: List<PlanEntry>,
    profile: UserProfile?,
    selectedSubjectFilter: String = ALL_SUBJECTS_FILTER,
  ) {
    val exportPlan = PatrakFilterHelper.effectiveExportPlan(plan, selectedSubjectFilter)
    val exportEntries = PatrakFilterHelper.filterEntriesBySubject(
      entries = entries,
      selectedSubjectFilter = selectedSubjectFilter,
      fallbackSubject = plan.effectiveSubjects.firstOrNull().orEmpty(),
    )
    if (exportEntries.isEmpty()) {
      _actionMessage.value = "निवडलेल्या विषयासाठी कॉपी करण्याकरिता कोणतेही घटक नाहीत."
      return
    }
    PatrakExporter.copyPlanTextToClipboard(context, exportPlan, exportEntries, profile)
    val scopeNote = if (selectedSubjectFilter != ALL_SUBJECTS_FILTER) " ($selectedSubjectFilter)" else ""
    _actionMessage.value = "नियोजन मजकूर$scopeNote क्लिपबोर्डवर कॉपी झाला."
  }

  fun reExportCloudFile(context: Context, record: GeneratedFileRecord) {
    viewModelScope.launch {
      _isBusy.value = true
      try {
        val file = PatrakExporter.exportFromRecord(context, record)
        val mime = when (record.formatEnum) {
          ExportFileFormat.PDF -> "application/pdf"
          ExportFileFormat.CSV -> "text/csv"
          ExportFileFormat.DOC -> "application/msword"
        }
        PatrakExporter.shareExportedFile(context, file, mime, "क्लाउड फाइल उघडा किंवा शेअर करा")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "Re-export failed", e)
        _actionMessage.value = "फाइल उघडताना त्रुटी आली: ${e.localizedMessage ?: "अज्ञात"}"
      } finally {
        _isBusy.value = false
      }
    }
  }

  fun deleteCloudFile(fileId: String) {
    viewModelScope.launch {
      val res = repository.deleteGeneratedFile(currentUserId, fileId)
      res.fold(
        onSuccess = { _actionMessage.value = "फाइल नोंद काढून टाकली." },
        onFailure = { _actionMessage.value = toMarathiFirestoreError(it) },
      )
    }
  }

  private companion object {
    const val TAG = "PatrakVM"
    const val STOP_TIMEOUT_MILLIS = 5000L
  }
}
