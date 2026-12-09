package com.example.data.model

import android.net.Uri
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class PlanStatus(val marathiLabel: String) {
  DRAFT("मसुदा"),
  IN_PROGRESS("प्रगतीपथावर"),
  COMPLETED("पूर्ण");

  companion object {
    fun fromRaw(raw: String?): PlanStatus =
      entries.firstOrNull { it.name == raw } ?: DRAFT
  }
}

enum class ExportFileFormat(val marathiLabel: String) {
  PDF("PDF पत्रक"),
  CSV("CSV स्प्रेडशीट"),
  DOC("Word (.doc)");

  companion object {
    fun fromRaw(raw: String?): ExportFileFormat =
      entries.firstOrNull { it.name == raw } ?: PDF
  }
}

enum class ReferenceFileRole(val marathiLabel: String, val promptHint: String) {
  ANNUAL_PLAN("वार्षिक नियोजन", "वार्षिक नियोजन (सर्वोच्च प्राधान्य - Official Annual Plan)"),
  TEXTBOOK_INDEX("पाठ्यपुस्तक / अनुक्रमणिका", "पाठ्यपुस्तक व अनुक्रमणिका (Textbook Index / Content)"),
  LEARNING_OUTCOMES("अध्ययन निष्पत्ती", "अधिकृत अध्ययन निष्पत्ती (Official Learning Outcomes)"),
  TEACHER_GUIDE("शिक्षक मार्गदर्शिका", "शिक्षक मार्गदर्शिका (Teacher Guide / Notes)");
}

data class UploadedRefFile(
  val id: String,
  val uri: Uri,
  val fileName: String,
  val mimeType: String,
  val sizeBytes: Long,
  val role: ReferenceFileRole = ReferenceFileRole.ANNUAL_PLAN,
  val cloudStoragePath: String? = null,
)

@Keep
@IgnoreExtraProperties
data class VerificationCheckItem(
  val criterion: String = "",
  val passed: Boolean = false,
  val note: String = "",
)

