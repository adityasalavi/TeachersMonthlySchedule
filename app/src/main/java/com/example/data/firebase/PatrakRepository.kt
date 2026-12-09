package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.AnnualReference
import com.example.data.model.GeneratedFileRecord
import com.example.data.model.MonthlyPlan
import com.example.data.model.PlanEntry
import com.example.data.model.PlanStatus
import com.example.data.model.UserProfile
import com.example.data.model.VerificationCheckItem
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class PlanDraftEntryInput(
  val subjectName: String,
  val lessonUnit: String,
  val content: String,
  val learningOutcomes: String,
  val microOutcomes: String,
  val teacherGuidedSession: String,
  val groupWorkSession: String,
  val individualPractice: String,
  val materialsAndPrep: String,
  val assessment: String,
  val parentActivities: String,
  val periodsCount: Int = 4,
  val completed: Boolean = false,
)

data class QualityReportInput(
  val annualPlanProvided: Boolean = false,
  val annualPlanStatus: String = "",
  val sourcePriorityUsed: List<String> = emptyList(),
  val discrepancies: List<String> = emptyList(),
  val missingInfoNotices: List<String> = emptyList(),
  val verificationChecklist: List<String> = emptyList(),
  val verificationChecklistItems: List<VerificationCheckItem> = emptyList(),
)

class PatrakRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("कृपया पुढे जाण्यापूर्वी Google खात्याने लॉगिन करा.")
  }

  private fun userDocRef(uid: String) = db.collection("users").document(uid)
  private fun plansCollection(uid: String) = userDocRef(uid).collection("monthly_plans")
  private fun entriesCollection(uid: String, planId: String) =
    plansCollection(uid).document(planId).collection("entries")
  private fun annualRefsCollection(uid: String) = userDocRef(uid).collection("annual_references")
  private fun filesCollection(uid: String) = userDocRef(uid).collection("generated_files")

  fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
    if (userId.isBlank()) {
      emit(null)
      return@flow
    }
    val docRef = userDocRef(userId)
    emitAll(
      docRef.snapshots()
        .map { snapshot ->
          if (snapshot.exists()) {
            snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          } else null
        }
        .catch { error -> handleFlowError(error, OperationType.GET, docRef.path, userId) }
    )
  }

  suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
    val uid = user.uid
    val path = "users/$uid"
    return try {
      check(requireUserId() == uid) { "लॉगिन खाते बदलले आहे." }
      val docRef = userDocRef(uid)
      if (!docRef.get().await().exists()) {
        val displayName = user.displayName?.trim().takeUnless { it.isNullOrBlank() } ?: "शिक्षक"
        docRef.set(
          mapOf(
            "userId" to uid,
            "fullName" to displayName.take(100),
            "email" to user.email?.trim().orEmpty().take(150),
            "designation" to "उपशिक्षक",
            "schoolName" to "",
            "kendra" to "",
            "udiseCode" to "",
            "talukaDistrict" to "",
            "academicYear" to "२०२६-२७",
            "defaultClasses" to "",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun updateUserProfile(
    userId: String,
    fullName: String,
    email: String,
    designation: String,
    schoolName: String,
    kendra: String,
    udiseCode: String,
    talukaDistrict: String,
    academicYear: String,
    defaultClasses: String,
  ): Result<Unit> {
    val path = "users/$userId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }
      val cleanName = fullName.trim()
      require(cleanName.isNotEmpty() && cleanName.length <= 100) {
        "कृपया वैध पूर्ण नाव प्रविष्ट करा."
      }
      val docRef = userDocRef(uid)
      val fields = mapOf(
        "fullName" to cleanName,
        "email" to email.trim().take(150),
        "designation" to designation.trim().take(80),
        "schoolName" to schoolName.trim().take(150),
        "kendra" to kendra.trim().take(100),
        "udiseCode" to udiseCode.trim().take(30),
        "talukaDistrict" to talukaDistrict.trim().take(100),
        "academicYear" to academicYear.trim().take(30),
        "defaultClasses" to defaultClasses.trim().take(100),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      if (docRef.get().await().exists()) {
        docRef.update(fields).await()
      } else {
        docRef.set(fields + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  fun observeMonthlyPlans(userId: String): Flow<List<MonthlyPlan>> = flow {
    if (userId.isBlank()) {
      emit(emptyList())
      return@flow
    }
    val colRef = plansCollection(userId)
    emitAll(
      colRef.snapshots()
        .map { snapshot ->
          snapshot.toObjects(MonthlyPlan::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
        }
        .catch { error -> handleFlowError(error, OperationType.LIST, colRef.path, userId) }
    )
  }

  suspend fun createPlanWithEntries(
    userId: String,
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
    workingDaysInfo: String,
    summaryNote: String,
    notes: String,
    qualityReport: QualityReportInput,
    entries: List<PlanDraftEntryInput>,
  ): Result<String> {
    var path = "users/$userId/monthly_plans"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }
      val cleanSubjects = subjectsList.map { it.trim() }.filter { it.isNotBlank() }.take(20)
      val subjectSummary = cleanSubjects.joinToString(", ").ifBlank { "मराठी" }.take(200)
      val cleanTitle = title.trim().ifBlank { "$monthName $academicYear - $standard ($subjectSummary)" }.take(150)
      require(monthIndex in 1..12) { "महिना अवैध आहे." }
      require(workingDays in 0..31) { "कामाचे दिवस ० ते ३१ दरम्यान असावेत." }

      val planRef = plansCollection(uid).document()
      path = planRef.path
      val safeEntries = entries.take(200)
      val totalCount = safeEntries.size.toLong()
      val doneCount = safeEntries.count { it.completed }.toLong()
      val initialStatus = when {
        totalCount == 0L -> PlanStatus.DRAFT.name
        doneCount == totalCount -> PlanStatus.COMPLETED.name
        else -> PlanStatus.IN_PROGRESS.name
      }

      val planPayload = mapOf(
        "userId" to uid,
        "title" to cleanTitle,
        "monthIndex" to monthIndex.toLong(),
        "monthName" to monthName.trim().take(40),
        "academicYear" to academicYear.trim().ifBlank { "२०२६-२७" }.take(30),
        "standard" to standard.trim().take(50),
        "subject" to subjectSummary,
        "subjectsList" to cleanSubjects,
        "combinedMode" to combinedMode,
        "schoolName" to schoolName.trim().take(150),
        "kendra" to kendra.trim().take(100),
        "taluka" to taluka.trim().take(100),
        "district" to district.trim().take(100),
        "workingDays" to workingDays.toLong(),
        "workingDaysInfo" to workingDaysInfo.trim().take(1000),
        "summaryNote" to summaryNote.trim().take(2000),
        "status" to initialStatus,
        "totalEntries" to totalCount,
        "completedEntries" to doneCount,
        "notes" to notes.trim().take(2000),
        "annualPlanProvided" to qualityReport.annualPlanProvided,
        "annualPlanStatus" to qualityReport.annualPlanStatus.trim().take(500),
        "sourcePriorityUsed" to qualityReport.sourcePriorityUsed.take(20).map { it.take(150) },
        "discrepancies" to qualityReport.discrepancies.take(30).map { it.take(250) },
        "missingInfoNotices" to qualityReport.missingInfoNotices.take(30).map { it.take(250) },
        "verificationChecklist" to qualityReport.verificationChecklist.take(30).map { it.take(250) },
        "verificationChecklistItems" to qualityReport.verificationChecklistItems.take(30).map { item ->
          mapOf(
            "criterion" to item.criterion.trim().take(250),
            "passed" to item.passed,
            "note" to item.note.trim().take(500),
          )
        },
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      planRef.set(planPayload).await()

      if (safeEntries.isNotEmpty()) {
        val colRef = entriesCollection(uid, planRef.id)
        safeEntries.chunked(400).forEachIndexed { chunkIdx, chunk ->
          val batch = db.batch()
          chunk.forEachIndexed { localIdx, item ->
            val orderIdx = (chunkIdx * 400 + localIdx).toLong().coerceIn(0L, 500L)
            val entryRef = colRef.document()
            batch.set(entryRef, buildEntryCreateMap(uid, planRef.id, item, orderIdx))
          }
          batch.commit().await()
        }
      }
      Result.success(planRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun updatePlanHeader(
    userId: String,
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
  ): Result<Unit> {
    val path = "users/$userId/monthly_plans/$planId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }
      val cleanSubjects = subjectsList.map { it.trim() }.filter { it.isNotBlank() }.take(20)
      val subjectSummary = cleanSubjects.joinToString(", ").ifBlank { "मराठी" }.take(200)
      val cleanTitle = title.trim().ifBlank { "$monthName $academicYear - $standard ($subjectSummary)" }.take(150)

      plansCollection(uid).document(planId).update(
        mapOf(
          "title" to cleanTitle,
          "monthIndex" to monthIndex.toLong(),
          "monthName" to monthName.trim().take(40),
          "academicYear" to academicYear.trim().take(30),
          "standard" to standard.trim().take(50),
          "subject" to subjectSummary,
          "subjectsList" to cleanSubjects,
          "combinedMode" to combinedMode,
          "schoolName" to schoolName.trim().take(150),
          "kendra" to kendra.trim().take(100),
          "taluka" to taluka.trim().take(100),
          "district" to district.trim().take(100),
          "workingDays" to workingDays.coerceIn(0, 31).toLong(),
          "notes" to notes.trim().take(2000),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteMonthlyPlan(userId: String, planId: String): Result<Unit> {
    val path = "users/$userId/monthly_plans/$planId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }
      val entriesSnap = entriesCollection(uid, planId).get().await()
      val batch = db.batch()
      for (doc in entriesSnap.documents) batch.delete(doc.reference)
      batch.delete(plansCollection(uid).document(planId))
      batch.commit().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  fun observePlanEntries(userId: String, planId: String): Flow<List<PlanEntry>> = flow {
    if (userId.isBlank() || planId.isBlank()) {
      emit(emptyList())
      return@flow
    }
    val colRef = entriesCollection(userId, planId)
    emitAll(
      colRef.orderBy("orderIndex", Query.Direction.ASCENDING)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(PlanEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        .catch { error -> handleFlowError(error, OperationType.LIST, colRef.path, userId) }
    )
  }

  suspend fun savePlanEntry(
    userId: String,
    planId: String,
    entryId: String?,
    input: PlanDraftEntryInput,
    existingEntries: List<PlanEntry>,
  ): Result<Unit> {
    val basePath = "users/$userId/monthly_plans/$planId/entries"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }
      val cleanUnit = input.lessonUnit.trim().ifBlank { "नवीन घटक" }.take(200)
      val safeInput = input.copy(lessonUnit = cleanUnit)
      val colRef = entriesCollection(uid, planId)
      val isCreate = entryId.isNullOrBlank()
      val targetRef = if (isCreate) colRef.document() else colRef.document(entryId!!)
      val orderIdx = if (isCreate) {
        ((existingEntries.maxOfOrNull { it.orderIndex } ?: -1L) + 1L).coerceIn(0L, 500L)
      } else {
        (existingEntries.firstOrNull { it.id == entryId }?.orderIndex ?: 0L).coerceIn(0L, 500L)
      }

      if (isCreate) {
        targetRef.set(buildEntryCreateMap(uid, planId, safeInput, orderIdx)).await()
      } else {
        targetRef.update(buildEntryUpdateMap(safeInput, orderIdx)).await()
      }

      val updatedList = if (isCreate) {
        existingEntries + PlanEntry(id = targetRef.id, completed = input.completed)
      } else {
        existingEntries.map { if (it.id == entryId) it.copy(completed = input.completed) else it }
      }
      syncPlanCounters(uid, planId, updatedList)
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, basePath)
      Result.failure(e)
    }
  }

  suspend fun updateEntrySingleField(
    userId: String,
    planId: String,
    entryId: String,
    fieldKey: String,
    newValue: String,
  ): Result<Unit> {
    val path = "users/$userId/monthly_plans/$planId/entries/$entryId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }
      val maxLen = when (fieldKey) {
        "subjectName" -> 120
        "lessonUnit", "unitName" -> 200
        "teacherGuidedSession", "groupWorkSession", "individualPractice" -> 1200
        else -> 1000
      }
      val clean = newValue.trim().take(maxLen)
      val updates = mutableMapOf<String, Any>(
        fieldKey to clean,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      if (fieldKey == "lessonUnit") {
        updates["unitName"] = clean.ifBlank { "घटक" }
        updates["lessonUnit"] = clean.ifBlank { "घटक" }
      }
      entriesCollection(uid, planId).document(entryId).update(updates).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun toggleEntryCompleted(
    userId: String,
    planId: String,
    entryId: String,
    completed: Boolean,
    existingEntries: List<PlanEntry>,
  ): Result<Unit> {
    val path = "users/$userId/monthly_plans/$planId/entries/$entryId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }
      entriesCollection(uid, planId).document(entryId).update(
        mapOf(
          "completed" to completed,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      val updatedList = existingEntries.map {
        if (it.id == entryId) it.copy(completed = completed) else it
      }
      syncPlanCounters(uid, planId, updatedList)
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deletePlanEntry(
    userId: String,
    planId: String,
    entryId: String,
    existingEntries: List<PlanEntry>,
  ): Result<Unit> {
    if (existingEntries.size <= 1) {
      return Result.failure(IllegalStateException("तक्त्यातील शेवटची ओळ हटवता येत नाही."))
    }
    val path = "users/$userId/monthly_plans/$planId/entries/$entryId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }
      entriesCollection(uid, planId).document(entryId).delete().await()
      syncPlanCounters(uid, planId, existingEntries.filterNot { it.id == entryId })
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  suspend fun importPlanEntries(
    userId: String,
    planId: String,
    drafts: List<com.example.export.ImportedRowDraft>,
    existingEntries: List<PlanEntry>,
  ): Result<Int> {
    val basePath = "users/$userId/monthly_plans/$planId/entries"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }
      val maxNew = (200 - existingEntries.size).coerceAtLeast(0)
      val toImport = drafts.take(maxNew)
      if (toImport.isEmpty()) return Result.success(0)

      val colRef = entriesCollection(uid, planId)
      var nextOrder = (existingEntries.maxOfOrNull { it.orderIndex } ?: -1L) + 1L
      val createdEntries = mutableListOf<PlanEntry>()

      toImport.chunked(400).forEach { chunk ->
        val batch = db.batch()
        for (draft in chunk) {
          val docRef = colRef.document()
          val orderVal = nextOrder.coerceIn(0L, 500L)
          nextOrder++
          val mapped = PlanDraftEntryInput(
            subjectName = "",
            lessonUnit = draft.unitName,
            content = draft.subUnit,
            learningOutcomes = draft.learningOutcomes,
            microOutcomes = "",
            teacherGuidedSession = draft.teachingMethod,
            groupWorkSession = "",
            individualPractice = draft.homeworkActivity,
            materialsAndPrep = draft.teachingAids,
            assessment = draft.evaluationMethod,
            parentActivities = "",
            periodsCount = draft.periodsCount,
            completed = draft.completed,
          )
          batch.set(docRef, buildEntryCreateMap(uid, planId, mapped, orderVal))
          createdEntries.add(PlanEntry(id = docRef.id, completed = draft.completed))
        }
        batch.commit().await()
      }
      syncPlanCounters(uid, planId, existingEntries + createdEntries)
      Result.success(createdEntries.size)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, basePath)
      Result.failure(e)
    }
  }

  private suspend fun syncPlanCounters(uid: String, planId: String, entries: List<PlanEntry>) {
    val total = entries.size.toLong().coerceIn(0L, 200L)
    val done = entries.count { it.completed }.toLong().coerceIn(0L, 200L)
    val status = when {
      total == 0L -> PlanStatus.DRAFT.name
      done == total -> PlanStatus.COMPLETED.name
      else -> PlanStatus.IN_PROGRESS.name
    }
    plansCollection(uid).document(planId).update(
      mapOf(
        "totalEntries" to total,
        "completedEntries" to done,
        "status" to status,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
    ).await()
  }

  fun observeAnnualReferences(userId: String): Flow<List<AnnualReference>> = flow {
    if (userId.isBlank()) {
      emit(emptyList())
      return@flow
    }
    val colRef = annualRefsCollection(userId)
    emitAll(
      colRef.snapshots()
        .map { snapshot ->
          snapshot.toObjects(AnnualReference::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
        }
        .catch { error -> handleFlowError(error, OperationType.LIST, colRef.path, userId) }
    )
  }

  suspend fun saveAnnualReference(
    userId: String,
    refId: String?,
    title: String,
    standard: String,
    subject: String,
    academicYear: String,
    referenceText: String,
    fileName: String,
  ): Result<Unit> {
    val basePath = "users/$userId/annual_references"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }
      val cleanTitle = title.trim()
      val cleanText = referenceText.trim()
      require(cleanTitle.isNotEmpty() && cleanTitle.length <= 150) { "संदर्भाचे शीर्षक आवश्यक आहे." }
      require(cleanText.isNotEmpty() && cleanText.length <= 40000) { "संदर्भ मजकूर आवश्यक आहे." }

      val colRef = annualRefsCollection(uid)
      if (refId.isNullOrBlank()) {
        colRef.document().set(
          mapOf(
            "userId" to uid,
            "title" to cleanTitle,
            "standard" to standard.trim().take(50),
            "subject" to subject.trim().take(100),
            "academicYear" to academicYear.trim().ifBlank { "२०२६-२७" }.take(30),
            "referenceText" to cleanText,
            "fileName" to fileName.trim().take(150),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      } else {
        colRef.document(refId).update(
          mapOf(
            "title" to cleanTitle,
            "standard" to standard.trim().take(50),
            "subject" to subject.trim().take(100),
            "academicYear" to academicYear.trim().ifBlank { "२०२६-२७" }.take(30),
            "referenceText" to cleanText,
            "fileName" to fileName.trim().take(150),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, basePath)
      Result.failure(e)
    }
  }

  suspend fun deleteAnnualReference(userId: String, refId: String): Result<Unit> {
    val path = "users/$userId/annual_references/$refId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }
      annualRefsCollection(uid).document(refId).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  fun observeGeneratedFiles(userId: String): Flow<List<GeneratedFileRecord>> = flow {
    if (userId.isBlank()) {
      emit(emptyList())
      return@flow
    }
    val colRef = filesCollection(userId)
    emitAll(
      colRef.snapshots()
        .map { snapshot ->
          snapshot.toObjects(GeneratedFileRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .catch { error -> handleFlowError(error, OperationType.LIST, colRef.path, userId) }
    )
  }

  suspend fun saveGeneratedFile(userId: String, record: GeneratedFileRecord): Result<String> {
    var path = "users/$userId/generated_files"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }
      val docRef = filesCollection(uid).document()
      path = docRef.path
      docRef.set(
        mapOf(
          "userId" to uid,
          "planId" to record.planId.take(128),
          "title" to record.title.take(180),
          "fileFormat" to record.fileFormat,
          "monthName" to record.monthName.take(40),
          "academicYear" to record.academicYear.take(30),
          "standard" to record.standard.take(50),
          "subject" to record.subject.take(200),
          "schoolName" to record.schoolName.take(150),
          "teacherName" to record.teacherName.take(100),
          "rowCount" to record.rowCount.coerceIn(0L, 200L),
          "csvContent" to record.csvContent.take(250000),
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()
      Result.success(docRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun deleteGeneratedFile(userId: String, fileId: String): Result<Unit> {
    val path = "users/$userId/generated_files/$fileId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }
      filesCollection(uid).document(fileId).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }

  private fun buildEntryCreateMap(
    uid: String,
    planId: String,
    input: PlanDraftEntryInput,
    orderIdx: Long,
  ): Map<String, Any> = mapOf(
    "userId" to uid,
    "planId" to planId,
    "createdAt" to FieldValue.serverTimestamp(),
  ) + buildEntryUpdateMap(input, orderIdx)

  private fun buildEntryUpdateMap(
    input: PlanDraftEntryInput,
    orderIdx: Long,
  ): Map<String, Any> {
    val unitClean = input.lessonUnit.trim().ifBlank { "घटक" }.take(200)
    return mapOf(
      "subjectName" to input.subjectName.trim().take(120),
      "lessonUnit" to unitClean,
      "unitName" to unitClean,
      "content" to input.content.trim().take(1000),
      "learningOutcomes" to input.learningOutcomes.trim().take(1000),
      "microOutcomes" to input.microOutcomes.trim().take(1000),
      "teacherGuidedSession" to input.teacherGuidedSession.trim().take(1200),
      "groupWorkSession" to input.groupWorkSession.trim().take(1200),
      "individualPractice" to input.individualPractice.trim().take(1200),
      "materialsAndPrep" to input.materialsAndPrep.trim().take(1000),
      "assessment" to input.assessment.trim().take(1000),
      "parentActivities" to input.parentActivities.trim().take(1000),
      "periodsCount" to input.periodsCount.coerceIn(0, 100).toLong(),
      "completed" to input.completed,
      "orderIndex" to orderIdx,
      "updatedAt" to FieldValue.serverTimestamp(),
    )
  }

  private fun handleFlowError(
    error: Throwable,
    op: OperationType,
    path: String,
    userId: String,
  ): Nothing {
    val firestoreError = generateSequence(error) { it.cause }
      .filterIsInstance<FirebaseFirestoreException>()
      .firstOrNull()
    if (firestoreError == null && error is CancellationException) throw error
    val exceptionToLog = firestoreError ?: (error as? Exception)
    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
      handleFirestoreError(exceptionToLog, op, path)
    }
    throw error
  }
}
