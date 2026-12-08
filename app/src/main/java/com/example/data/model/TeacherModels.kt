package com.example.data.model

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
  CSV("CSV स्प्रेडशीट");

  companion object {
    fun fromRaw(raw: String?): ExportFileFormat =
      entries.firstOrNull { it.name == raw } ?: PDF
  }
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
  val workingDays: Long = 22L,
  val status: String = PlanStatus.DRAFT.name,
  val totalEntries: Long = 0L,
  val completedEntries: Long = 0L,
  val notes: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  val statusEnum: PlanStatus
    get() = PlanStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class PlanEntry(
  @DocumentId val id: String = "",
  val userId: String = "",
  val planId: String = "",
  val weekLabel: String = "आठवडा १",
  val unitName: String = "",
  val subUnit: String = "",
  val learningOutcomes: String = "",
  val teachingMethod: String = "",
  val teachingAids: String = "",
  val evaluationMethod: String = "",
  val homeworkActivity: String = "",
  val periodsCount: Long = 4L,
  val completed: Boolean = false,
  val orderIndex: Long = 0L,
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
    MonthOption(5, "मे"),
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
    "इयत्ता ९ वी",
    "इयत्ता १० वी",
  )

  val subjects = listOf(
    "मराठी",
    "गणित",
    "इंग्रजी",
    "परिसर अभ्यास - १",
    "परिसर अभ्यास - २",
    "सामान्य विज्ञान",
    "इतिहास व नागरिकशास्त्र",
    "भूगोल",
    "हिंदी",
    "कला / कार्यानुभव",
    "शारीरिक शिक्षण",
  )

  val designations = listOf(
    "उपशिक्षक",
    "पदवीधर शिक्षक",
    "सहाय्यक शिक्षक",
    "मुख्याध्यापक",
    "केंद्रप्रमुख",
  )

  val weekLabels = listOf(
    "आठवडा १",
    "आठवडा २",
    "आठवडा ३",
    "आठवडा ४",
    "आठवडा ५",
  )

  val teachingMethodChips = listOf(
    "प्रश्नोत्तर व चर्चा",
    "प्रयोग व कृती",
    "कथन व स्पष्टीकरण",
    "गटकार्य व प्रकल्प",
    "गीत व गोष्टी",
  )

  val teachingAidChips = listOf(
    "पाठ्यपुस्तक व तक्ता",
    "फळा व खडू",
    "चित्रे व नकाशे",
    "फ्लॅश कार्ड",
    "डिजिटल व्हिडिओ",
  )

  val evaluationMethodChips = listOf(
    "तोंडी प्रश्नोत्तरे",
    "लेखी चाचणी",
    "निरीक्षण व कृती",
    "स्वाध्याय तपासणी",
    "गट सादरीकरण",
  )
}
