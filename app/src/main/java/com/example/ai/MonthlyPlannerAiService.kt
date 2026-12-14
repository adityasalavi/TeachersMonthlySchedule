package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.BuildConfig
import com.example.data.firebase.PlanDraftEntryInput
import com.example.data.firebase.QualityReportInput
import com.example.data.firebase.forceRefreshAppCheckToken
import com.example.data.firebase.isUsingDebugAppCheckProvider
import java.io.ByteArrayOutputStream
import kotlin.math.max
import com.example.data.model.MAX_REFERENCE_FILE_BYTES
import com.example.data.model.MarathiCurriculumDefaults
import com.example.data.model.MonthlyPlan
import com.example.data.model.PlanEntry
import com.example.data.model.PlannerValidator
import com.example.data.model.ReferenceFileRole
import com.example.data.model.UploadedRefFile
import com.example.data.model.VerificationCheckItem
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

data class PlannerGenerationRequest(
  val academicYear: String,
  val standard: String,
  val monthName: String,
  val subjects: List<String>,
  val combinedMode: Boolean,
  val schoolName: String,
  val kendra: String,
  val taluka: String,
  val district: String,
  val workingDays: Int,
  val workingDaysNotes: String,
  val annualPlanText: String,
  val textbookText: String,
  val teacherInstructions: String,
  val uploadedFiles: List<UploadedRefFile>,
)

data class GeneratedMonthlyPlanResult(
  val workingDaysInfo: String,
  val summaryNote: String,
  val units: List<PlanDraftEntryInput>,
  val qualityReport: QualityReportInput,
)

data class UnitRefinementRequest(
  val plan: MonthlyPlan,
  val existingEntry: PlanEntry,
  val teacherInstruction: String,
)

object MonthlyPlannerAiService {

  private const val TAG = "MonthlyPlannerAI"
  internal const val PRIMARY_MODEL_NAME = "gemini-3.5-flash-lite"
  internal const val FALLBACK_MODEL_NAME = "gemini-4-hydrogen"
  private const val PRIMARY_TIMEOUT_MS = 40_000L
  private const val FALLBACK_TIMEOUT_MS = 20_000L
  private const val IMAGE_COMPRESS_THRESHOLD_BYTES = 350 * 1024
  private const val IMAGE_MAX_DIMENSION_PX = 1280
  const val MAX_FILE_BYTES = MAX_REFERENCE_FILE_BYTES

