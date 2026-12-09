package com.example.export

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.model.ExportFileFormat
import com.example.data.model.GeneratedFileRecord
import com.example.data.model.MonthlyPlan
import com.example.data.model.PlanEntry
import com.example.data.model.UserProfile
import java.io.File
import java.io.FileOutputStream

object PatrakExporter {

  private fun sanitizeFileName(raw: String): String {
    val clean = raw.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").trim('_')
    return clean.ifEmpty { "Mashik_Niyojan_Patrak" }
  }

  private fun escapeHtml(text: String): String = text
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")
    .replace("\n", "<br/>")

  fun buildCsvContent(
    plan: MonthlyPlan,
    entries: List<PlanEntry>,
    profile: UserProfile?,
  ): String {
    val sb = StringBuilder()
    fun esc(value: String): String {
      val clean = value.replace("\r\n", " ").replace("\n", " ").replace("\"", "\"\"")
      return "\"$clean\""
    }
    val school = plan.schoolName.ifBlank { profile?.schoolName.orEmpty() }
    val kendra = plan.kendra.ifBlank { profile?.kendra.orEmpty() }
    val talukaDistrict = listOf(plan.taluka, plan.district).filter { it.isNotBlank() }.joinToString(", ")
      .ifBlank { profile?.talukaDistrict.orEmpty() }

    sb.appendLine("स्मार्ट मासिक नियोजन पत्रक")
    sb.appendLine(
      listOf(
        "शाळा", school,
        "केंद्र", kendra,
        "तालुका/जिल्हा", talukaDistrict,
        "शिक्षक", profile?.fullName.orEmpty(),
      ).joinToString(",") { esc(it) }
    )
    sb.appendLine(
      listOf(
        "महिना", plan.monthName,
        "शैक्षणिक वर्ष", plan.academicYear,
        "इयत्ता", plan.standard,
        "विषय", plan.subject,
        "कामाचे दिवस", plan.workingDays.toString(),
      ).joinToString(",") { esc(it) }
    )
    sb.appendLine(
      listOf(
        "विषय",
        "घटक / पाठ",
        "आशय",
        "अध्ययन निष्पत्ती",
        "सूक्ष्म निष्पत्ती",
        "शिक्षक मार्गदर्शित",
        "गटकार्य",
        "वैयक्तिक सराव",
        "साहित्य व तयारी",
        "मूल्यमापन",
        "पालक उपक्रम",
      ).joinToString(",") { esc(it) }
    )
    entries.forEach { e ->
      sb.appendLine(
        listOf(
          e.subjectName.ifBlank { plan.subject },
          e.displayLessonUnit,
          e.displayContent,
          e.learningOutcomes,
          e.microOutcomes,
          e.teacherGuidedSession.ifBlank { e.teachingMethod },
          e.groupWorkSession,
          e.displayIndividualPractice,
          e.displayMaterials,
          e.displayAssessment,
          e.parentActivities,
        ).joinToString(",") { esc(it) }
      )
    }
    return sb.toString()
  }

  fun parseEntriesFromCsv(csvContent: String, planId: String): List<PlanEntry> {
    val lines = csvContent.lines().filter { it.isNotBlank() }
    val headerIdx = lines.indexOfFirst { it.contains("घटक / पाठ") || it.contains("अध्ययन निष्पत्ती") }
    if (headerIdx == -1 || headerIdx + 1 >= lines.size) return emptyList()
    return lines.drop(headerIdx + 1).mapIndexedNotNull { idx, line ->
      val cols = parseCsvLine(line)
      if (cols.size < 2) null
      else {
        PlanEntry(
          id = "csv_$idx",
          planId = planId,
          subjectName = cols.getOrElse(0) { "" },
          lessonUnit = cols.getOrElse(1) { "" },
          unitName = cols.getOrElse(1) { "" },
          content = cols.getOrElse(2) { "" },
          learningOutcomes = cols.getOrElse(3) { "" },
          microOutcomes = cols.getOrElse(4) { "" },
          teacherGuidedSession = cols.getOrElse(5) { "" },
          groupWorkSession = cols.getOrElse(6) { "" },
          individualPractice = cols.getOrElse(7) { "" },
          materialsAndPrep = cols.getOrElse(8) { "" },
          assessment = cols.getOrElse(9) { "" },
          parentActivities = cols.getOrElse(10) { "" },
          orderIndex = idx.toLong(),
        )
      }
    }
  }

