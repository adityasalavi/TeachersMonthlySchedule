package com.example

import com.example.ai.MonthlyPlannerAiService
import com.example.ai.PlannerGenerationRequest
import com.example.data.model.ALL_SUBJECTS_FILTER
import com.example.data.model.MAX_REFERENCE_FILE_BYTES
import com.example.data.model.MarathiCurriculumDefaults
import com.example.data.model.MonthlyPlan
import com.example.data.model.PatrakFilterHelper
import com.example.data.model.PlanEntry
import com.example.data.model.PlannerValidator
import com.example.data.model.UserProfile
import com.example.data.model.VerificationCheckItem
import com.example.export.PatrakExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannerParityUnitTest {

  private fun sampleRequest(
    combinedMode: Boolean = false,
    subjects: List<String> = listOf("मराठी"),
    annualPlanText: String = "",
  ) = PlannerGenerationRequest(
    academicYear = "२०२६-२७",
    standard = "इयत्ता ४ थी",
    monthName = "जुलै",
    subjects = subjects,
    combinedMode = combinedMode,
    schoolName = "जि.प. शाळा सातारा",
    kendra = "केंद्र सातारा",
    taluka = "सातारा",
    district = "सातारा",
    workingDays = 24,
    workingDaysNotes = "",
    annualPlanText = annualPlanText,
    textbookText = "",
    teacherInstructions = "",
    uploadedFiles = emptyList(),
  )

  @Test
  fun `ai json parsing supports structured checklist items and rejects false annual-plan verification`() {
    val rawJson = """
      ```json
      {
        "workingDaysInfo": "जुलै महिन्याचे २४ कामाचे दिवस आहेत.",
        "summaryNote": "निरीक्षण आणि उपयोजनावर आधारित मासिक नियोजन.",
        "units": [
          {
            "subjectName": "मराठी",
            "lessonUnit": "बोलणारी नदी",
            "content": "कथा वाचन व संवाद",
            "learningOutcomes": "कथा समजून सांगतात.",
            "microOutcomes": "नवीन शब्दांचा वाक्यात उपयोग करतात.",
            "teacherGuidedSession": "आदर्श वाचन व चर्चा",
            "groupWorkSession": "गटवार नाट्यीकरण",
            "individualPractice": "स्वाध्याय लेखन",
            "materialsAndPrep": "चित्रे व शब्दपट्ट्या",
            "assessment": "तोंडी प्रश्न व वाचन",
            "parentActivities": "घरी गोष्ट ऐकणे"
          }
        ],
        "qualityReport": {
          "annualPlanProvided": true,
          "annualPlanStatus": "वार्षिक नियोजन वापरले",
          "sourcePriorityUsed": ["बालभारती पाठ्यपुस्तक"],
          "discrepancies": [],
          "missingInfoNotices": [],
          "verificationChecklist": [
            {
              "criterion": "वार्षिक नियोजन पडताळले आहे का?",
              "passed": true,
              "note": "स्वतःहून तपासले"
            },
            {
              "criterion": "इयत्ता ४ थी साठी १० स्तंभ पूर्ण आहेत",
              "passed": true,
              "note": "सर्व रकाने भरलेले आहेत"
            }
          ]
        }
      }
      ```
    """.trimIndent()

    // Teacher did NOT supply annualPlanText or annual plan file
    val parsed = MonthlyPlannerAiService.parsePlanJsonString(
      rawJson = rawJson,
      req = sampleRequest(annualPlanText = ""),
    )

    assertEquals(1, parsed.units.size)
    assertFalse(parsed.qualityReport.annualPlanProvided)
    val checklist = parsed.qualityReport.verificationChecklistItems
    assertEquals(2, checklist.size)
    // Checklist item claiming annual plan was verified must be clamped to false
    assertFalse(checklist[0].passed)
    assertTrue(checklist[1].passed)
    assertTrue(parsed.qualityReport.missingInfoNotices.any { it.contains("वार्षिक") })
  }

  @Test
  fun `ai refinement parses complete 10-field unit and preserves periods and completion`() {
    val existing = PlanEntry(
      id = "entry_99",
      planId = "plan_1",
      subjectName = "गणित",
      lessonUnit = "अपूर्णांक",
      periodsCount = 7L,
      completed = true,
    )
    val refinedJson = """
      {
        "subjectName": "गणित",
        "lessonUnit": "अपूर्णांक व व्यावहारिक उदाहरणे",
        "content": "अर्धा, पाव आणि पाऊण यांची ओळख",
        "learningOutcomes": "दैनिक व्यवहारातील अपूर्णांक ओळखतात.",
        "microOutcomes": "कागदाच्या घड्या घालून अर्धा व पाव भाग दाखवतात.",
        "teacherGuidedSession": "भाकरी व कागदाच्या पट्ट्या वापरून प्रात्यक्षिक.",
        "groupWorkSession": "४ विद्यार्थ्यांच्या गटात आकृती रंगवणे.",
        "individualPractice": "पाठ्यपुस्तकातील सराव उदाहरणे सोडवणे.",
        "materialsAndPrep": "रंगीत कागद, कात्री, काळ्या फळ्यावर आकृत्या.",
        "assessment": "कृती पत्रिका व तोंडी प्रश्न.",
        "parentActivities": "घरातील वस्तूंचे समभाग करून दाखवणे."
      }
    """.trimIndent()

    val res = MonthlyPlannerAiService.parseRefinedUnitJsonString(refinedJson, existing)
    assertTrue(res.isSuccess)
    val draft = res.getOrThrow()
    assertEquals("अपूर्णांक व व्यावहारिक उदाहरणे", draft.lessonUnit)
    assertEquals(7, draft.periodsCount)
    assertTrue(draft.completed)
  }

  @Test
  fun `ai refinement rejects incomplete unit output so original unit stays safe`() {
    val existing = PlanEntry(id = "entry_1", lessonUnit = "मूळ घटक")
    val incompleteJson = """
      {
        "subjectName": "मराठी",
        "lessonUnit": "नवीन घटक",
        "content": "आशय",
        "learningOutcomes": ""
      }
    """.trimIndent()

    val res = MonthlyPlannerAiService.parseRefinedUnitJsonString(incompleteJson, existing)
    assertTrue(res.isFailure)
  }

  @Test
  fun `subject filtering updates exported csv entries and plan header when one subject is chosen`() {
    val plan = MonthlyPlan(
      id = "p_combined",
      monthName = "ऑगस्ट",
      academicYear = "२०२६-२७",
      standard = "इयत्ता ५ वी",
      subject = "मराठी, गणित",
      subjectsList = listOf("मराठी", "गणित"),
      combinedMode = true,
      workingDays = 21L,
    )
    val entries = listOf(
      PlanEntry(id = "1", subjectName = "मराठी", lessonUnit = "माय मराठी", content = "कविता"),
      PlanEntry(id = "2", subjectName = "गणित", lessonUnit = "संख्याज्ञान", content = "सात अंकी संख्या"),
      PlanEntry(id = "3", subjectName = "मराठी", lessonUnit = "संवाद कौशल्य", content = "संभाषण"),
    )

    val filteredMarathi = PatrakFilterHelper.filterEntriesBySubject(entries, "मराठी")
    val marathiPlan = PatrakFilterHelper.effectiveExportPlan(plan, "मराठी")
    val marathiCsv = PatrakExporter.buildCsvContent(marathiPlan, filteredMarathi, UserProfile(fullName = "शिक्षक"))

    assertEquals(2, filteredMarathi.size)
    assertEquals("मराठी", marathiPlan.subject)
    assertTrue(marathiCsv.contains("माय मराठी"))
    assertTrue(marathiCsv.contains("संवाद कौशल्य"))
    assertFalse(marathiCsv.contains("सात अंकी संख्या"))

    val allFiltered = PatrakFilterHelper.filterEntriesBySubject(entries, ALL_SUBJECTS_FILTER)
    val allPlan = PatrakFilterHelper.effectiveExportPlan(plan, ALL_SUBJECTS_FILTER)
    assertEquals(3, allFiltered.size)
    assertEquals("मराठी, गणित", allPlan.subject)
  }

  @Test
  fun `marathi curriculum matches maharashtra grade bands and labels`() {
    val std1 = MarathiCurriculumDefaults.subjectsForGrade("इयत्ता १ ली")
    assertTrue(std1.contains("खेळू करू शिकू"))
    assertTrue(std1.contains("कला व कार्यानुभव"))

    val std3 = MarathiCurriculumDefaults.subjectsForGrade("इयत्ता ३ री")
    assertTrue(std3.contains("परिसर अभ्यास"))

    val std4 = MarathiCurriculumDefaults.subjectsForGrade("इयत्ता ४ थी")
    assertTrue(std4.contains("परिसर अभ्यास भाग - १"))
    assertTrue(std4.contains("परिसर अभ्यास भाग - २"))

    val std7 = MarathiCurriculumDefaults.subjectsForGrade("इयत्ता ७ वी")
    assertTrue(std7.contains("सामान्य विज्ञान"))
    assertTrue(std7.contains("शारीरिक शिक्षण"))
  }

  @Test
  fun `planner validation rejects missing required fields invalid days and single subject in combined mode`() {
    val missingSchool = PlannerValidator.validateForAiGeneration(
      academicYear = "२०२६-२७",
      standard = "इयत्ता ५ वी",
      monthName = "जून",
      subjects = listOf("मराठी"),
      combinedMode = false,
      schoolName = "",
      kendra = "केंद्र १",
      taluka = "सातारा",
      district = "सातारा",
      workingDaysRaw = "22",
    )
    assertFalse(missingSchool.isValid)
    assertTrue(missingSchool.fieldErrors.containsKey("schoolName"))

    val invalidCombined = PlannerValidator.validateForAiGeneration(
      academicYear = "२०२६-२७",
      standard = "इयत्ता ५ वी",
      monthName = "जून",
      subjects = listOf("मराठी"),
      combinedMode = true,
      schoolName = "जि.प. शाळा",
      kendra = "केंद्र १",
      taluka = "सातारा",
      district = "सातारा",
      workingDaysRaw = "35",
    )
    assertFalse(invalidCombined.isValid)
    assertTrue(invalidCombined.fieldErrors.containsKey("subjects"))
    assertTrue(invalidCombined.fieldErrors.containsKey("workingDays"))

    val valid = PlannerValidator.validateForAiGeneration(
      academicYear = "२०२६-२७",
      standard = "इयत्ता ५ वी",
      monthName = "जून",
      subjects = listOf("मराठी", "गणित"),
      combinedMode = true,
      schoolName = "जि.प. शाळा",
      kendra = "केंद्र १",
      taluka = "सातारा",
      district = "सातारा",
      workingDaysRaw = "24",
    )
    assertTrue(valid.isValid)
  }

  @Test
  fun `reference file validation enforces 10MB limit and supported formats`() {
    assertNull(PlannerValidator.validateReferenceFile("annual.pdf", "application/pdf", 1024L))
    assertNull(PlannerValidator.validateReferenceFile("notes.md", "text/markdown", 500L))
    assertNotNull(PlannerValidator.validateReferenceFile("huge.pdf", "application/pdf", MAX_REFERENCE_FILE_BYTES + 1))
    assertNotNull(PlannerValidator.validateReferenceFile("script.exe", "application/octet-stream", 500L))
    assertNotNull(PlannerValidator.validateReferenceFile("empty.txt", "text/plain", 0L))
  }

  @Test
  fun `monthly plan resolvedChecklistItems falls back cleanly from legacy string checklist`() {
    val legacyPlan = MonthlyPlan(
      verificationChecklist = listOf("पाठ क्रमांक तपासा", "सुट्ट्या तपासा"),
    )
    assertEquals(2, legacyPlan.resolvedChecklistItems.size)
    assertFalse(legacyPlan.resolvedChecklistItems[0].passed)

    val richPlan = MonthlyPlan(
      verificationChecklistItems = listOf(
        VerificationCheckItem(criterion = "अध्ययन निष्पत्ती जुळतात", passed = true, note = "योग्य आहे")
      )
    )
    assertEquals(1, richPlan.resolvedChecklistItems.size)
    assertTrue(richPlan.resolvedChecklistItems[0].passed)
  }

  @Test
  fun `ai error mapper distinguishes disabled firebase ai logic api from app check 403`() {
    val apiDisabledErr = IllegalStateException(
      "403 PERMISSION_DENIED: Firebase AI Logic API has not been used in project 83549917956 or firebasevertexai.googleapis.com is disabled."
    )
    val apiMsg = MonthlyPlannerAiService.toMarathiAiError(
      apiDisabledErr,
      isRefine = false,
      isDebugBuild = true,
      isDebugProviderActive = false,
    )
    assertTrue(apiMsg.contains("Firebase AI Logic API"))
    assertFalse(apiMsg.contains("Firebase App Check"))

    val appCheckErr = IllegalStateException("App Check token failed attestation (403 Forbidden)")
    val debugAppCheckMsg = MonthlyPlannerAiService.toMarathiAiError(
      appCheckErr,
      isRefine = false,
      isDebugBuild = true,
      isDebugProviderActive = true,
    )
    assertTrue(debugAppCheckMsg.contains("App Check"))
    assertTrue(debugAppCheckMsg.contains("Debug Token"))

    val releaseAppCheckMsg = MonthlyPlannerAiService.toMarathiAiError(
      appCheckErr,
      isRefine = true,
      isDebugBuild = false,
      isDebugProviderActive = false,
    )
    assertTrue(releaseAppCheckMsg.contains("reCAPTCHA"))
    assertTrue(releaseAppCheckMsg.contains("मूळ घटक सुरक्षित आहे"))

    assertEquals("gemini-3.5-flash-lite", MonthlyPlannerAiService.PRIMARY_MODEL_NAME)
    assertEquals("gemini-4-hydrogen", MonthlyPlannerAiService.FALLBACK_MODEL_NAME)

    val retryWrapped = MonthlyPlannerAiService.AppCheckRetryException(
      original = appCheckErr,
      refreshDetail = "RecaptchaException: Network unreachable during call",
    )
    val wrappedMsg = MonthlyPlannerAiService.toMarathiAiError(
      retryWrapped,
      isRefine = false,
      isDebugBuild = true,
      isDebugProviderActive = false,
    )
    assertTrue(wrappedMsg.contains("reCAPTCHA"))
    assertTrue(wrappedMsg.contains("Network unreachable during call"))

    val tooManyErr = IllegalStateException(
      "RecaptchaAction: RecaptchaException: Too many attempts. Please try again later."
    )
    val tooManyMsg = MonthlyPlannerAiService.toMarathiAiError(
      tooManyErr,
      isRefine = false,
      isDebugBuild = false,
      isDebugProviderActive = false,
    )
    assertTrue(tooManyMsg.contains("Too many attempts"))
    assertTrue(tooManyMsg.contains("५-१० मिनिटे"))
  }
}