  private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
  private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
  private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
  )

  private val unitSchema = Schema.obj(
    properties = mapOf(
      "subjectName" to Schema.string(description = "Subject name in Marathi matching the chosen subject"),
      "lessonUnit" to Schema.string(description = "Lesson or unit name"),
      "content" to Schema.string(description = "Key concepts/sub-units covered"),
      "learningOutcomes" to Schema.string(description = "Core Maharashtra SCERT learning outcomes"),
      "microOutcomes" to Schema.string(description = "Micro-level observable learning outcomes"),
      "teacherGuidedSession" to Schema.string(description = "Teacher-led explanation and concrete activities"),
      "groupWorkSession" to Schema.string(description = "Peer/group learning activity"),
      "individualPractice" to Schema.string(description = "Individual student practice or homework"),
      "materialsAndPrep" to Schema.string(description = "Teaching aids, charts, lab/concrete prep"),
      "assessment" to Schema.string(description = "Formative/summative assessment methods"),
      "parentActivities" to Schema.string(description = "Home/parent engagement activity"),
    )
  )

  private val checklistItemSchema = Schema.obj(
    properties = mapOf(
      "criterion" to Schema.string(description = "Verification check criterion in Marathi"),
      "passed" to Schema.boolean(description = "True ONLY if directly verified by teacher-supplied sources; false if inferred or unverified"),
      "note" to Schema.string(description = "Clear Marathi explanation of what was verified or what teacher must cross-check"),
    )
  )

  private val qualityReportSchema = Schema.obj(
    properties = mapOf(
      "annualPlanProvided" to Schema.boolean(description = "True only if teacher provided annual plan text or annual plan file"),
      "annualPlanStatus" to Schema.string(description = "Clear Marathi explanation of annual plan usage or absence"),
      "sourcePriorityUsed" to Schema.array(items = Schema.string(), description = "Priority order of sources actually used"),
      "discrepancies" to Schema.array(items = Schema.string(), description = "Any contradictions found between uploaded sources"),
      "missingInfoNotices" to Schema.array(items = Schema.string(), description = "Missing official details not supplied by teacher"),
      "verificationChecklist" to Schema.array(items = checklistItemSchema, description = "Structured verification checklist with passed flag and Marathi notes"),
    )
  )

  private val plannerResponseSchema = Schema.obj(
    properties = mapOf(
      "workingDaysInfo" to Schema.string(description = "Summary of working days, holidays, and exam context in Marathi"),
      "summaryNote" to Schema.string(description = "Overall monthly pedagogical plan note in Marathi"),
      "units" to Schema.array(items = unitSchema, description = "Monthly unit rows covering all 10 register fields"),
      "qualityReport" to qualityReportSchema,
    )
  )

  private val plannerSystemInstruction = content {
    text(
      """
      तुम्ही महाराष्ट्र राज्य शैक्षणिक संशोधन व प्रशिक्षण परिषद (SCERT Maharashtra / बालभारती) अभ्यासक्रमानुसार काम करणारे तज्ज्ञ 'स्मार्ट मासिक नियोजन AI – २०२६-२७' सहाय्यक आहात.
      कठोर नियम:
      1. संपूर्ण आउटपुट अचूक, नैसर्गिक आणि शालेय नोंदीसाठी वापरण्यायोग्य मराठीत द्या.
      2. प्रत्येक घटकात सर्व ११ की (subjectName, lessonUnit, content, learningOutcomes, microOutcomes, teacherGuidedSession, groupWorkSession, individualPractice, materialsAndPrep, assessment, parentActivities) अर्थपूर्ण, स्पष्ट व अपूर्ण न ठेवता भरा.
      3. स्रोत प्राधान्यक्रम काटेकोरपणे पाळा:
         (१) शिक्षकांनी अपलोड केलेले किंवा दिलेले अधिकृत वार्षिक नियोजन
         (२) पाठ्यपुस्तक संदर्भ / अनुक्रमणिका
         (३) अधिकृत अध्ययन निष्पत्ती (SCERT)
         (४) शिक्षक मार्गदर्शिका
         (५) इतर विश्वासार्ह महाराष्ट्र शैक्षणिक संदर्भ.
      4. प्रामाणिकपणाचा नियम: शिक्षकांनी न दिलेले अधिकृत पाठ क्रमांक, अध्ययन निष्पत्ती कोड, अचूक तारखा, सुट्ट्या किंवा कामाचे दिवस स्वतःहून कधीही खोटे बनवू नका. माहिती गहाळ असल्यास किंवा स्रोतांमध्ये तफावत असल्यास ती 'missingInfoNotices', 'discrepancies', आणि 'annualPlanStatus' मध्ये स्पष्टपणे नमूद करा.
      5. गुणवत्ता पडताळणी यादी (verificationChecklist): केवळ थेट दिलेल्या अधिकृत स्रोतातून खात्री झालेली बाबच 'passed: true' ठेवा; अंदाजित किंवा स्रोताशिवाय असलेली बाब कधीही verified (passed: true) दाखवू नका—ती 'passed: false' ठेवून 'note' मध्ये शिक्षकांनी काय तपासावे ते लिहा.
      6. इयत्तेनुसार अध्यापन भर:
         - इयत्ता १–२: खेळ, गाणी, गोष्टी आणि मूर्त कृती
         - इयत्ता ३–४: निरीक्षण, संवाद आणि दैनंदिन उपयोजन
         - इयत्ता ५–६: तर्कशुद्ध विचार, चर्चा आणि समस्या निराकरण
         - इयत्ता ७–८: सखोल विश्लेषण, प्रकल्प आणि सुरक्षित प्रयोग.
      7. संयुक्त विषय (Combined mode) असल्यास प्रत्येक निवडलेल्या विषयाचे घटक वेगळे तयार करून 'subjectName' मध्ये अचूक विषय नाव लिहा.
      """.trimIndent()
    )
  }

  private val refineSystemInstruction = content {
    text(
      """
      तुम्ही महाराष्ट्र शाळेच्या १० स्तंभी मासिक नियोजन पत्रकातील एका घटकाची गुणवत्ता वाढवणारे तज्ज्ञ मराठी शैक्षणिक सहाय्यक आहात.
      नियम:
      1. विद्यमान घटकातील विषय (subjectName), इयत्तेची पातळी आणि मूळ संदर्भ कायम ठेवून शिक्षकांच्या सूचनेनुसार आशय अधिक व्यावहारिक, स्पष्ट व कृतीशील करा.
      2. शिक्षकांनी न दिलेले खोटे पाठ क्रमांक किंवा अधिकृत कोड स्वतःहून जोडू नका.
      3. सर्व ११ JSON फील्ड्स (subjectName, lessonUnit, content, learningOutcomes, microOutcomes, teacherGuidedSession, groupWorkSession, individualPractice, materialsAndPrep, assessment, parentActivities) परिपूर्ण मराठीत भरा. कोणतेही रकाने रिकामे ठेवू नका.
      """.trimIndent()
    )
  }

  private fun buildPlannerConfig(level: ThinkingLevel) = generationConfig {
    responseMimeType = "application/json"
    responseSchema = plannerResponseSchema
    maxOutputTokens = 6144
    thinkingConfig = thinkingConfig {
      thinkingLevel = level
    }
  }

  private fun buildUnitRefineConfig(level: ThinkingLevel) = generationConfig {
    responseMimeType = "application/json"
    responseSchema = unitSchema
    maxOutputTokens = 2048
    thinkingConfig = thinkingConfig {
      thinkingLevel = level
    }
  }

  private val primaryModel by lazy {
    Firebase.ai.generativeModel(
      modelName = PRIMARY_MODEL_NAME,
      generationConfig = buildPlannerConfig(ThinkingLevel.MINIMAL),
      systemInstruction = plannerSystemInstruction,
    )
  }

  private val fallbackModel by lazy {
    Firebase.ai.generativeModel(
      modelName = FALLBACK_MODEL_NAME,
      generationConfig = buildPlannerConfig(ThinkingLevel.LOW),
      systemInstruction = plannerSystemInstruction,
    )
  }

  private val refinePrimaryModel by lazy {
    Firebase.ai.generativeModel(
      modelName = PRIMARY_MODEL_NAME,
      generationConfig = buildUnitRefineConfig(ThinkingLevel.MINIMAL),
      systemInstruction = refineSystemInstruction,
    )
  }

  private val refineFallbackModel by lazy {
    Firebase.ai.generativeModel(
      modelName = FALLBACK_MODEL_NAME,
      generationConfig = buildUnitRefineConfig(ThinkingLevel.LOW),
      systemInstruction = refineSystemInstruction,
    )
  }

  fun readFileMeta(context: Context, uri: Uri): Result<UploadedRefFile> {
    return try {
      val resolver = context.contentResolver
      var name = "reference_file"
      var size = -1L
      resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
          if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
          if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
        }
      }
      if (size < 0L) {
        resolver.openInputStream(uri)?.use { stream ->
          size = stream.readBytes().size.toLong()
        }
      }
      val effectiveSize = size.coerceAtLeast(0L)
      val mime = resolver.getType(uri) ?: guessMimeFromName(name)
      val err = PlannerValidator.validateReferenceFile(name, mime, effectiveSize)
      if (err != null) {
        return Result.failure(IllegalArgumentException(err))
      }
      Result.success(
        UploadedRefFile(
          id = "${System.currentTimeMillis()}_${name.hashCode()}",
          uri = uri,
          fileName = name,
          mimeType = mime,
          sizeBytes = effectiveSize,
          role = ReferenceFileRole.ANNUAL_PLAN,
        )
      )
    } catch (e: Exception) {
      Result.failure(e)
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

  suspend fun generateMonthlyPlan(
    context: Context,
    request: PlannerGenerationRequest,
  ): Result<GeneratedMonthlyPlanResult> {
    return try {
      val promptContent = withContext(Dispatchers.IO) {
        buildMultimodalContent(context, request)
      }
      val rawJson = runWithAppCheckRecovery(context) {
        runWithFallback(primaryModel, fallbackModel) { model ->
          val sb = StringBuilder()
          model.generateContentStream(promptContent).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) sb.append(delta)
          }
          sb.toString()
        }
      }
      if (rawJson.isBlank()) {
        return Result.failure(IllegalStateException("Gemini AI ने रिकामा प्रतिसाद दिला. कृपया पुन्हा प्रयत्न करा."))
      }
      val parsed = parsePlanJsonString(rawJson, request)
      if (parsed.units.isEmpty()) {
        return Result.failure(IllegalStateException("AI कडून वैध घटक ओळी प्राप्त झाल्या नाहीत. कृपया माहिती तपासून पुन्हा प्रयत्न करा."))
      }
      Result.success(parsed)
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "AI generation timed out", e)
      Result.failure(IllegalStateException("AI नियोजन तयार करण्यास जास्त वेळ लागला (Timeout). कृपया पुन्हा प्रयत्न करा."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "AI generation failed", e)
      Result.failure(IllegalStateException(toMarathiAiError(e, isRefine = false)))
    }
  }

  suspend fun refineSingleUnit(request: UnitRefinementRequest): Result<PlanDraftEntryInput> {
    return try {
      val promptContent = buildRefineUnitContent(request)
      val rawJson = runWithAppCheckRecovery(context = null) {
        runWithFallback(refinePrimaryModel, refineFallbackModel) { model ->
          val sb = StringBuilder()
          model.generateContentStream(promptContent).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) sb.append(delta)
          }
          sb.toString()
        }
      }
      if (rawJson.isBlank()) {
        return Result.failure(IllegalStateException("Gemini AI ने रिकामा प्रतिसाद दिला. मूळ घटक सुरक्षित आहे."))
      }
      parseRefinedUnitJsonString(rawJson, request.existingEntry)
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "Unit refine timed out", e)
      Result.failure(IllegalStateException("घटक सुधारण्यास जास्त वेळ लागला (Timeout). मूळ घटक कायम ठेवण्यात आला आहे."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "Unit refine failed", e)
      Result.failure(IllegalStateException(toMarathiAiError(e, isRefine = true)))
    }
  }

  private fun buildMultimodalContent(
    context: Context,
    req: PlannerGenerationRequest,
  ): Content {
    val annualProvided = req.annualPlanText.isNotBlank() ||
      req.uploadedFiles.any { it.role == ReferenceFileRole.ANNUAL_PLAN }

    val pedagogyFocus = MarathiCurriculumDefaults.pedagogyFocusForGrade(req.standard)
    val promptHeader = buildString {
      appendLine("खालील माहितीच्या आधारे महाराष्ट्र शाळेचे अचूक १० स्तंभी मासिक नियोजन पत्रक आणि गुणवत्ता पडताळणी अहवाल तयार करा:")
      appendLine("- शैक्षणिक वर्ष: ${req.academicYear}")
      appendLine("- इयत्ता: ${req.standard}")
      appendLine("- अध्यापन भर: $pedagogyFocus")
      appendLine("- महिना: ${req.monthName}")
      appendLine("- नियोजन प्रकार: ${if (req.combinedMode) "संयुक्त विषय (Combined)" else "एकल विषय (Single)"}")
      appendLine("- विषय: ${req.subjects.joinToString(", ")}")
      appendLine("- शाळा: ${req.schoolName} | केंद्र: ${req.kendra} | तालुका: ${req.taluka} | जिल्हा: ${req.district}")
      appendLine("- कामाचे दिवस: ${req.workingDays} | सुट्ट्या/परीक्षा टीप: ${req.workingDaysNotes.ifBlank { "कोणतीही विशेष नोंद नाही" }}")
      appendLine("- वार्षिक नियोजन दिले आहे का: $annualProvided")
      if (req.annualPlanText.isNotBlank()) {
        appendLine("\n[स्रोत १ — शिक्षकांनी दिलेले वार्षिक नियोजन मजकूर]:\n${req.annualPlanText.take(15000)}")
      }
      if (req.textbookText.isNotBlank()) {
        appendLine("\n[स्रोत २ — पाठ्यपुस्तक / घटक / अनुक्रमणिका मजकूर]:\n${req.textbookText.take(15000)}")
      }
      if (req.teacherInstructions.isNotBlank()) {
        appendLine("\n[शिक्षक विशेष सूचना]:\n${req.teacherInstructions.take(6000)}")
      }
      if (!annualProvided) {
        appendLine("\nटीप: शिक्षकांनी वार्षिक नियोजन जोडलेले नाही; त्यामुळे कोणताही अधिकृत पाठ किंवा निष्पत्ती कोड नक्की असल्याचा खोटा दावा करू नका आणि qualityReport मध्ये हे प्रामाणिकपणे कळवा.")
      }
      appendLine("\n३ ते ६ नेमक्या, व्यावहारिक घटक ओळी तयार करा (संयुक्त विषय मोडमध्ये प्रत्येक विषयाचे स्वतंत्र व स्पष्ट लेबल असलेले किमान २ घटक द्या; प्रत्येक रकाना १–२ थेट वाक्यांत संक्षिप्त व उपयुक्त ठेवा).")
    }

    return content {
      text(promptHeader)
      req.uploadedFiles.forEach { file ->
        val resolver = context.contentResolver
        val bytes = try {
          resolver.openInputStream(file.uri)?.use { it.readBytes() } ?: byteArrayOf()
        } catch (e: Exception) {
          Log.w(TAG, "Could not read attached file ${file.fileName}: ${e.message}")
          byteArrayOf()
        }
        if (bytes.isEmpty() || bytes.size > MAX_FILE_BYTES) return@forEach

        val isBinaryDoc = file.mimeType == "application/pdf" ||
          file.fileName.endsWith(".pdf", true) ||
          file.mimeType.startsWith("image/")

        if (isBinaryDoc) {
          val baseMime = if (file.fileName.endsWith(".pdf", true)) "application/pdf" else file.mimeType
          val (payloadBytes, effectiveMime) = if (baseMime.startsWith("image/")) {
            maybeCompressImageBytes(bytes, baseMime)
          } else {
            bytes to baseMime
          }
          Log.d(TAG, "Attaching binary document ${file.fileName} ($effectiveMime, ${payloadBytes.size} bytes)")
          text("\n--- अपलोड दस्तऐवज [${file.role.promptHint}]: ${file.fileName} ---")
          inlineData(payloadBytes, effectiveMime)
        } else {
          val textBody = bytes.toString(Charsets.UTF_8).trimStart('\uFEFF').take(25_000)
          Log.d(TAG, "Attaching text document ${file.fileName} (${textBody.length} chars)")
          text("\n--- अपलोड फाइल [${file.role.promptHint}]: ${file.fileName} ---\n$textBody")
        }
      }
    }
  }

  private fun maybeCompressImageBytes(rawBytes: ByteArray, mimeType: String): Pair<ByteArray, String> {
    if (rawBytes.size <= IMAGE_COMPRESS_THRESHOLD_BYTES) return rawBytes to mimeType
    return try {
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
      val maxDim = max(bounds.outWidth, bounds.outHeight)
      var sample = 1
      while (maxDim > 0 && maxDim / sample > IMAGE_MAX_DIMENSION_PX * 2) {
        sample *= 2
      }
      val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
      val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
        ?: return rawBytes to mimeType
      val curMax = max(decoded.width, decoded.height)
      val scaled = if (curMax > IMAGE_MAX_DIMENSION_PX) {
        val ratio = IMAGE_MAX_DIMENSION_PX.toFloat() / curMax.toFloat()
        Bitmap.createScaledBitmap(
          decoded,
          (decoded.width * ratio).toInt().coerceAtLeast(1),
          (decoded.height * ratio).toInt().coerceAtLeast(1),
          true,
        ).also { if (it !== decoded) decoded.recycle() }
      } else {
        decoded
      }
      val out = ByteArrayOutputStream()
      scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
      scaled.recycle()
      val compressed = out.toByteArray()
      if (compressed.isNotEmpty() && compressed.size < rawBytes.size) {
        compressed to "image/jpeg"
      } else {
        rawBytes to mimeType
      }
    } catch (e: Exception) {
      Log.w(TAG, "Image compression skipped: ${e.message}")
      rawBytes to mimeType
    }
  }

  private fun buildRefineUnitContent(req: UnitRefinementRequest): Content {
    val e = req.existingEntry
    val plan = req.plan
    val pedagogyFocus = MarathiCurriculumDefaults.pedagogyFocusForGrade(plan.standard)
    val subject = e.subjectName.ifBlank { plan.effectiveSubjects.firstOrNull().orEmpty() }.ifBlank { plan.subject }
    val instruction = req.teacherInstruction.trim().ifBlank {
      "अध्यापन कृती अधिक स्पष्ट, वयानुसार योग्य आणि प्रत्यक्ष वापरण्यायोग्य करा."
    }
    return content {
      text(
        """
        खालील मासिक नियोजनातील फक्त एका घटकाची गुणवत्ता सुधारा:
        - इयत्ता: ${plan.standard} ($pedagogyFocus)
        - महिना व वर्ष: ${plan.monthName} (${plan.academicYear})
        - विषय: $subject
        - शिक्षकांची सुधारणा सूचना: $instruction

        सध्याचा घटक:
        - subjectName: $subject
        - lessonUnit: ${e.displayLessonUnit}
        - content: ${e.displayContent}
        - learningOutcomes: ${e.learningOutcomes}
        - microOutcomes: ${e.microOutcomes}
        - teacherGuidedSession: ${e.teacherGuidedSession.ifBlank { e.teachingMethod }}
        - groupWorkSession: ${e.groupWorkSession}
        - individualPractice: ${e.displayIndividualPractice}
        - materialsAndPrep: ${e.displayMaterials}
        - assessment: ${e.displayAssessment}
        - parentActivities: ${e.parentActivities}

        वरील सर्व ११ की अचूक JSON स्वरूपात परत द्या.
        """.trimIndent()
      )
    }
  }

  internal fun parsePlanJsonString(
    rawJson: String,
    req: PlannerGenerationRequest,
  ): GeneratedMonthlyPlanResult {
    val root = SimpleJsonParser.parseObject(rawJson)
    val workingDaysInfo = root.str("workingDaysInfo").ifBlank {
      "${req.monthName} महिन्याचे अंदाजे ${req.workingDays} कामाचे दिवस."
    }
    val summaryNote = root.str("summaryNote")

    val units = mutableListOf<PlanDraftEntryInput>()
    for (rawUnit in root.arr("units")) {
      @Suppress("UNCHECKED_CAST")
      val obj = rawUnit as? Map<String, Any?> ?: continue
      val lessonUnit = obj.str("lessonUnit")
      if (lessonUnit.isBlank()) continue
      units.add(
        PlanDraftEntryInput(
          subjectName = obj.str("subjectName").ifBlank { req.subjects.firstOrNull().orEmpty() },
          lessonUnit = lessonUnit,
          content = obj.str("content"),
          learningOutcomes = obj.str("learningOutcomes"),
          microOutcomes = obj.str("microOutcomes"),
          teacherGuidedSession = obj.str("teacherGuidedSession"),
          groupWorkSession = obj.str("groupWorkSession"),
          individualPractice = obj.str("individualPractice"),
          materialsAndPrep = obj.str("materialsAndPrep"),
          assessment = obj.str("assessment"),
          parentActivities = obj.str("parentActivities"),
          periodsCount = 4,
          completed = false,
        )
      )
    }

    val actuallyAnnualProvided = req.annualPlanText.isNotBlank() ||
      req.uploadedFiles.any { it.role == ReferenceFileRole.ANNUAL_PLAN }

    val qrObj = root.obj("qualityReport")
    fun strList(key: String): List<String> =
      qrObj?.arr(key)?.mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotBlank() } }.orEmpty()

    val checklistItems = parseChecklistItems(
      rawList = qrObj?.arr("verificationChecklist").orEmpty(),
      actuallyAnnualProvided = actuallyAnnualProvided,
    )

    val aiAnnualFlag = qrObj?.bool("annualPlanProvided", false) ?: false
    val effectiveAnnualFlag = actuallyAnnualProvided && aiAnnualFlag
    val annualStatus = qrObj?.str("annualPlanStatus").orEmpty().ifBlank {
      if (actuallyAnnualProvided) "शिक्षकांनी दिलेले वार्षिक नियोजन संदर्भ म्हणून वापरले आहे."
      else "वार्षिक नियोजन दिलेले नसल्यामुळे बालभारती सामान्य अभ्यासक्रमानुसार मसुदा तयार केला आहे."
    }
    val missingNotices = strList("missingInfoNotices").toMutableList()
    if (!actuallyAnnualProvided && missingNotices.none { it.contains("वार्षिक") }) {
      missingNotices.add(0, "अधिकृत वार्षिक नियोजन अपलोड केलेले नव्हते; कृपया पाठ क्रमांक आणि अध्ययन निष्पत्ती शाळेच्या वार्षिक नियोजनाशी तपासा.")
    }

    val qualityReport = QualityReportInput(
      annualPlanProvided = effectiveAnnualFlag,
      annualPlanStatus = annualStatus,
      sourcePriorityUsed = strList("sourcePriorityUsed"),
      discrepancies = strList("discrepancies"),
      missingInfoNotices = missingNotices,
      verificationChecklist = checklistItems.map { item ->
        val mark = if (item.passed) "✓" else "•"
        if (item.note.isNotBlank()) "$mark ${item.criterion} (${item.note})" else "$mark ${item.criterion}"
      },
      verificationChecklistItems = checklistItems,
    )

    return GeneratedMonthlyPlanResult(
      workingDaysInfo = workingDaysInfo,
      summaryNote = summaryNote,
      units = units,
      qualityReport = qualityReport,
    )
  }

  internal fun parseChecklistItems(
    rawList: List<Any?>,
    actuallyAnnualProvided: Boolean,
  ): List<VerificationCheckItem> {
    return rawList.mapNotNull { elem ->
      when (elem) {
        is Map<*, *> -> {
          @Suppress("UNCHECKED_CAST")
          val obj = elem as Map<String, Any?>
          val criterion = obj.str("criterion")
          if (criterion.isBlank()) null
          else {
            val rawPassed = obj.bool("passed", false)
            val rawNote = obj.str("note")
            val mentionsAnnual = criterion.contains("वार्षिक") || criterion.contains("annual", true)
            val safePassed = if (!actuallyAnnualProvided && mentionsAnnual) false else rawPassed
            val safeNote = if (!actuallyAnnualProvided && mentionsAnnual && rawPassed) {
              rawNote.ifBlank { "वार्षिक नियोजन अपलोड केलेले नव्हते; कृपया प्रत्यक्ष तपासून घ्या." }
            } else {
              rawNote
            }
            VerificationCheckItem(
              criterion = criterion,
              passed = safePassed,
              note = safeNote,
            )
          }
        }
        is String -> {
          val text = elem.trim()
          if (text.isBlank()) null
          else VerificationCheckItem(
            criterion = text,
            passed = false,
            note = "शिक्षकांनी मूळ संदर्भाशी पडताळून पहावे.",
          )
        }
        else -> null
      }
    }
  }

  internal fun parseRefinedUnitJsonString(
    rawJson: String,
    existingEntry: PlanEntry,
  ): Result<PlanDraftEntryInput> {
    return try {
      val obj = SimpleJsonParser.parseObject(rawJson)
      val lessonUnit = obj.str("lessonUnit")
      val content = obj.str("content")
      val learningOutcomes = obj.str("learningOutcomes")
      val microOutcomes = obj.str("microOutcomes")
      val teacherGuided = obj.str("teacherGuidedSession")
      val groupWork = obj.str("groupWorkSession")
      val individualPractice = obj.str("individualPractice")
      val materialsAndPrep = obj.str("materialsAndPrep")
      val assessment = obj.str("assessment")
      val parentActivities = obj.str("parentActivities")

      val requiredFields = listOf(
        lessonUnit,
        content,
        learningOutcomes,
        microOutcomes,
        teacherGuided,
        groupWork,
        individualPractice,
        materialsAndPrep,
        assessment,
        parentActivities,
      )
      if (requiredFields.any { it.isBlank() }) {
        return Result.failure(
          IllegalStateException("AI कडून आलेला सुधारित घटक अपूर्ण होता (सर्व १० रकाने पूर्ण नाहीत). मूळ घटक सुरक्षित आहे.")
        )
      }

      val subject = obj.str("subjectName").ifBlank { existingEntry.subjectName }
      Result.success(
        PlanDraftEntryInput(
          subjectName = subject,
          lessonUnit = lessonUnit,
          content = content,
          learningOutcomes = learningOutcomes,
          microOutcomes = microOutcomes,
          teacherGuidedSession = teacherGuided,
          groupWorkSession = groupWork,
          individualPractice = individualPractice,
          materialsAndPrep = materialsAndPrep,
          assessment = assessment,
          parentActivities = parentActivities,
          periodsCount = existingEntry.periodsCount.toInt(),
          completed = existingEntry.completed,
        )
      )
    } catch (e: Exception) {
      Result.failure(
        IllegalStateException("सुधारित घटक माहिती वाचताना त्रुटी आली. मूळ घटक कायम ठेवला आहे.")
      )
    }
  }

  private suspend fun <T> runWithFallback(
    primary: GenerativeModel,
    fallback: GenerativeModel,
    block: suspend (GenerativeModel) -> T,
  ): T {
    try {
      return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Primary model ($PRIMARY_MODEL_NAME) timed out; failing over to $FALLBACK_MODEL_NAME", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientAiFailure(e)) throw e
      Log.w(TAG, "Primary model ($PRIMARY_MODEL_NAME) hit transient error; failing over to $FALLBACK_MODEL_NAME", e)
    }
    return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
  }

  internal class AppCheckRetryException(
    val original: Exception,
    val refreshDetail: String?,
  ) : Exception(original.message, original)

  private fun isAppCheckOr403Error(e: Exception): Boolean {
    val msg = e.message.orEmpty().lowercase()
    if ("api has not been used" in msg ||
      "firebasevertexai" in msg && "disabled" in msg ||
      "permission_denied" in msg && "firebasevertexai" in msg
    ) return false
    if ("too many attempts" in msg ||
      "rate limit" in msg ||
      "recaptcha" in msg && ("too many" in msg || "403" in msg)
    ) return false
    return "app check" in msg || "appcheck" in msg || "attestation" in msg || "403" in msg
  }

  private suspend fun <T> runWithAppCheckRecovery(
    context: Context?,
    block: suspend () -> T,
  ): T {
    try {
      return block()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isAppCheckOr403Error(e)) throw e
      Log.w(TAG, "App Check / 403 error encountered; attempting force-refresh of App Check token.", e)
      val refreshRes = forceRefreshAppCheckToken(context)
      if (refreshRes.isSuccess) {
        return block()
      }
      val refreshDetail = refreshRes.exceptionOrNull()?.message
        ?.trim()
        ?.replace(Regex("\\s+"), " ")
        ?.take(160)
      throw AppCheckRetryException(original = e, refreshDetail = refreshDetail)
    }
  }

  private fun isTransientAiFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) return true
    if (e is ServerException) {
      val msg = e.message.orEmpty().lowercase()
      if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) return false
      return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
        TRANSIENT_PHRASES.any { it in msg }
    }
    return false
  }

  internal fun toMarathiAiError(
    e: Exception,
    isRefine: Boolean,
    isDebugBuild: Boolean = BuildConfig.DEBUG,
    isDebugProviderActive: Boolean = isUsingDebugAppCheckProvider(),
  ): String {
    val retryErr = e as? AppCheckRetryException
    val root = retryErr?.original ?: e
    val rawDetail = root.message.orEmpty().trim().replace(Regex("\\s+"), " ").take(180)
    val refreshDetail = retryErr?.refreshDetail?.takeIf { it.isNotBlank() }
    val msg = rawDetail.lowercase()
    val refineSuffix = if (isRefine) " मूळ घटक सुरक्षित आहे." else ""
    val detailLine = buildString {
      if (rawDetail.isNotBlank()) append("\n(तांत्रिक तपशील: $rawDetail)")
      if (!refreshDetail.isNullOrBlank()) append("\n(टोकन रिफ्रेश कारण: $refreshDetail)")
    }

    return when {
      "not been used" in msg ||
        "api has not been used" in msg ||
        "firebasevertexai" in msg && "disabled" in msg ||
        "permission_denied" in msg && "firebasevertexai" in msg ->
        "Firebase AI Logic API या प्रोजेक्टसाठी अद्याप सक्रिय केलेली नाही. कृपया AI Studio मध्ये Firebase AI Logic सेटअप पूर्ण करा.$detailLine$refineSuffix"

      "too many attempts" in msg ||
        "rate limit" in msg ||
        "recaptcha" in msg && ("too many" in msg || "403" in msg) ->
        "Firebase App Check ने अतिरीक्त पडताळणी विनंत्या थांबवल्या आहेत (Too many attempts). कृपया सुमारे ५-१० मिनिटे थांबा, फोनचे तारीख-वेळ Automatic करा आणि पुन्हा प्रयत्न करा.$detailLine$refineSuffix"

      "app check" in msg ||
        "appcheck" in msg ||
        "attestation" in msg ||
        ("403" in msg && ("token" in msg || "unauthenticated" in msg || "app" in msg)) -> {
        if (isDebugBuild && isDebugProviderActive) {
          "Firebase App Check Debug Token पडताळणी अयशस्वी झाली (403). Profile मधील 'AI व Firebase App Check निदान' मधून स्वयंचलित reCAPTCHA मोडवर स्विच करा किंवा Debug Token तपासा.$detailLine$refineSuffix"
        } else {
          "Firebase App Check (reCAPTCHA) पडताळणी अयशस्वी झाली (403). फोनचे तारीख-वेळ (Automatic Date & Time), इंटरनेट (कॉल दरम्यान नेटवर्क खंडित तर नाही ना) व Google Play Services तपासून पुन्हा प्रयत्न करा.$detailLine$refineSuffix"
        }
      }

      "403" in msg ->
        "Firebase AI सर्व्हरने विनंती नाकारली (403).$detailLine$refineSuffix"

      root is QuotaExceededException ||
        "quota" in msg ||
        "429" in msg ||
        "rate limit" in msg ||
        "resource_exhausted" in msg ->
        "AI सेवेची तात्पुरती मर्यादा पूर्ण झाली आहे (429). कृपया काही सेकंदांनंतर पुन्हा प्रयत्न करा.$refineSuffix"

      "400" in msg || "413" in msg || "too large" in msg ->
        "AI ला पाठवलेली माहिती किंवा फाइल आकार स्वीकारला गेला नाही. कृपया फाइल आकार (PDF < १० MB) तपासा.$detailLine$refineSuffix"

      "network" in msg || "unable to resolve host" in msg || "timeout" in msg || "failed to connect" in msg ->
        "इंटरनेट संपर्क नसल्यामुळे किंवा सर्व्हर उशीरामुळे AI प्रक्रिया पूर्ण होऊ शकली नाही. कृपया नेटवर्क तपासा.$refineSuffix"

      else ->
        "AI प्रक्रिया करताना त्रुटी आली: ${rawDetail.ifBlank { "कृपया पुन्हा प्रयत्न करा." }}$refineSuffix"
    }
  }
}
