package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.MonthlyPlan
import com.example.data.model.PlanEntry
import com.example.data.model.PlanStatus
import com.example.data.model.UserProfile
import com.example.export.PatrakExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read marathi app name from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("मासिक नियोजन", appName)
  }

  @Test
  fun `csv export and parse roundtrip preserves marathi entries`() {
    val plan = MonthlyPlan(
      id = "plan1",
      title = "जून २०२६ - मराठी",
      monthIndex = 6L,
      monthName = "जून",
      academicYear = "२०२६-२७",
      standard = "इयत्ता ५ वी",
      subject = "मराठी",
      workingDays = 22L,
    )
    val profile = UserProfile(
      fullName = "स्नेहल कुंभार",
      designation = "उपशिक्षक",
      schoolName = "जि.प. प्राथमिक शाळा",
    )
    val entry = PlanEntry(
      id = "e1",
      planId = "plan1",
      weekLabel = "आठवडा १",
      unitName = "माय मराठी",
      subUnit = "कविता गायन",
      learningOutcomes = "तालासुरात कविता म्हणतात.",
      teachingMethod = "गायन व चर्चा",
      teachingAids = "पाठ्यपुस्तक",
      evaluationMethod = "तोंडी प्रश्न",
      homeworkActivity = "पाठांतर",
      periodsCount = 4L,
      completed = true,
    )

    val csv = PatrakExporter.buildCsvContent(plan, listOf(entry), profile)
    assertTrue(csv.contains("माय मराठी"))
    val parsed = PatrakExporter.parseEntriesFromCsv(csv, "plan1")
    assertEquals(1, parsed.size)
    assertEquals("माय मराठी", parsed.first().unitName)
    assertTrue(parsed.first().completed)
  }

  @Test
  fun `plan status fallback handles unknown values safely`() {
    assertEquals(PlanStatus.DRAFT, PlanStatus.fromRaw("UNKNOWN_STATUS"))
    assertEquals(PlanStatus.COMPLETED, PlanStatus.fromRaw("COMPLETED"))
  }
}
