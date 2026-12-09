package com.example.ai

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.data.firebase.PlanDraftEntryInput
import com.example.data.firebase.QualityReportInput
import com.example.data.model.MarathiCurriculumDefaults
import com.example.data.model.ReferenceFileRole
import com.example.data.model.UploadedRefFile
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
import org.json.JSONObject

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

object MonthlyPlannerAiService {

  private const val TAG = "MonthlyPlannerAI"
  private const val PRIMARY_TIMEOUT_MS = 28_000L
  private const val FALLBACK_TIMEOUT_MS = 35_000L
  const val MAX_FILE_BYTES = 10L * 1024L * 1024L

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
      "subjectName" to Schema.string(description = "Subject name in Marathi"),
      "lessonUnit" to Schema.string(description = "Lesson or unit name"),
      "content" to Schema.string(description = "Key concepts/sub-units covered"),
      "learningOutcomes" to Schema.string(description = "Core Maharashtra learning outcomes"),
      "microOutcomes" to Schema.string(description = "Micro-level observable learning outcomes"),
      "teacherGuidedSession" to Schema.string(description = "Teacher-led explanation and concrete activities"),
      "groupWorkSession" to Schema.string(description = "Peer/group learning activity"),
      "individualPractice" to Schema.string(description = "Individual student practice or homework"),
      "materialsAndPrep" to Schema.string(description = "Teaching aids, charts, lab/concrete prep"),
      "assessment" to Schema.string(description = "Formative/summative assessment methods"),
      "parentActivities" to Schema.string(description = "Home/parent engagement activity"),
    )
  )

  private val qualityReportSchema = Schema.obj(
    properties = mapOf(
      "annualPlanProvided" to Schema.boolean(description = "True only if teacher provided annual plan text or annual plan file"),
      "annualPlanStatus" to Schema.string(description = "Clear Marathi explanation of annual plan usage/absence"),
      "sourcePriorityUsed" to Schema.array(items = Schema.string(), description = "Priority order of sources actually used"),
      "discrepancies" to Schema.array(items = Schema.string(), description = "Any contradictions found between uploaded sources"),
      "missingInfoNotices" to Schema.array(items = Schema.string(), description = "Missing official details not supplied by teacher"),
      "verificationChecklist" to Schema.array(items = Schema.string(), description = "Verification checks teacher should confirm"),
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
      तुम्ही महाराष्ट्र राज्य शैक्षणिक संशोधन व प्रशिक्षण परिषद (SCERT Maharashtra / बालभारती) अभ्यासक्रमानुसार काम करणारे तज्ज्ञ 'स्मार्ट मासिक नियोजन AI' सहाय्यक आहात.
      नियम:
      1. संपूर्ण मजकूर नैसर्गिक, अचूक आणि व्यावहारिक मराठीत द्या.
      2. प्रत्येक घटकात सर्व ११ क्षेत्रे (subjectName, lessonUnit, content, learningOutcomes, microOutcomes, teacherGuidedSession, groupWorkSession, individualPractice, materialsAndPrep, assessment, parentActivities) स्पष्ट व उपयुक्त भरा.
      3. स्रोत प्राधान्यक्रम पाळा: प्रथम शिक्षकांनी दिलेले वार्षिक नियोजन, नंतर पाठ्यपुस्तक/अनुक्रमणिका, नंतर अधिकृत अध्ययन निष्पत्ती, नंतर शिक्षक मार्गदर्शिका.
      4. शिक्षकांनी न दिलेले अधिकृत पाठ क्रमांक, अध्ययन निष्पत्ती कोड किंवा शाळेचे सुट्ट्यांचे दिवस स्वतःहून खोटे जोडू नका; माहिती गहाळ असल्यास 'missingInfoNotices' व 'annualPlanStatus' मध्ये प्रामाणिकपणे नमूद करा.
      5. इयत्तेनुसार अध्यापन भर ठेवा: इयत्ता १-२ खेळ व मूर्त कृती; इयत्ता ३-४ निरीक्षण व उपयोजन; इयत्ता ५-६ तर्कशुद्ध विचार; इयत्ता ७-८ विश्लेषण व सुरक्षित प्रयोग.
      6. संयुक्त विषय (Combined mode) असल्यास निवडलेल्या प्रत्येक विषयासाठी स्वतंत्र घटक ओळी तयार करा.
      """.trimIndent()
    )
  }

  private fun buildConfig(level: ThinkingLevel) = generationConfig {
    responseMimeType = "application/json"
    responseSchema = plannerResponseSchema
    maxOutputTokens = 8192
    thinkingConfig = thinkingConfig {
      thinkingLevel = level
    }
  }

  private val primaryModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-4-hydrogen",
      generationConfig = buildConfig(ThinkingLevel.LOW),
      systemInstruction = plannerSystemInstruction,
    )
  }

  private val fallbackModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.5-flash-lite",
      generationConfig = buildConfig(ThinkingLevel.MINIMAL),
      systemInstruction = plannerSystemInstruction,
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
      if (size > MAX_FILE_BYTES) {
        return Result.failure(IllegalArgumentException("$name ही फाइल १० MB मर्यादेपेक्षा मोठी आहे."))
      }
      val mime = resolver.getType(uri) ?: guessMimeFromName(name)
      Result.success(
        UploadedRefFile(
          id = "${System.currentTimeMillis()}_${name.hashCode()}",
          uri = uri,
          fileName = name,
          mimeType = mime,
          sizeBytes = size.coerceAtLeast(0L),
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
      val rawJson = runWithFallback(primaryModel, fallbackModel) { model ->
        val sb = StringBuilder()
        model.generateContentStream(promptContent).collect { chunk ->
          val delta = chunk.text
          if (!delta.isNullOrEmpty()) sb.append(delta)
        }
        sb.toString()
      }
      if (rawJson.isBlank()) {
        return Result.failure(IllegalStateException("Gemini AI ने रिकामा प्रतिसाद दिला. कृपया पुन्हा प्रयत्न करा."))
      }
      Result.success(parsePlanJson(rawJson, request))
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "AI generation timed out", e)
      Result.failure(IllegalStateException("AI नियोजन तयार करण्यास जास्त वेळ लागला (Timeout). कृपया पुन्हा प्रयत्न करा."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "AI generation failed", e)
      Result.failure(IllegalStateException(toMarathiAiError(e)))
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
      appendLine("खालील तपशीलानुसार महाराष्ट्र शाळेचे अचूक मासिक नियोजन पत्रक (१० स्तंभी तक्ता) आणि गुणवत्ता अहवाल तयार करा:")
      appendLine("- शैक्षणिक वर्ष: ${req.academicYear}")
      appendLine("- इयत्ता: ${req.standard}")
      appendLine("- इयत्ता अध्यापन भर: $pedagogyFocus")
      appendLine("- महिना: ${req.monthName}")
      appendLine("- नियोजन प्रकार: ${if (req.combinedMode) "संयुक्त विषय (Combined)" else "एकल विषय (Single)"}")
      appendLine("- विषय: ${req.subjects.joinToString(", ")}")
      appendLine("- शाळा: ${req.schoolName.ifBlank { "न दिलेली" }} | केंद्र: ${req.kendra.ifBlank { "न दिलेले" }} | तालुका: ${req.taluka.ifBlank { "न दिलेला" }} | जिल्हा: ${req.district.ifBlank { "न दिलेला" }}")
      appendLine("- कामाचे दिवस: ${req.workingDays} | सुट्ट्या/परीक्षा टीप: ${req.workingDaysNotes.ifBlank { "कोणतीही विशेष नोंद नाही" }}")
      appendLine("- वार्षिक नियोजन दिले आहे का: $annualProvided")
      if (req.annualPlanText.isNotBlank()) {
        appendLine("\n[शिक्षकांनी दिलेले वार्षिक नियोजन मजकूर]:\n${req.annualPlanText.take(15000)}")
      }
      if (req.textbookText.isNotBlank()) {
        appendLine("\n[पाठ्यपुस्तक / घटक मजकूर]:\n${req.textbookText.take(15000)}")
      }
      if (req.teacherInstructions.isNotBlank()) {
        appendLine("\n[शिक्षक सूचना]:\n${req.teacherInstructions.take(6000)}")
      }
      appendLine("\nकिमान ४ ते ८ व्यावहारिक घटक ओळी तयार करा (संयुक्त विषय मोडमध्ये प्रत्येक निवडलेल्या विषयाचे किमान २ घटक द्या).")
    }

    return content {
      text(promptHeader)
      req.uploadedFiles.forEach { file ->
        val resolver = context.contentResolver
        val bytes = resolver.openInputStream(file.uri)?.use { it.readBytes() } ?: byteArrayOf()
        if (bytes.isEmpty() || bytes.size > MAX_FILE_BYTES) return@forEach

        val isBinaryDoc = file.mimeType == "application/pdf" ||
          file.fileName.endsWith(".pdf", true) ||
          file.mimeType.startsWith("image/")

        if (isBinaryDoc) {
          val effectiveMime = if (file.fileName.endsWith(".pdf", true)) "application/pdf" else file.mimeType
          text("\n--- अपलोड दस्तऐवज [${file.role.promptHint}]: ${file.fileName} ---")
          inlineData(bytes, effectiveMime)
        } else {
          val textBody = bytes.toString(Charsets.UTF_8).trimStart('\uFEFF').take(25_000)
          text("\n--- अपलोड फाइल [${file.role.promptHint}]: ${file.fileName} ---\n$textBody")
        }
      }
    }
  }

  private fun parsePlanJson(
    rawJson: String,
    req: PlannerGenerationRequest,
  ): GeneratedMonthlyPlanResult {
    val root = JSONObject(rawJson)
    val workingDaysInfo = root.optString("workingDaysInfo").ifBlank {
      "${req.monthName} महिन्याचे अंदाजे ${req.workingDays} कामाचे दिवस."
    }
    val summaryNote = root.optString("summaryNote")

    val unitsArr = root.optJSONArray("units")
    val units = mutableListOf<PlanDraftEntryInput>()
    if (unitsArr != null) {
      for (i in 0 until unitsArr.length()) {
        val obj = unitsArr.optJSONObject(i) ?: continue
        val lessonUnit = obj.optString("lessonUnit").trim()
        if (lessonUnit.isBlank()) continue
        units.add(
          PlanDraftEntryInput(
            subjectName = obj.optString("subjectName").ifBlank { req.subjects.firstOrNull().orEmpty() }.trim(),
            lessonUnit = lessonUnit,
            content = obj.optString("content").trim(),
            learningOutcomes = obj.optString("learningOutcomes").trim(),
            microOutcomes = obj.optString("microOutcomes").trim(),
            teacherGuidedSession = obj.optString("teacherGuidedSession").trim(),
            groupWorkSession = obj.optString("groupWorkSession").trim(),
            individualPractice = obj.optString("individualPractice").trim(),
            materialsAndPrep = obj.optString("materialsAndPrep").trim(),
            assessment = obj.optString("assessment").trim(),
            parentActivities = obj.optString("parentActivities").trim(),
            periodsCount = 4,
            completed = false,
          )
        )
      }
    }

    val qrObj = root.optJSONObject("qualityReport")
    fun jsonStrList(key: String): List<String> {
      val arr = qrObj?.optJSONArray(key) ?: return emptyList()
      return (0 until arr.length()).mapNotNull { idx ->
        arr.optString(idx)?.trim()?.takeIf { it.isNotBlank() }
      }
    }

    val qualityReport = QualityReportInput(
      annualPlanProvided = qrObj?.optBoolean("annualPlanProvided", false) ?: false,
      annualPlanStatus = qrObj?.optString("annualPlanStatus").orEmpty(),
      sourcePriorityUsed = jsonStrList("sourcePriorityUsed"),
      discrepancies = jsonStrList("discrepancies"),
      missingInfoNotices = jsonStrList("missingInfoNotices"),
      verificationChecklist = jsonStrList("verificationChecklist"),
    )

    return GeneratedMonthlyPlanResult(
      workingDaysInfo = workingDaysInfo,
      summaryNote = summaryNote,
      units = units,
      qualityReport = qualityReport,
    )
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
      Log.w(TAG, "Primary model timed out; failing over to flash-lite", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientAiFailure(e)) throw e
      Log.w(TAG, "Primary model hit transient error; failing over to flash-lite", e)
    }
    return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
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

  private fun toMarathiAiError(e: Exception): String {
    val msg = e.message.orEmpty().lowercase()
    return when {
      "app check" in msg || "403" in msg ->
        "Firebase App Check पडताळणी अयशस्वी झाली (403). कृपया नवीन अ‍ॅप बिल्ड वापरा किंवा इंटरनेट तपासा."
      "quota" in msg || "429" in msg || "rate limit" in msg ->
        "AI सेवेची तात्पुरती मर्यादा पूर्ण झाली आहे (429). कृपया काही सेकंदांनंतर पुन्हा प्रयत्न करा."
      "network" in msg || "unable to resolve host" in msg || "timeout" in msg ->
        "इंटरनेट संपर्क नसल्यामुळे AI नियोजन तयार होऊ शकले नाही. कृपया नेटवर्क तपासा."
      else -> "AI नियोजन तयार करताना त्रुटी आली: ${e.localizedMessage ?: "कृपया पुन्हा प्रयत्न करा."}"
    }
  }
}