  private fun parseCsvLine(line: String): List<String> {
    val result = mutableListOf<String>()
    val current = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
      val c = line[i]
      if (c == '"') {
        if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
          current.append('"')
          i++
        } else {
          inQuotes = !inQuotes
        }
      } else if (c == ',' && !inQuotes) {
        result.add(current.toString())
        current.clear()
      } else {
        current.append(c)
      }
      i++
    }
    result.add(current.toString())
    return result
  }

  fun exportPdfFile(
    context: Context,
    plan: MonthlyPlan,
    entries: List<PlanEntry>,
    profile: UserProfile?,
  ): File {
    val exportDir = File(context.cacheDir, "patrak_exports").apply { mkdirs() }
    val baseName = sanitizeFileName("${plan.monthName}_${plan.academicYear}_${plan.standard}_${plan.subject}")
    val pdfFile = File(exportDir, "$baseName.pdf")

    val typeface = ResourcesCompat.getFont(context, R.font.noto_sans_devanagari) ?: Typeface.DEFAULT
    val boldTypeface = Typeface.create(typeface, Typeface.BOLD)

    val pageWidth = 842
    val pageHeight = 595
    val margin = 20f
    val contentWidth = pageWidth - margin * 2 // 802f

    val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#1E3A8A")
      textSize = 13.5f
      this.typeface = boldTypeface
    }
    val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#0F172A")
      textSize = 8.5f
      this.typeface = typeface
    }
    val headerTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      textSize = 7.2f
      this.typeface = boldTypeface
    }
    val cellTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#0F172A")
      textSize = 7.0f
      this.typeface = typeface
    }
    val headerBgPaint = Paint().apply {
      color = Color.parseColor("#1E3A8A")
      style = Paint.Style.FILL
    }
    val stripePaint = Paint().apply {
      color = Color.parseColor("#F3F6FB")
      style = Paint.Style.FILL
    }
    val borderPaint = Paint().apply {
      color = Color.parseColor("#CBD5E1")
      style = Paint.Style.STROKE
      strokeWidth = 0.7f
    }
    val accentLinePaint = Paint().apply {
      color = Color.parseColor("#C2410C")
      style = Paint.Style.STROKE
      strokeWidth = 1.6f
    }

    // 10 columns totaling 802f across A4 Landscape
    val colWidths = floatArrayOf(
      82f, // 1. विषय व घटक/पाठ
      76f, // 2. आशय
      88f, // 3. अध्ययन निष्पत्ती
      82f, // 4. सूक्ष्म निष्पत्ती
      84f, // 5. शिक्षक मार्गदर्शित
      76f, // 6. गटकार्य
      78f, // 7. वैयक्तिक सराव
      78f, // 8. साहित्य व तयारी
      78f, // 9. मूल्यमापन
      80f, // 10. पालक उपक्रम
    )
    val colHeaders = listOf(
      "विषय व घटक",
      "आशय",
      "अध्ययन निष्पत्ती",
      "सूक्ष्म निष्पत्ती",
      "शिक्षक मार्गदर्शित",
      "गटकार्य",
      "वैयक्तिक सराव",
      "साहित्य व तयारी",
      "मूल्यमापन",
      "पालक उपक्रम",
    )

    val school = plan.schoolName.ifBlank { profile?.schoolName.orEmpty() }.ifBlank { "—" }
    val kendra = plan.kendra.ifBlank { profile?.kendra.orEmpty() }.ifBlank { "—" }
    val talukaDistrict = listOf(plan.taluka, plan.district).filter { it.isNotBlank() }.joinToString(", ")
      .ifBlank { profile?.talukaDistrict.orEmpty() }.ifBlank { "—" }

    val pdfDoc = PdfDocument()
    var pageNumber = 1

    fun drawPageHeader(canvas: android.graphics.Canvas): Float {
      var y = margin
      canvas.drawText("मासिक नियोजन पत्रक (१० स्तंभी तक्ता) — ${plan.monthName} (${plan.academicYear})", margin, y + 12f, titlePaint)
      y += 18f
      canvas.drawLine(margin, y, pageWidth - margin, y, accentLinePaint)
      y += 11f
      canvas.drawText("शाळा: $school  |  केंद्र: $kendra  |  तालुका/जिल्हा: $talukaDistrict", margin, y, metaPaint)
      y += 12f
      canvas.drawText("इयत्ता: ${plan.standard}  |  विषय: ${plan.subject}  |  कामाचे दिवस: ${plan.workingDays}  |  पृष्ठ $pageNumber", margin, y, metaPaint)
      y += 10f

      val headerHeight = 24f
      canvas.drawRect(margin, y, margin + contentWidth, y + headerHeight, headerBgPaint)
      var x = margin
      colHeaders.forEachIndexed { idx, label ->
        val w = colWidths[idx]
        val layout = StaticLayout.Builder.obtain(label, 0, label.length, headerTextPaint, (w - 4).toInt().coerceAtLeast(10))
          .setAlignment(Layout.Alignment.ALIGN_CENTER)
          .build()
        canvas.save()
        canvas.translate(x + 2f, y + (headerHeight - layout.height) / 2f)
        layout.draw(canvas)
        canvas.restore()
        canvas.drawRect(x, y, x + w, y + headerHeight, borderPaint)
        x += w
      }
      return y + headerHeight
    }

    var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
    var page = pdfDoc.startPage(pageInfo)
    var canvas = page.canvas
    var currentY = drawPageHeader(canvas)

    val rowsToRender = entries.ifEmpty {
      listOf(PlanEntry(lessonUnit = "कोणताही घटक जोडलेला नाही"))
    }

    rowsToRender.forEachIndexed { index, e ->
      val col1 = buildString {
        if (e.subjectName.isNotBlank()) append("[").append(e.subjectName).append("]\n")
        append(e.displayLessonUnit.ifBlank { "—" })
      }
      val cells = listOf(
        col1,
        e.displayContent.ifBlank { "—" },
        e.learningOutcomes.ifBlank { "—" },
        e.microOutcomes.ifBlank { "—" },
        e.teacherGuidedSession.ifBlank { e.teachingMethod }.ifBlank { "—" },
        e.groupWorkSession.ifBlank { "—" },
        e.displayIndividualPractice.ifBlank { "—" },
        e.displayMaterials.ifBlank { "—" },
        e.displayAssessment.ifBlank { "—" },
        e.parentActivities.ifBlank { "—" },
      )

      val layouts = cells.mapIndexed { colIdx, text ->
        val w = (colWidths[colIdx] - 6f).toInt().coerceAtLeast(10)
        StaticLayout.Builder.obtain(text, 0, text.length, cellTextPaint, w)
          .setLineSpacing(1.2f, 1.0f)
          .build()
      }
      val rowHeight = (layouts.maxOf { it.height } + 10f).coerceAtLeast(24f)

      if (currentY + rowHeight > pageHeight - 30f) {
        pdfDoc.finishPage(page)
        pageNumber++
        pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        page = pdfDoc.startPage(pageInfo)
        canvas = page.canvas
        currentY = drawPageHeader(canvas)
      }

      if (index % 2 == 1) {
        canvas.drawRect(margin, currentY, margin + contentWidth, currentY + rowHeight, stripePaint)
      }
      var x = margin
      layouts.forEachIndexed { colIdx, layout ->
        val w = colWidths[colIdx]
        canvas.save()
        canvas.translate(x + 3f, currentY + 5f)
        layout.draw(canvas)
        canvas.restore()
        canvas.drawRect(x, currentY, x + w, currentY + rowHeight, borderPaint)
        x += w
      }
      currentY += rowHeight
    }

    val footerY = (currentY + 24f).coerceAtMost(pageHeight - 16f)
    canvas.drawText("शिक्षक स्वाक्षरी: ____________________", margin, footerY, metaPaint)
    canvas.drawText("मुख्याध्यापक स्वाक्षरी व शिक्का: ____________________", pageWidth - margin - 240f, footerY, metaPaint)
    pdfDoc.finishPage(page)

    FileOutputStream(pdfFile).use { pdfDoc.writeTo(it) }
    pdfDoc.close()
    return pdfFile
  }

  fun exportWordDocFile(
    context: Context,
    plan: MonthlyPlan,
    entries: List<PlanEntry>,
    profile: UserProfile?,
  ): File {
    val exportDir = File(context.cacheDir, "patrak_exports").apply { mkdirs() }
    val baseName = sanitizeFileName("${plan.monthName}_${plan.academicYear}_${plan.standard}_${plan.subject}")
    val docFile = File(exportDir, "$baseName.doc")

    val school = plan.schoolName.ifBlank { profile?.schoolName.orEmpty() }.ifBlank { "—" }
    val kendra = plan.kendra.ifBlank { profile?.kendra.orEmpty() }.ifBlank { "—" }
    val talukaDistrict = listOf(plan.taluka, plan.district).filter { it.isNotBlank() }.joinToString(", ")
      .ifBlank { profile?.talukaDistrict.orEmpty() }.ifBlank { "—" }

    val html = buildString {
      append("<html xmlns:o='urn:schemas-microsoft-com:office:office' xmlns:w='urn:schemas-microsoft-com:office:word'>")
      append("<head><meta charset='utf-8'/><style>")
      append("@page { size: A4 landscape; margin: 12mm; }")
      append("body { font-family: 'Noto Sans Devanagari', Arial, sans-serif; font-size: 10pt; color: #0F172A; }")
      append("h2 { color: #1E3A8A; margin-bottom: 4px; }")
      append("p.meta { font-size: 9.5pt; margin: 2px 0 8px 0; }")
      append("table { border-collapse: collapse; width: 100%; table-layout: fixed; }")
      append("th { background: #1E3A8A; color: #FFFFFF; font-size: 8.5pt; padding: 5px; border: 1px solid #94A3B8; text-align: left; }")
      append("td { font-size: 8.5pt; padding: 5px; border: 1px solid #CBD5E1; vertical-align: top; }")
      append("tr:nth-child(even) td { background: #F8FAFC; }")
      append("</style></head><body>")
      append("<h2>मासिक नियोजन पत्रक — ${escapeHtml(plan.monthName)} (${escapeHtml(plan.academicYear)})</h2>")
      append("<p class='meta'><b>शाळा:</b> ${escapeHtml(school)} | <b>केंद्र:</b> ${escapeHtml(kendra)} | <b>तालुका/जिल्हा:</b> ${escapeHtml(talukaDistrict)}<br/>")
      append("<b>इयत्ता:</b> ${escapeHtml(plan.standard)} | <b>विषय:</b> ${escapeHtml(plan.subject)} | <b>कामाचे दिवस:</b> ${plan.workingDays}</p>")
      if (plan.workingDaysInfo.isNotBlank()) {
        append("<p class='meta'>${escapeHtml(plan.workingDaysInfo)}</p>")
      }
      append("<table><thead><tr>")
      listOf(
        "विषय व घटक", "आशय", "अध्ययन निष्पत्ती", "सूक्ष्म निष्पत्ती",
        "शिक्षक मार्गदर्शित", "गटकार्य", "वैयक्तिक सराव", "साहित्य व तयारी",
        "मूल्यमापन", "पालक उपक्रम"
      ).forEach { append("<th>$it</th>") }
      append("</tr></thead><tbody>")
      entries.forEach { e ->
        val col1 = if (e.subjectName.isNotBlank()) "[${e.subjectName}] ${e.displayLessonUnit}" else e.displayLessonUnit
        append("<tr>")
        listOf(
          col1,
          e.displayContent,
          e.learningOutcomes,
          e.microOutcomes,
          e.teacherGuidedSession.ifBlank { e.teachingMethod },
          e.groupWorkSession,
          e.displayIndividualPractice,
          e.displayMaterials,
          e.displayAssessment,
          e.parentActivities,
        ).forEach { cell ->
          append("<td>${escapeHtml(cell.ifBlank { "—" })}</td>")
        }
        append("</tr>")
      }
      append("</tbody></table>")
      append("<p style='margin-top:24px;'>शिक्षक स्वाक्षरी: ____________________ &nbsp;&nbsp;&nbsp;&nbsp; मुख्याध्यापक स्वाक्षरी व शिक्का: ____________________</p>")
      append("</body></html>")
    }

    FileOutputStream(docFile).use { it.write(html.toByteArray(Charsets.UTF_8)) }
    return docFile
  }

  fun exportCsvFile(context: Context, title: String, csvContent: String): File {
    val exportDir = File(context.cacheDir, "patrak_exports").apply { mkdirs() }
    val safeName = sanitizeFileName(title.removeSuffix(".csv").removeSuffix(".pdf").removeSuffix(".doc"))
    val csvFile = File(exportDir, "$safeName.csv")
    FileOutputStream(csvFile).use { out ->
      out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
      out.write(csvContent.toByteArray(Charsets.UTF_8))
    }
    return csvFile
  }

  fun copyPlanTextToClipboard(
    context: Context,
    plan: MonthlyPlan,
    entries: List<PlanEntry>,
    profile: UserProfile?,
  ) {
    val school = plan.schoolName.ifBlank { profile?.schoolName.orEmpty() }.ifBlank { "—" }
    val text = buildString {
      appendLine("मासिक नियोजन पत्रक — ${plan.monthName} (${plan.academicYear})")
      appendLine("शाळा: $school | इयत्ता: ${plan.standard} | विषय: ${plan.subject}")
      appendLine("कामाचे दिवस: ${plan.workingDays}")
      appendLine("--------------------------------------------------")
      entries.forEachIndexed { idx, e ->
        appendLine("${idx + 1}. [${e.subjectName.ifBlank { plan.subject }}] ${e.displayLessonUnit}")
        if (e.displayContent.isNotBlank()) appendLine("   • आशय: ${e.displayContent}")
        if (e.learningOutcomes.isNotBlank()) appendLine("   • अध्ययन निष्पत्ती: ${e.learningOutcomes}")
        if (e.microOutcomes.isNotBlank()) appendLine("   • सूक्ष्म निष्पत्ती: ${e.microOutcomes}")
        if (e.teacherGuidedSession.isNotBlank()) appendLine("   • शिक्षक मार्गदर्शित: ${e.teacherGuidedSession}")
        if (e.groupWorkSession.isNotBlank()) appendLine("   • गटकार्य: ${e.groupWorkSession}")
        if (e.displayIndividualPractice.isNotBlank()) appendLine("   • वैयक्तिक सराव: ${e.displayIndividualPractice}")
        if (e.displayMaterials.isNotBlank()) appendLine("   • साहित्य व तयारी: ${e.displayMaterials}")
        if (e.displayAssessment.isNotBlank()) appendLine("   • मूल्यमापन: ${e.displayAssessment}")
        if (e.parentActivities.isNotBlank()) appendLine("   • पालक उपक्रम: ${e.parentActivities}")
        appendLine()
      }
    }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText("Mashik Niyojan Patrak", text))
  }

  fun exportFromRecord(context: Context, record: GeneratedFileRecord): File {
    val plan = MonthlyPlan(
      id = record.planId,
      title = record.title,
      monthName = record.monthName,
      academicYear = record.academicYear,
      standard = record.standard,
      subject = record.subject,
      schoolName = record.schoolName,
      workingDays = 22L,
    )
    val profile = UserProfile(fullName = record.teacherName, schoolName = record.schoolName)
    val entries = parseEntriesFromCsv(record.csvContent, record.planId)
    return when (record.formatEnum) {
      ExportFileFormat.CSV -> exportCsvFile(context, record.title, record.csvContent)
      ExportFileFormat.DOC -> exportWordDocFile(context, plan, entries, profile)
      ExportFileFormat.PDF -> exportPdfFile(context, plan, entries, profile)
    }
  }

  fun shareExportedFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
      type = mimeType
      putExtra(Intent.EXTRA_STREAM, uri)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, chooserTitle))
  }
}