@Keep
@IgnoreExtraProperties
data class ReferenceFileMetadata(
  @DocumentId val id: String = "",
  val userId: String = "",
  val fileName: String = "",
  val mimeType: String = "",
  val sizeBytes: Long = 0L,
  val role: String = ReferenceFileRole.ANNUAL_PLAN.name,
  val storagePath: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  val roleEnum: ReferenceFileRole
    get() = ReferenceFileRole.entries.firstOrNull { it.name == role } ?: ReferenceFileRole.ANNUAL_PLAN
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
  @DocumentId val id: String = "",
  val userId: String = "",
  val fullName: String = "",
  val email: String = "",
  val designation: String = "उपशिक्षक",
  val schoolName: String = "",
  val kendra: String = "",
  val udiseCode: String = "",
  val talukaDistrict: String = "",
  val academicYear: String = "२०२६-२७",
  val defaultClasses: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class MonthlyPlan(
  @DocumentId val id: String = "",
  val userId: String = "",
  val title: String = "",
  val monthIndex: Long = 6L,
  val monthName: String = "जून",
  val academicYear: String = "२०२६-२७",
  val standard: String = "इयत्ता ५ वी",
  val subject: String = "मराठी",
  val subjectsList: List<String> = emptyList(),
  val combinedMode: Boolean = false,
  val schoolName: String = "",
  val kendra: String = "",
  val taluka: String = "",
  val district: String = "",
  val workingDays: Long = 22L,
  val workingDaysInfo: String = "",
  val summaryNote: String = "",
  val status: String = PlanStatus.DRAFT.name,
  val totalEntries: Long = 0L,
  val completedEntries: Long = 0L,
  val notes: String = "",
  val annualPlanProvided: Boolean = false,
  val annualPlanStatus: String = "",
  val sourcePriorityUsed: List<String> = emptyList(),
  val discrepancies: List<String> = emptyList(),
  val missingInfoNotices: List<String> = emptyList(),
  val verificationChecklist: List<String> = emptyList(),
  val verificationChecklistItems: List<VerificationCheckItem> = emptyList(),
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  val statusEnum: PlanStatus
    get() = PlanStatus.fromRaw(status)

  val effectiveSubjects: List<String>
    get() = subjectsList.ifEmpty {
      subject.split(",").map { it.trim() }.filter { it.isNotBlank() }
    }

  val resolvedChecklistItems: List<VerificationCheckItem>
    get() = verificationChecklistItems.ifEmpty {
      verificationChecklist.map { text ->
        VerificationCheckItem(
          criterion = text,
          passed = false,
          note = "तपशीलवार पडताळणीसाठी शिक्षकांनी मूळ संदर्भाशी पडताळून पहावे.",
        )
      }
    }
}

@Keep
@IgnoreExtraProperties
data class PlanEntry(
  @DocumentId val id: String = "",
  val userId: String = "",
  val planId: String = "",
  val subjectName: String = "",
  val lessonUnit: String = "",
  val content: String = "",
  val learningOutcomes: String = "",
  val microOutcomes: String = "",
  val teacherGuidedSession: String = "",
  val groupWorkSession: String = "",
  val individualPractice: String = "",
  val materialsAndPrep: String = "",
  val assessment: String = "",
  val parentActivities: String = "",
  // Legacy / compatibility fields
  val weekLabel: String = "आठवडा १",
  val unitName: String = "",
  val subUnit: String = "",
  val teachingMethod: String = "",
  val teachingAids: String = "",
  val evaluationMethod: String = "",
  val homeworkActivity: String = "",
  val periodsCount: Long = 4L,
  val completed: Boolean = false,
  val orderIndex: Long = 0L,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  val displayLessonUnit: String
    get() = lessonUnit.ifBlank { unitName }

  val displayContent: String
    get() = content.ifBlank { subUnit }

  val displayMaterials: String
    get() = materialsAndPrep.ifBlank { teachingAids }

  val displayAssessment: String
    get() = assessment.ifBlank { evaluationMethod }

  val displayIndividualPractice: String
    get() = individualPractice.ifBlank { homeworkActivity }
}

@Keep
@IgnoreExtraProperties
data class AnnualReference(
  @DocumentId val id: String = "",
  val userId: String = "",
  val title: String = "",
  val standard: String = "इयत्ता ५ वी",
  val subject: String = "मराठी",
  val academicYear: String = "२०२६-२७",
  val referenceText: String = "",
  val fileName: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class GeneratedFileRecord(
  @DocumentId val id: String = "",
  val userId: String = "",
  val planId: String = "",
  val title: String = "",
  val fileFormat: String = ExportFileFormat.PDF.name,
  val monthName: String = "",
  val academicYear: String = "",
  val standard: String = "",
  val subject: String = "",
  val schoolName: String = "",
  val teacherName: String = "",
  val rowCount: Long = 0L,
  val csvContent: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  val formatEnum: ExportFileFormat
    get() = ExportFileFormat.fromRaw(fileFormat)
}

data class MonthOption(val index: Int, val name: String)

object MarathiCurriculumDefaults {
  // June to April (Maharashtra academic calendar)
  val academicMonths = listOf(
    MonthOption(6, "जून"),
    MonthOption(7, "जुलै"),
    MonthOption(8, "ऑगस्ट"),
    MonthOption(9, "सप्टेंबर"),
    MonthOption(10, "ऑक्टोबर"),
    MonthOption(11, "नोव्हेंबर"),
    MonthOption(12, "डिसेंबर"),
    MonthOption(1, "जानेवारी"),
    MonthOption(2, "फेब्रुवारी"),
    MonthOption(3, "मार्च"),
    MonthOption(4, "एप्रिल"),
  )

  val standards = listOf(
    "इयत्ता १ ली",
    "इयत्ता २ री",
    "इयत्ता ३ री",
    "इयत्ता ४ थी",
    "इयत्ता ५ वी",
    "इयत्ता ६ वी",
    "इयत्ता ७ वी",
    "इयत्ता ८ वी",
  )

  fun pedagogyFocusForGrade(standard: String): String = when {
    standard.contains("१") || standard.contains("२") ->
      "इयत्ता १–२ भर: खेळ, गाणी, गोष्टी, चित्रवाचन आणि मूर्त कृती (Play & Concrete Activities)."
    standard.contains("३") || standard.contains("४") ->
      "इयत्ता ३–४ भर: निरीक्षण, तुलना, संवाद आणि दैनंदिन जीवनातील उपयोजन (Observation & Application)."
    standard.contains("५") || standard.contains("६") ->
      "इयत्ता ५–६ भर: तर्कशुद्ध विचार, कारणमीमांसा, चर्चा आणि समस्या निराकरण (Reasoning)."
    else ->
      "इयत्ता ७–८ भर: सखोल विश्लेषण, प्रकल्प, चिकित्सक विचार आणि सुरक्षित प्रयोग (Analysis & Safe Experiments)."
  }

  fun subjectsForGrade(standard: String): List<String> = when {
    standard.contains("१") || standard.contains("२") ->
      listOf("मराठी", "गणित", "इंग्रजी", "खेळू करू शिकू", "कला व कार्यानुभव")
    standard.contains("३") ->
      listOf("मराठी", "गणित", "इंग्रजी", "परिसर अभ्यास", "खेळू करू शिकू", "कला व कार्यानुभव")
    standard.contains("४") ->
      listOf("मराठी", "गणित", "इंग्रजी", "परिसर अभ्यास भाग - १", "परिसर अभ्यास भाग - २", "खेळू करू शिकू", "कला व कार्यानुभव")
    standard.contains("५") ->
      listOf("मराठी", "हिंदी", "इंग्रजी", "गणित", "परिसर अभ्यास भाग - १", "परिसर अभ्यास भाग - २", "कला व कार्यानुभव", "शारीरिक शिक्षण")
    else ->
      listOf("मराठी", "हिंदी", "इंग्रजी", "गणित", "सामान्य विज्ञान", "इतिहास व नागरिकशास्त्र", "भूगोल", "कला व कार्यानुभव", "शारीरिक शिक्षण")
  }

  val allSubjects = listOf(
    "मराठी",
    "गणित",
    "इंग्रजी",
    "हिंदी",
    "परिसर अभ्यास",
    "परिसर अभ्यास भाग - १",
    "परिसर अभ्यास भाग - २",
    "सामान्य विज्ञान",
    "इतिहास व नागरिकशास्त्र",
    "भूगोल",
    "खेळू करू शिकू",
    "कला व कार्यानुभव",
    "शारीरिक शिक्षण",
  )

  val designations = listOf(
    "उपशिक्षक",
    "पदवीधर शिक्षक",
    "सहाय्यक शिक्षक",
    "मुख्याध्यापक",
    "केंद्रप्रमुख",
  )
}
