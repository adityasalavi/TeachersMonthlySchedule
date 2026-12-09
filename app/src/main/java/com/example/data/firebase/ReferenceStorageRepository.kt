package com.example.data.firebase

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.R
import com.example.data.model.MAX_REFERENCE_FILE_BYTES
import com.example.data.model.PlannerValidator
import com.example.data.model.ReferenceFileMetadata
import com.example.data.model.ReferenceFileRole
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.storage
import com.google.firebase.storage.storageMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

class ReferenceStorageRepository(
  private val db: FirebaseFirestore,
  private val storage: FirebaseStorage = Firebase.storage,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("कृपया संदर्भ फाइल्स जतन करण्यासाठी Google खात्याने लॉगिन करा.")
  }

  private fun metadataCollection(uid: String) =
    db.collection("users").document(uid).collection("reference_files")

  fun observeReferenceFiles(userId: String): Flow<List<ReferenceFileMetadata>> = flow {
    if (userId.isBlank()) {
      emit(emptyList())
      return@flow
    }
    val colRef = metadataCollection(userId)
    emitAll(
      colRef.snapshots()
        .map { snapshot ->
          snapshot.toObjects(ReferenceFileMetadata::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }
        .catch { error ->
          val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          throw error
        }
    )
  }

  suspend fun uploadReferenceFile(
    context: Context,
    userId: String,
    uri: Uri,
    role: ReferenceFileRole,
    explicitFileName: String? = null,
    explicitMimeType: String? = null,
  ): Result<ReferenceFileMetadata> {
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }

      val resolved = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var fileName = explicitFileName?.takeIf { it.isNotBlank() } ?: "reference_file"
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
          if (cursor.moveToFirst()) {
            val nIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            val sIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (nIdx >= 0 && explicitFileName.isNullOrBlank()) {
              fileName = cursor.getString(nIdx) ?: fileName
            }
            if (sIdx >= 0 && !cursor.isNull(sIdx)) {
              size = cursor.getLong(sIdx)
            }
          }
        }
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: byteArrayOf()
        if (size <= 0L) size = bytes.size.toLong()
        val mime = explicitMimeType?.takeIf { it.isNotBlank() }
          ?: resolver.getType(uri)
          ?: guessMimeFromName(fileName)
        Triple(fileName, mime, bytes)
      }

      val (fileName, mimeType, bytes) = resolved
      val validationError = PlannerValidator.validateReferenceFile(
        fileName = fileName,
        mimeType = mimeType,
        sizeBytes = bytes.size.toLong(),
      )
      if (validationError != null) {
        return Result.failure(IllegalArgumentException(validationError))
      }

      val cleanExt = fileName.substringAfterLast('.', "").lowercase()
        .replace(Regex("[^a-z0-9]"), "")
        .take(8)
      val fileId = buildString {
        append("ref_")
        append(UUID.randomUUID().toString().replace("-", "").take(16))
        if (cleanExt.isNotEmpty()) append("_").append(cleanExt)
      }
      val storagePath = "users/$uid/references/$fileId"

      val metadata = storageMetadata {
        contentType = mimeType
      }
      storage.reference.child(storagePath).putBytes(bytes, metadata).await()

      val docRef = metadataCollection(uid).document(fileId)
      docRef.set(
        mapOf(
          "userId" to uid,
          "fileName" to fileName.take(200),
          "mimeType" to mimeType.take(120),
          "sizeBytes" to bytes.size.toLong(),
          "role" to role.name,
          "storagePath" to storagePath,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      ).await()

      Result.success(
        ReferenceFileMetadata(
          id = fileId,
          userId = uid,
          fileName = fileName,
          mimeType = mimeType,
          sizeBytes = bytes.size.toLong(),
          role = role.name,
          storagePath = storagePath,
        )
      )
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(IllegalStateException(toMarathiStorageError(e)))
    }
  }

  suspend fun downloadReferenceToCacheUri(
    context: Context,
    userId: String,
    fileMeta: ReferenceFileMetadata,
  ): Result<Uri> {
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }
      require(fileMeta.storagePath.startsWith("users/$uid/references/")) {
        "अवैध फाइल मार्ग."
      }
      val bytes = storage.reference
        .child(fileMeta.storagePath)
        .getBytes(MAX_REFERENCE_FILE_BYTES)
        .await()

      val safeName = fileMeta.fileName.replace(Regex("[^a-zA-Z0-9._\\-]"), "_")
        .ifBlank { "reference_doc" }
      val cachedFile = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "cloud_refs").apply { mkdirs() }
        val target = File(dir, "${fileMeta.id}_$safeName")
        FileOutputStream(target).use { it.write(bytes) }
        target
      }
      Result.success(Uri.fromFile(cachedFile))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(IllegalStateException(toMarathiStorageError(e)))
    }
  }

  suspend fun deleteReferenceFile(
    userId: String,
    fileMeta: ReferenceFileMetadata,
  ): Result<Unit> {
    return try {
      val uid = requireUserId()
      check(uid == userId) { "लॉगिन खाते बदलले आहे." }

      if (fileMeta.storagePath.startsWith("users/$uid/references/")) {
        try {
          storage.reference.child(fileMeta.storagePath).delete().await()
        } catch (e: StorageException) {
          // If object is already missing in Storage, still clean up Firestore metadata
          if (e.errorCode != StorageException.ERROR_OBJECT_NOT_FOUND) throw e
        }
      }
      metadataCollection(uid).document(fileMeta.id).delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Result.failure(IllegalStateException(toMarathiStorageError(e)))
    }
  }

  private fun guessMimeFromName(name: String): String = when {
    name.endsWith(".pdf", true) -> "application/pdf"
    name.endsWith(".png", true) -> "image/png"
    name.endsWith(".jpg", true) || name.endsWith(".jpeg", true) -> "image/jpeg"
    name.endsWith(".webp", true) -> "image/webp"
    name.endsWith(".csv", true) -> "text/csv"
    name.endsWith(".md", true) -> "text/markdown"
    else -> "text/plain"
  }

  private fun toMarathiStorageError(e: Exception): String {
    if (e is StorageException) {
      return when (e.errorCode) {
        StorageException.ERROR_OBJECT_NOT_FOUND ->
          "ही फाइल क्लाउड स्टोरेजमध्ये सापडली नाही (हटवली गेली असावी)."
        StorageException.ERROR_NOT_AUTHENTICATED,
        StorageException.ERROR_NOT_AUTHORIZED ->
          "Firebase Storage परवानगी नाकारली आहे. कृपया पुन्हा लॉगिन करा किंवा Storage Rules तपासा."
        StorageException.ERROR_QUOTA_EXCEEDED ->
          "Firebase Storage कोटा मर्यादा पूर्ण झाली आहे."
        else ->
          "क्लाउड फाइल प्रक्रिया अयशस्वी झाली: ${e.localizedMessage ?: "नेटवर्क किंवा Storage सेटअप तपासा."}"
      }
    }
    return when {
      e.message?.contains("Storage", ignoreCase = true) == true ->
        "Firebase Storage अद्याप सक्रिय नसल्याचे दिसते किंवा फाइल वाचता आली नाही: ${e.localizedMessage}"
      else -> e.localizedMessage ?: "क्लाउड फाइल हाताळताना त्रुटी आली."
    }
  }
}
