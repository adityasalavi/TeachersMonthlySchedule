package com.example.export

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
    sb.appendLine("मासिक नियोजन पत्रक")
    sb.appendLine(
      listOf(
        "शाळा", profile?.schoolName.orEmpty(),
        "शिक्षक", profile?.fullName.orEmpty(),
        "पदनाम", profile?.designation.orEmpty(),
        "UDISE", profile?.udiseCode.orEmpty(),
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
        "अ.क्र.",
        "आठवडा",
        "घटक / पाठ",
        "उपघटक",
        "अध्ययन निष्पत्ती",
        "अध्यापन पद्धती",
        "शैक्षणिक साहित्य",
        "मूल्यमापन",
        "स्वाध्याय / उपक्रम",
        "तासिका",
        "स्थिती",
      ).joinToString(",") { esc(it) }
    )
    entries.forEachIndexed { idx, entry ->
      val statusLabel = if (entry.completed) "पूर्ण" else "नियोजित"
      sb.appendLine(
        listOf(
          (idx + 1).toString(),
          entry.weekLabel,
          entry.unitName,
          entry.subUnit,
          entry.learningOutcomes,
          entry.teachingMethod,
          entry.teachingAids,
          entry.evaluationMethod,
          entry.homeworkActivity,
          entry.periodsCount.toString(),
          statusLabel,
        ).joinToString(",") { esc(it) }
      )
    }
    return sb.toString()
  }

  fun parseEntriesFromCsv(csvContent: String, planId: String): List<PlanEntry> {
    val lines = csvContent.lines().filter { it.isNotBlank() }
    val headerIdx = lines.indexOfFirst { it.contains("घटक / पाठ") || it.contains("आठवडा") }
    if (headerIdx == -1 || headerIdx + 1 >= lines.size) return emptyList()
    return lines.drop(headerIdx + 1).mapIndexedNotNull { idx, line ->
      val cols = parseCsvLine(line)
      if (cols.size < 3) null
      else {
        PlanEntry(
          id = "csv_$idx",
          planId = planId,
          weekLabel = cols.getOrElse(1) { "आठवडा ${idx + 1}" },
          unitName = cols.getOrElse(2) { "" },
          subUnit = cols.getOrElse(3) { "" },
          learningOutcomes = cols.getOrElse(4) { "" },
          teachingMethod = cols.getOrElse(5) { "" },
          teachingAids = cols.getOrElse(6) { "" },
          evaluationMethod = cols.getOrElse(7) { "" },
          homeworkActivity = cols.getOrElse(8) { "" },
          periodsCount = cols.getOrElse(9) { "0" }.toLongOrNull() ?: 0L,
          completed = cols.getOrElse(10) { "" }.contains("पूर्ण"),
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
    val margin = 28f
    val contentWidth = pageWidth - margin * 2

    val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#1E2952")
      textSize = 15f
      this.typeface = boldTypeface
    }
    val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#181D2E")
      textSize = 9.5f
      this.typeface = typeface
    }
    val headerTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.WHITE
      textSize = 8.5f
      this.typeface = boldTypeface
    }
    val cellTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      color = Color.parseColor("#181D2E")
      textSize = 8.2f
      this.typeface = typeface
    }
    val headerBgPaint = Paint().apply {
      color = Color.parseColor("#1E2952")
      style = Paint.Style.FILL
    }
    val stripePaint = Paint().apply {
      color = Color.parseColor("#F5F7FC")
      style = Paint.Style.FILL
    }
    val borderPaint = Paint().apply {
      color = Color.parseColor("#B8C0D6")
      style = Paint.Style.STROKE
      strokeWidth = 0.8f
    }
    val accentLinePaint = Paint().apply {
      color = Color.parseColor("#D95D24")
      style = Paint.Style.STROKE
      strokeWidth = 2f
    }

    val colWidths = floatArrayOf(
      28f,  // अ.क्र.
      64f,  // आठवडा
      115f, // घटक / उपघटक
      165f, // अध्ययन निष्पत्ती
      105f, // अध्यापन पद्धती
      105f, // शैक्षणिक साहित्य
      146f, // मूल्यमापन व स्वाध्याय
      58f,  // तासिका / स्थिती
    )
    val colHeaders = listOf(
      "अ.क्र.",
      "आठवडा",
      "घटक व उपघटक",
      "अध्ययन निष्पत्ती",
      "अध्यापन पद्धती",
      "शैक्षणिक साहित्य",
      "मूल्यमापन व स्वाध्याय",
      "तासिका",
    )

    val pdfDoc = PdfDocument()
    var pageNumber = 1

    fun drawPageHeader(canvas: android.graphics.Canvas): Float {
      var y = margin
      canvas.drawText("मासिक नियोजन पत्रक — ${plan.monthName} (${plan.academicYear})", margin, y + 14f, titlePaint)
      y += 22f
      canvas.drawLine(margin, y, pageWidth - margin, y, accentLinePaint)
      y += 12f

      val schoolText = "शाळा: ${profile?.schoolName?.ifBlank { "—" } ?: "—"}   |   शिक्षक: ${profile?.fullName?.ifBlank { "—" } ?: "—"} (${profile?.designation?.ifBlank { "उपशिक्षक" } ?: "उपशिक्षक"})"
      canvas.drawText(schoolText, margin, y, metaPaint)
      y += 14f
      val planMeta = "इयत्ता: ${plan.standard}   |   विषय: ${plan.subject}   |   कामाचे दिवस: ${plan.workingDays}   |   पृष्ठ $pageNumber"
      canvas.drawText(planMeta, margin, y, metaPaint)
      y += 12f

      val headerHeight = 24f
      canvas.drawRect(margin, y, margin + contentWidth, y + headerHeight, headerBgPaint)
      var x = margin
      colHeaders.forEachIndexed { idx, label ->
        val w = colWidths[idx]
        val layout = StaticLayout.Builder.obtain(label, 0, label.length, headerTextPaint, (w - 6).toInt().coerceAtLeast(10))
          .setAlignment(Layout.Alignment.ALIGN_CENTER)
          .build()
        canvas.save()
        canvas.translate(x + 3f, y + (headerHeight - layout.height) / 2f)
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
      listOf(PlanEntry(weekLabel = "—", unitName = "कोणतेही घटक नोंदवलेले नाहीत", periodsCount = 0))
    }

    rowsToRender.forEachIndexed { index, entry ->
      val unitCombined = buildString {
        append(entry.unitName)
        if (entry.subUnit.isNotBlank()) {
          append("\nउपघटक: ").append(entry.subUnit)
        }
      }
      val evalCombined = buildString {
        if (entry.evaluationMethod.isNotBlank()) append(entry.evaluationMethod)
        if (entry.homeworkActivity.isNotBlank()) {
          if (isNotEmpty()) append("\n")
          append("स्वाध्याय: ").append(entry.homeworkActivity)
        }
      }.ifBlank { "—" }

      val cells = listOf(
        "${index + 1}",
        entry.weekLabel.ifBlank { "—" },
        unitCombined.ifBlank { "—" },
        entry.learningOutcomes.ifBlank { "—" },
        entry.teachingMethod.ifBlank { "—" },
        entry.teachingAids.ifBlank { "—" },
        evalCombined,
        "${entry.periodsCount}\n(${if (entry.completed) "पूर्ण" else "नियोजित"})",
      )

      val layouts = cells.mapIndexed { colIdx, text ->
        val w = (colWidths[colIdx] - 8f).toInt().coerceAtLeast(10)
        StaticLayout.Builder.obtain(text, 0, text.length, cellTextPaint, w)
          .setAlignment(if (colIdx == 0 || colIdx == 7) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
          .setLineSpacing(1.5f, 1.0f)
          .build()
      }

      val rowHeight = (layouts.maxOf { it.height } + 12f).coerceAtLeast(28f)
      if (currentY + rowHeight > pageHeight - 36f) {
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
        canvas.translate(x + 4f, currentY + 6f)
        layout.draw(canvas)
        canvas.restore()
        canvas.drawRect(x, currentY, x + w, currentY + rowHeight, borderPaint)
        x += w
      }
      currentY += rowHeight
    }

    // Signature footer on final page
    val footerY = (currentY + 28f).coerceAtMost(pageHeight - 24f)
    canvas.drawText("शिक्षकाची स्वाक्षरी: ____________________", margin, footerY, metaPaint)
    canvas.drawText("मुख्याध्यापक स्वाक्षरी व शिक्का: ____________________", pageWidth - margin - 260f, footerY, metaPaint)
    pdfDoc.finishPage(page)

    FileOutputStream(pdfFile).use { out ->
      pdfDoc.writeTo(out)
    }
    pdfDoc.close()
    return pdfFile
  }

  fun exportCsvFile(
    context: Context,
    title: String,
    csvContent: String,
  ): File {
    val exportDir = File(context.cacheDir, "patrak_exports").apply { mkdirs() }
    val safeName = sanitizeFileName(title.removeSuffix(".csv").removeSuffix(".pdf"))
    val csvFile = File(exportDir, "$safeName.csv")
    FileOutputStream(csvFile).use { out ->
      // Write UTF-8 BOM so Microsoft Excel / Google Sheets reads Marathi Devanagari cleanly
      out.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
      out.write(csvContent.toByteArray(Charsets.UTF_8))
    }
    return csvFile
  }

  fun exportFromRecord(context: Context, record: GeneratedFileRecord): File {
    return if (record.fileFormat == "CSV") {
      exportCsvFile(context, record.title, record.csvContent)
    } else {
      val plan = MonthlyPlan(
        id = record.planId,
        title = record.title,
        monthName = record.monthName,
        academicYear = record.academicYear,
        standard = record.standard,
        subject = record.subject,
        workingDays = 22L,
      )
      val profile = UserProfile(
        fullName = record.teacherName,
        schoolName = record.schoolName,
      )
      val entries = parseEntriesFromCsv(record.csvContent, record.planId)
      exportPdfFile(context, plan, entries, profile)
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
