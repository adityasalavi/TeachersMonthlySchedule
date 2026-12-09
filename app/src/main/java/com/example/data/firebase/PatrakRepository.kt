package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.GeneratedFileRecord
import com.example.data.model.MonthlyPlan
import com.example.data.model.PlanEntry
import com.example.data.model.PlanStatus
import com.example.data.model.UserProfile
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
            snapshot.toObject(
              UserProfile::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
          } else {
            null
          }
        }
        .catch { error ->
          val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path)
          }
          throw error
        }
    )
  }

  suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
    val uid = user.uid
    val path = "users/$uid"
    return try {
      val currentUid = requireUserId()
      check(currentUid == uid) { "लॉगिन खाते बदलले आहे." }
      val docRef = userDocRef(uid)
      val existing = docRef.get().await()
      if (!existing.exists()) {
        val displayName = user.displayName?.trim().takeUnless { it.isNullOrBlank() } ?: "शिक्षक"
        val email = user.email?.trim().orEmpty()
        val payload = mapOf(
          "userId" to uid,
          "fullName" to displayName.take(100),
          "email" to email.take(150),
          "designation" to "उपशिक्षक",
          "schoolName" to "",
          "udiseCode" to "",
          "talukaDistrict" to "",
          "academicYear" to "२०२६-२७",
          "defaultClasses" to "",
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
        docRef.set(payload).await()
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
        "कृपया वैध पूर्ण नाव प्रविष्ट करा (१ ते १०० अक्षरे)."
      }
      val docRef = userDocRef(uid)
      val snap = docRef.get().await()
      if (snap.exists()) {
        docRef.update(
          mapOf(
            "fullName" to cleanName,
            "email" to email.trim().take(150),
            "designation" to designation.trim().take(80),
            "schoolName" to schoolName.trim().take(150),
            "udiseCode" to udiseCode.trim().take(30),
            "talukaDistrict" to talukaDistrict.trim().take(100),
            "academicYear" to academicYear.trim().take(30),
            "defaultClasses" to defaultClasses.trim().take(100),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      } else {
        docRef.set(
          mapOf(
            "userId" to uid,
            "fullName" to cleanName,
            "email" to email.trim().take(150),
            "designation" to designation.trim().take(80),
            "schoolName" to schoolName.trim().take(150),
            "udiseCode" to udiseCode.trim().take(30),
            "talukaDistrict" to talukaDistrict.trim().take(100),
            "academicYear" to academicYear.trim().take(30),
            "defaultClasses" to defaultClasses.trim().take(100),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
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
          snapshot.toObjects(
            MonthlyPlan::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
          ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
        }
        .catch { error ->
          val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, colRef.path)
          }
          throw error
        }
    )
  }

  suspend fun createMonthlyPlan(
    userId: String,
    title: String,
    monthIndex: Int,
    monthName: String,
    academicYear: String,
    standard: String,
    subject: String,
    workingDays: Int,
    notes: String,
  ): Result<String> {
    var path = "users/$userId/monthly_plans"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }
      val cleanTitle = title.trim()
      require(cleanTitle.isNotEmpty() && cleanTitle.length <= 150) { "नियोजनाचे शीर्षक आवश्यक आहे." }
      require(monthIndex in 1..12) { "महिना अवैध आहे." }
      require(workingDays in 0..31) { "कामाचे दिवस ० ते ३१ दरम्यान असावेत." }

      val docRef = plansCollection(uid).document()
      path = docRef.path
      val payload = mapOf(
        "userId" to uid,
        "title" to cleanTitle,
        "monthIndex" to monthIndex.toLong(),
        "monthName" to monthName.trim().take(40),
        "academicYear" to academicYear.trim().take(30),
        "standard" to standard.trim().take(50),
        "subject" to subject.trim().take(80),
        "workingDays" to workingDays.toLong(),
        "status" to PlanStatus.DRAFT.name,
        "totalEntries" to 0L,
        "completedEntries" to 0L,
        "notes" to notes.trim().take(1000),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      docRef.set(payload).await()
      Result.success(docRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  suspend fun updateMonthlyPlan(
    userId: String,
    planId: String,
    title: String,
    monthIndex: Int,
    monthName: String,
    academicYear: String,
    standard: String,
    subject: String,
    workingDays: Int,
    notes: String,
  ): Result<Unit> {
    val path = "users/$userId/monthly_plans/$planId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }
      require(planId.isNotBlank()) { "पत्रक आयडी अवैध आहे." }
      val cleanTitle = title.trim()
      require(cleanTitle.isNotEmpty() && cleanTitle.length <= 150) { "शीर्षक आवश्यक आहे." }
      require(monthIndex in 1..12) { "महिना अवैध आहे." }
      require(workingDays in 0..31) { "कामाचे दिवस ० ते ३१ दरम्यान असावेत." }

      plansCollection(uid).document(planId).update(
        mapOf(
          "title" to cleanTitle,
          "monthIndex" to monthIndex.toLong(),
          "monthName" to monthName.trim().take(40),
          "academicYear" to academicYear.trim().take(30),
          "standard" to standard.trim().take(50),
          "subject" to subject.trim().take(80),
          "workingDays" to workingDays.toLong(),
          "notes" to notes.trim().take(1000),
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
      require(planId.isNotBlank()) { "पत्रक आयडी अवैध आहे." }
      val entriesSnap = entriesCollection(uid, planId).get().await()
      val batch = db.batch()
      for (doc in entriesSnap.documents) {
        batch.delete(doc.reference)
      }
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
          snapshot.toObjects(
            PlanEntry::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
          )
        }
        .catch { error ->
          val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, colRef.path)
          }
          throw error
        }
    )
  }

  suspend fun savePlanEntry(
    userId: String,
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
  ): Result<Unit> {
    val basePath = "users/$userId/monthly_plans/$planId/entries"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }
      require(planId.isNotBlank()) { "पत्रक आयडी अवैध आहे." }
      val cleanUnit = unitName.trim()
      require(cleanUnit.isNotEmpty() && cleanUnit.length <= 200) {
        "घटक / पाठाचे नाव आवश्यक आहे."
      }
      require(periodsCount in 0..100) { "तासिका संख्या ० ते १०० दरम्यान असावी." }

      val colRef = entriesCollection(uid, planId)
      val isCreate = entryId.isNullOrBlank()
      val targetRef = if (isCreate) colRef.document() else colRef.document(entryId!!)
      val orderIdx = if (isCreate) {
        (existingEntries.maxOfOrNull { it.orderIndex } ?: -1L) + 1L
      } else {
        existingEntries.firstOrNull { it.id == entryId }?.orderIndex ?: 0L
      }

      if (isCreate) {
        targetRef.set(
          mapOf(
            "userId" to uid,
            "planId" to planId,
            "weekLabel" to weekLabel.trim().ifEmpty { "आठवडा १" }.take(40),
            "unitName" to cleanUnit,
            "subUnit" to subUnit.trim().take(300),
            "learningOutcomes" to learningOutcomes.trim().take(600),
            "teachingMethod" to teachingMethod.trim().take(300),
            "teachingAids" to teachingAids.trim().take(300),
            "evaluationMethod" to evaluationMethod.trim().take(300),
            "homeworkActivity" to homeworkActivity.trim().take(400),
            "periodsCount" to periodsCount.toLong(),
            "completed" to completed,
            "orderIndex" to orderIdx.coerceIn(0L, 500L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      } else {
        targetRef.update(
          mapOf(
            "weekLabel" to weekLabel.trim().ifEmpty { "आठवडा १" }.take(40),
            "unitName" to cleanUnit,
            "subUnit" to subUnit.trim().take(300),
            "learningOutcomes" to learningOutcomes.trim().take(600),
            "teachingMethod" to teachingMethod.trim().take(300),
            "teachingAids" to teachingAids.trim().take(300),
            "evaluationMethod" to evaluationMethod.trim().take(300),
            "homeworkActivity" to homeworkActivity.trim().take(400),
            "periodsCount" to periodsCount.toLong(),
            "completed" to completed,
            "orderIndex" to orderIdx.coerceIn(0L, 500L),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      }

      val updatedList = if (isCreate) {
        existingEntries + PlanEntry(id = targetRef.id, completed = completed)
      } else {
        existingEntries.map { if (it.id == entryId) it.copy(completed = completed) else it }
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
    val path = "users/$userId/monthly_plans/$planId/entries/$entryId"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }
      entriesCollection(uid, planId).document(entryId).delete().await()
      val remaining = existingEntries.filterNot { it.id == entryId }
      syncPlanCounters(uid, planId, remaining)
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
      require(planId.isNotBlank()) { "पत्रक आयडी अवैध आहे." }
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
          batch.set(
            docRef,
            mapOf(
              "userId" to uid,
              "planId" to planId,
              "weekLabel" to draft.weekLabel.trim().ifEmpty { "आठवडा १" }.take(40),
              "unitName" to draft.unitName.trim().ifEmpty { "घटक" }.take(200),
              "subUnit" to draft.subUnit.trim().take(300),
              "learningOutcomes" to draft.learningOutcomes.trim().take(600),
              "teachingMethod" to draft.teachingMethod.trim().take(300),
              "teachingAids" to draft.teachingAids.trim().take(300),
              "evaluationMethod" to draft.evaluationMethod.trim().take(300),
              "homeworkActivity" to draft.homeworkActivity.trim().take(400),
              "periodsCount" to draft.periodsCount.coerceIn(0, 100).toLong(),
              "completed" to draft.completed,
              "orderIndex" to orderVal,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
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

  private suspend fun syncPlanCounters(
    uid: String,
    planId: String,
    entries: List<PlanEntry>,
  ) {
    val total = entries.size.toLong().coerceIn(0L, 200L)
    val done = entries.count { it.completed }.toLong().coerceIn(0L, 200L)
    val newStatus = when {
      total == 0L -> PlanStatus.DRAFT.name
      done == total -> PlanStatus.COMPLETED.name
      else -> PlanStatus.IN_PROGRESS.name
    }
    plansCollection(uid).document(planId).update(
      mapOf(
        "totalEntries" to total,
        "completedEntries" to done,
        "status" to newStatus,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
    ).await()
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
          snapshot.toObjects(
            GeneratedFileRecord::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
          ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .catch { error ->
          val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, colRef.path)
          }
          throw error
        }
    )
  }

  suspend fun saveGeneratedFile(
    userId: String,
    record: GeneratedFileRecord,
  ): Result<String> {
    var path = "users/$userId/generated_files"
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }
      val docRef = filesCollection(uid).document()
      path = docRef.path
      val payload = mapOf(
        "userId" to uid,
        "planId" to record.planId.take(128),
        "title" to record.title.take(180),
        "fileFormat" to record.fileFormat,
        "monthName" to record.monthName.take(40),
        "academicYear" to record.academicYear.take(30),
        "standard" to record.standard.take(50),
        "subject" to record.subject.take(80),
        "schoolName" to record.schoolName.take(150),
        "teacherName" to record.teacherName.take(100),
        "rowCount" to record.rowCount.coerceIn(0L, 200L),
        "csvContent" to record.csvContent.take(250000),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      docRef.set(payload).await()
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
      require(fileId.isNotBlank()) { "फाइल आयडी अवैध आहे." }
      filesCollection(uid).document(fileId).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, path)
      Result.failure(e)
    }
  }
}
