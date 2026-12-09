package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.PatrakRepository
import com.example.data.firebase.toMarathiFirestoreError
import com.example.data.model.ExportFileFormat
import com.example.data.model.GeneratedFileRecord
import com.example.data.model.MonthlyPlan
import com.example.data.model.PlanEntry
import com.example.data.model.UserProfile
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
  private val currentUserId: String,
) : ViewModel() {

  private val _selectedPlanId = MutableStateFlow<String?>(null)
  val selectedPlanId: StateFlow<String?> = _selectedPlanId.asStateFlow()

  private val _actionMessage = MutableStateFlow<String?>(null)
  val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

  private val _isBusy = MutableStateFlow(false)
  val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

  val profileState: StateFlow<UiState<UserProfile?>> =
    repository.observeUserProfile(currentUserId)
      .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
          .filterIsInstance<FirebaseFirestoreException>()
          .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing user profile", rootError)
        emit(UiState.Error(toMarathiFirestoreError(rootError)))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
      )

  val plansState: StateFlow<UiState<List<MonthlyPlan>>> =
    repository.observeMonthlyPlans(currentUserId)
      .map<List<MonthlyPlan>, UiState<List<MonthlyPlan>>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
          .filterIsInstance<FirebaseFirestoreException>()
          .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing monthly plans", rootError)
        emit(UiState.Error(toMarathiFirestoreError(rootError)))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
      )

  val filesState: StateFlow<UiState<List<GeneratedFileRecord>>> =
    repository.observeGeneratedFiles(currentUserId)
      .map<List<GeneratedFileRecord>, UiState<List<GeneratedFileRecord>>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
          .filterIsInstance<FirebaseFirestoreException>()
          .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing generated files", rootError)
        emit(UiState.Error(toMarathiFirestoreError(rootError)))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
      )

  val activeEntriesState: StateFlow<UiState<List<PlanEntry>>> =
    _selectedPlanId.flatMapLatest { planId ->
      if (planId.isNullOrBlank()) {
        flowOf(UiState.Success(emptyList()))
      } else {
        repository.observePlanEntries(currentUserId, planId)
          .map<List<PlanEntry>, UiState<List<PlanEntry>>> { UiState.Success(it) }
          .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing plan entries", rootError)
            emit(UiState.Error(toMarathiFirestoreError(rootError)))
          }
      }
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
      initialValue = UiState.Loading,
    )

  fun ensureProfileInitialized(user: FirebaseUser) {
    viewModelScope.launch {
      repository.ensureUserProfile(user)
    }
  }

  fun openPlan(planId: String) {
    _selectedPlanId.value = planId
  }

  fun closePlan() {
    _selectedPlanId.value = null
  }

  fun clearActionMessage() {
    _actionMessage.value = null
  }

  fun updateProfile(
    fullName: String,
    email: String,
    designation: String,
    schoolName: String,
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
        udiseCode = udiseCode,
        talukaDistrict = talukaDistrict,
        academicYear = academicYear,
        defaultClasses = defaultClasses,
      )
      _isBusy.value = false
      _actionMessage.value = res.fold(
        onSuccess = { "प्रोफाइल माहिती सुरक्षितपणे क्लाउडवर जतन झाली." },
        onFailure = { toMarathiFirestoreError(it) },
      )
    }
  }

  fun createPlan(
    title: String,
    monthIndex: Int,
    monthName: String,
    academicYear: String,
    standard: String,
    subject: String,
    workingDays: Int,
    notes: String,
    onCreated: (String) -> Unit,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val res = repository.createMonthlyPlan(
        userId = currentUserId,
        title = title,
        monthIndex = monthIndex,
        monthName = monthName,
        academicYear = academicYear,
        standard = standard,
        subject = subject,
        workingDays = workingDays,
        notes = notes,
      )
      _isBusy.value = false
      res.fold(
        onSuccess = { newId ->
          _actionMessage.value = "नवीन मासिक नियोजन तयार झाले."
          _selectedPlanId.value = newId
          onCreated(newId)
        },
        onFailure = { _actionMessage.value = toMarathiFirestoreError(it) },
      )
    }
  }

  fun updatePlanMetadata(
    planId: String,
    title: String,
    monthIndex: Int,
    monthName: String,
    academicYear: String,
    standard: String,
    subject: String,
    workingDays: Int,
    notes: String,
    onDone: () -> Unit,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val res = repository.updateMonthlyPlan(
        userId = currentUserId,
        planId = planId,
        title = title,
        monthIndex = monthIndex,
        monthName = monthName,
        academicYear = academicYear,
        standard = standard,
        subject = subject,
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

  fun deletePlan(planId: String, onDeleted: () -> Unit) {
    viewModelScope.launch {
      _isBusy.value = true
      val res = repository.deleteMonthlyPlan(currentUserId, planId)
      _isBusy.value = false
      res.fold(
        onSuccess = {
          if (_selectedPlanId.value == planId) _selectedPlanId.value = null
          _actionMessage.value = "मासिक नियोजन पत्रक हटवले."
          onDeleted()
        },
        onFailure = { _actionMessage.value = toMarathiFirestoreError(it) },
      )
    }
  }

  fun saveEntry(
    planId: String,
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
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val res = repository.savePlanEntry(
        userId = currentUserId,
        planId = planId,
        entryId = entryId,
        weekLabel = weekLabel,
        unitName = unitName,
        subUnit = subUnit,
        learningOutcomes = learningOutcomes,
        teachingMethod = teachingMethod,
        teachingAids = teachingAids,
        evaluationMethod = evaluationMethod,
        homeworkActivity = homeworkActivity,
        periodsCount = periodsCount,
        completed = completed,
        existingEntries = existingEntries,
      )
      _isBusy.value = false
      res.fold(
        onSuccess = {
          _actionMessage.value = if (entryId == null) "नवीन घटक जोडला." else "घटक अद्ययावत केला."
          onDone()
        },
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
      val res = repository.toggleEntryCompleted(
        userId = currentUserId,
        planId = planId,
        entryId = entryId,
        completed = completed,
        existingEntries = existingEntries,
      )
      res.onFailure { _actionMessage.value = toMarathiFirestoreError(it) }
    }
  }

  fun deleteEntry(planId: String, entryId: String, existingEntries: List<PlanEntry>) {
    viewModelScope.launch {
      val res = repository.deletePlanEntry(currentUserId, planId, entryId, existingEntries)
      res.fold(
        onSuccess = { _actionMessage.value = "घटक काढून टाकला." },
        onFailure = { _actionMessage.value = toMarathiFirestoreError(it) },
      )
    }
  }

  fun importFileIntoExistingPlan(
    context: Context,
    uri: android.net.Uri,
    planId: String,
    existingEntries: List<PlanEntry>,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val parsed = com.example.export.FileImportParser.readAndParseUri(context, uri)
      parsed.fold(
        onSuccess = { imported ->
          val res = repository.importPlanEntries(currentUserId, planId, imported.rows, existingEntries)
          _isBusy.value = false
          res.fold(
            onSuccess = { count ->
              _actionMessage.value = "${imported.fileName} मधून $count नोंदी पत्रकात जोडल्या."
            },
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

  fun createPlanFromUploadedFile(
    context: Context,
    uri: android.net.Uri,
    monthIndex: Int,
    monthName: String,
    academicYear: String,
    standard: String,
    subject: String,
    workingDays: Int,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      val parsed = com.example.export.FileImportParser.readAndParseUri(context, uri)
      parsed.fold(
        onSuccess = { imported ->
          val cleanTitle = "${monthName} ${academicYear} - ${standard} (${subject})".take(150)
          val createRes = repository.createMonthlyPlan(
            userId = currentUserId,
            title = cleanTitle,
            monthIndex = monthIndex,
            monthName = monthName,
            academicYear = academicYear,
            standard = standard,
            subject = subject,
            workingDays = workingDays,
            notes = "अपलोड फाइल: ${imported.fileName}",
          )
          createRes.fold(
            onSuccess = { newPlanId ->
              val importRes = repository.importPlanEntries(
                currentUserId,
                newPlanId,
                imported.rows,
                emptyList(),
              )
              _isBusy.value = false
              _selectedPlanId.value = newPlanId
              importRes.fold(
                onSuccess = { count ->
                  _actionMessage.value = "${imported.fileName} मधून $count नोंदींसह मासिक अहवाल तयार झाला."
                },
                onFailure = { _actionMessage.value = toMarathiFirestoreError(it) },
              )
            },
            onFailure = { err ->
              _isBusy.value = false
              _actionMessage.value = toMarathiFirestoreError(err)
            },
          )
        },
        onFailure = { err ->
          _isBusy.value = false
          _actionMessage.value = err.localizedMessage ?: "फाइल वाचताना त्रुटी आली."
        },
      )
    }
  }

  fun exportAndSyncPatrak(
    context: Context,
    plan: MonthlyPlan,
    entries: List<PlanEntry>,
    profile: UserProfile?,
    format: ExportFileFormat,
  ) {
    viewModelScope.launch {
      _isBusy.value = true
      try {
        val csvContent = PatrakExporter.buildCsvContent(plan, entries, profile)
        val file = when (format) {
          ExportFileFormat.PDF -> PatrakExporter.exportPdfFile(context, plan, entries, profile)
          ExportFileFormat.CSV -> PatrakExporter.exportCsvFile(
            context,
            "${plan.monthName}_${plan.academicYear}_${plan.standard}_${plan.subject}",
            csvContent,
          )
        }
        val record = GeneratedFileRecord(
          userId = currentUserId,
          planId = plan.id,
          title = file.name,
          fileFormat = format.name,
          monthName = plan.monthName,
          academicYear = plan.academicYear,
          standard = plan.standard,
          subject = plan.subject,
          schoolName = profile?.schoolName.orEmpty(),
          teacherName = profile?.fullName.orEmpty(),
          rowCount = entries.size.toLong(),
          csvContent = csvContent,
        )
        val saveRes = repository.saveGeneratedFile(currentUserId, record)
        saveRes.onFailure {
          Log.w(TAG, "Cloud save of file record failed: ${it.message}")
        }
        val mime = if (format == ExportFileFormat.PDF) "application/pdf" else "text/csv"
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

  fun reExportCloudFile(context: Context, record: GeneratedFileRecord) {
    viewModelScope.launch {
      _isBusy.value = true
      try {
        val file = PatrakExporter.exportFromRecord(context, record)
        val mime = if (record.fileFormat == ExportFileFormat.PDF.name) "application/pdf" else "text/csv"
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
