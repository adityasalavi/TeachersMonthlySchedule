package com.example.data.model

const val ALL_SUBJECTS_FILTER = "सर्व विषय"
const val MAX_REFERENCE_FILE_BYTES = 10L * 1024L * 1024L

data class PlannerValidationResult(
  val isValid: Boolean,
  val fieldErrors: Map<String, String> = emptyMap(),
  val summaryError: String? = null,
)

object PlannerValidator {

  fun validateWorkingDays(raw: String): Int? {
    val clean = raw.trim()
    if (clean.isEmpty()) return null
    val num = clean.toIntOrNull() ?: return null
    return if (num in 0..31) num else null
  }

  fun validateForAiGeneration(
    academicYear: String,
    standard: String,
    monthName: String,
    subjects: List<String>,
    combinedMode: Boolean,
    schoolName: String,
    kendra: String,
    taluka: String,
    district: String,
    workingDaysRaw: String,
  ): PlannerValidationResult {
    val errors = mutableMapOf<String, String>()
    val cleanSubjects = subjects.map { it.trim() }.filter { it.isNotBlank() }.distinct()

    if (academicYear.trim().isEmpty()) {
      errors["academicYear"] = "शैक्षणिक वर्ष आवश्यक आहे."
    }
    if (standard.trim().isEmpty()) {
      errors["standard"] = "कृपया इयत्ता (१ ते ८) निवडा."
    }
    if (monthName.trim().isEmpty()) {
      errors["monthName"] = "कृपया महिना निवडा."
    }
    if (schoolName.trim().isEmpty()) {
      errors["schoolName"] = "शाळेचे नाव प्रविष्ट करणे आवश्यक आहे."
    }
    if (kendra.trim().isEmpty()) {
      errors["kendra"] = "केंद्राचे नाव प्रविष्ट करणे आवश्यक आहे."
    }
    if (taluka.trim().isEmpty()) {
      errors["taluka"] = "तालुक्याचे नाव प्रविष्ट करणे आवश्यक आहे."
    }
    if (district.trim().isEmpty()) {
      errors["district"] = "जिल्ह्याचे नाव प्रविष्ट करणे आवश्यक आहे."
    }
    if (validateWorkingDays(workingDaysRaw) == null) {
      errors["workingDays"] = "कामाचे दिवस ० ते ३१ दरम्यान असावेत."
    }
    if (combinedMode) {
      if (cleanSubjects.size < 2) {
        errors["subjects"] = "संयुक्त विषय मोडमध्ये किमान २ विषय निवडणे आवश्यक आहे."
      }
    } else if (cleanSubjects.isEmpty()) {
      errors["subjects"] = "कृपया किमान १ विषय निवडा."
    }

    val summary = if (errors.isNotEmpty()) {
      "कृपया आवश्यक माहिती भरा: ${errors.values.first()}"
    } else null

    return PlannerValidationResult(
      isValid = errors.isEmpty(),
      fieldErrors = errors,
      summaryError = summary,
    )
  }

  fun isAllowedReferenceFile(fileName: String, mimeType: String): Boolean {
    val mime = mimeType.lowercase()
    val name = fileName.lowercase()
    if (mime == "application/pdf" || name.endsWith(".pdf")) return true
    if (mime.startsWith("image/") || name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg") || name.endsWith(".webp")) return true
    if (mime == "text/plain" || mime == "text/csv" || mime == "text/comma-separated-values" || mime == "text/markdown" ||
      name.endsWith(".txt") || name.endsWith(".csv") || name.endsWith(".md")
    ) {
      return true
    }
    return false
  }

  fun validateReferenceFile(fileName: String, mimeType: String, sizeBytes: Long): String? {
    if (sizeBytes <= 0L) {
      return "$fileName ही फाइल रिकामी आहे."
    }
    if (sizeBytes > MAX_REFERENCE_FILE_BYTES) {
      return "$fileName ही फाइल १० MB मर्यादेपेक्षा मोठी आहे."
    }
    if (!isAllowedReferenceFile(fileName, mimeType)) {
      return "$fileName हा फाइल प्रकार समर्थित नाही. कृपया PDF, प्रतिमा, TXT, CSV किंवा MD वापरा."
    }
    return null
  }
}

object PatrakFilterHelper {

  fun filterEntriesBySubject(
    entries: List<PlanEntry>,
    selectedSubjectFilter: String,
    fallbackSubject: String = "",
  ): List<PlanEntry> {
    if (selectedSubjectFilter.isBlank() || selectedSubjectFilter == ALL_SUBJECTS_FILTER) {
      return entries
    }
    return entries.filter { entry ->
      val effective = entry.subjectName.ifBlank { fallbackSubject }.trim()
      effective == selectedSubjectFilter.trim()
    }
  }

  fun effectiveExportPlan(
    plan: MonthlyPlan,
    selectedSubjectFilter: String,
  ): MonthlyPlan {
    if (selectedSubjectFilter.isBlank() || selectedSubjectFilter == ALL_SUBJECTS_FILTER) {
      return plan
    }
    return plan.copy(
      subject = selectedSubjectFilter,
      subjectsList = listOf(selectedSubjectFilter),
    )
  }
}
