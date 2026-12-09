package com.example.export

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import org.json.JSONArray
import org.json.JSONObject

data class ImportedRowDraft(
  val weekLabel: String,
  val unitName: String,
  val subUnit: String,
  val learningOutcomes: String,
  val teachingMethod: String,
  val teachingAids: String,
  val evaluationMethod: String,
  val homeworkActivity: String,
  val periodsCount: Int,
  val completed: Boolean,
)

data class ImportedFileResult(
  val fileName: String,
  val rows: List<ImportedRowDraft>,
)

object FileImportParser {

  fun readAndParseUri(context: Context, uri: Uri): Result<ImportedFileResult> {
    return try {
      val fileName = queryDisplayName(context, uri) ?: "uploaded_file"
      val rawText = context.contentResolver.openInputStream(uri)?.use { stream ->
        stream.bufferedReader(Charsets.UTF_8).readText()
      }.orEmpty().trimStart('\uFEFF')

      if (rawText.isBlank()) {
        return Result.failure(IllegalArgumentException("निवडलेली फाइल रिकामी आहे."))
      }

      val rows = when {
        fileName.endsWith(".json", ignoreCase = true) ||
          rawText.trimStart().startsWith("[") ||
          rawText.trimStart().startsWith("{") -> parseJson(rawText)
        else -> parseDelimitedOrLines(rawText)
      }.take(200)

      if (rows.isEmpty()) {
        return Result.failure(
          IllegalArgumentException("फाइलमधून वैध नोंदी वाचता आल्या नाहीत. कृपया CSV, TXT किंवा JSON फाइल वापरा.")
        )
      }

      Result.success(ImportedFileResult(fileName = fileName, rows = rows))
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  private fun queryDisplayName(context: Context, uri: Uri): String? {
    return try {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (idx >= 0) cursor.getString(idx) else null
        } else null
      }
    } catch (_: Exception) {
      null
    }
  }

  private fun parseJson(raw: String): List<ImportedRowDraft> {
    val trimmed = raw.trim()
    val array = if (trimmed.startsWith("[")) {
      JSONArray(trimmed)
    } else {
      val obj = JSONObject(trimmed)
      obj.optJSONArray("entries")
        ?: obj.optJSONArray("rows")
        ?: obj.optJSONArray("data")
        ?: JSONArray()
    }
    val list = mutableListOf<ImportedRowDraft>()
    for (i in 0 until array.length()) {
      val item = array.optJSONObject(i) ?: continue
      val unit = item.optString("unitName").ifBlank {
        item.optString("unit").ifBlank {
          item.optString("topic").ifBlank {
            item.optString("title").ifBlank { item.optString("घटक") }
          }
        }
      }.trim()
      if (unit.isBlank()) continue
      list.add(
        ImportedRowDraft(
          weekLabel = item.optString("weekLabel").ifBlank {
            item.optString("week").ifBlank { "आठवडा ${(i % 5) + 1}" }
          }.trim().take(40),
          unitName = unit.take(200),
          subUnit = item.optString("subUnit").ifBlank { item.optString("उपघटक") }.trim().take(300),
          learningOutcomes = item.optString("learningOutcomes").ifBlank { item.optString("outcomes") }.trim().take(600),
          teachingMethod = item.optString("teachingMethod").ifBlank { item.optString("method") }.trim().take(300),
          teachingAids = item.optString("teachingAids").ifBlank { item.optString("aids") }.trim().take(300),
          evaluationMethod = item.optString("evaluationMethod").ifBlank { item.optString("evaluation") }.trim().take(300),
          homeworkActivity = item.optString("homeworkActivity").ifBlank { item.optString("homework") }.trim().take(400),
          periodsCount = item.optInt("periodsCount", 4).coerceIn(0, 100),
          completed = item.optBoolean("completed", false),
        )
      )
    }
    return list
  }

  private fun parseDelimitedOrLines(raw: String): List<ImportedRowDraft> {
    val lines = raw.lines().map { it.trim() }.filter { it.isNotBlank() }
    if (lines.isEmpty()) return emptyList()

    val delimiter = when {
      lines.any { it.contains('\t') } -> '\t'
      lines.any { it.contains(',') } -> ','
      else -> null
    }

    if (delimiter == null) {
      return lines.mapIndexed { idx, line ->
        ImportedRowDraft(
          weekLabel = "आठवडा ${(idx % 5) + 1}",
          unitName = line.take(200),
          subUnit = "",
          learningOutcomes = "",
          teachingMethod = "",
          teachingAids = "",
          evaluationMethod = "",
          homeworkActivity = "",
          periodsCount = 4,
          completed = false,
        )
      }
    }

    val headerIndex = lines.indexOfFirst { line ->
      val lower = line.lowercase()
      lower.contains("घटक") || lower.contains("unit") || lower.contains("topic") || lower.contains("आठवडा") || lower.contains("week")
    }
    val dataLines = if (headerIndex >= 0) lines.drop(headerIndex + 1) else lines

    val result = mutableListOf<ImportedRowDraft>()
    dataLines.forEachIndexed { idx, line ->
      val cols = splitCsvRow(line, delimiter).map { it.trim() }
      if (cols.isEmpty() || cols.all { it.isBlank() }) return@forEachIndexed

      // Support either full 11-column Patrak CSV or compact 2-5 column CSV
      val looksLikeFullPatrak = cols.size >= 4 && cols[0].all { it.isDigit() } && cols[0].isNotBlank()
      val draft = if (looksLikeFullPatrak) {
        val unit = cols.getOrElse(2) { "" }.ifBlank { cols.getOrElse(1) { "" } }
        if (unit.isBlank()) null
        else ImportedRowDraft(
          weekLabel = cols.getOrElse(1) { "आठवडा ${(idx % 5) + 1}" }.ifBlank { "आठवडा ${(idx % 5) + 1}" }.take(40),
          unitName = unit.take(200),
          subUnit = cols.getOrElse(3) { "" }.take(300),
          learningOutcomes = cols.getOrElse(4) { "" }.take(600),
          teachingMethod = cols.getOrElse(5) { "" }.take(300),
          teachingAids = cols.getOrElse(6) { "" }.take(300),
          evaluationMethod = cols.getOrElse(7) { "" }.take(300),
          homeworkActivity = cols.getOrElse(8) { "" }.take(400),
          periodsCount = (cols.getOrElse(9) { "4" }.toIntOrNull() ?: 4).coerceIn(0, 100),
          completed = cols.getOrElse(10) { "" }.let {
            it.contains("पूर्ण") || it.equals("true", ignoreCase = true) || it.equals("done", ignoreCase = true)
          },
        )
      } else if (cols.size == 1) {
        ImportedRowDraft(
          weekLabel = "आठवडा ${(idx % 5) + 1}",
          unitName = cols[0].take(200),
          subUnit = "",
          learningOutcomes = "",
          teachingMethod = "",
          teachingAids = "",
          evaluationMethod = "",
          homeworkActivity = "",
          periodsCount = 4,
          completed = false,
        )
      } else {
        val unit = cols.getOrElse(1) { "" }.ifBlank { cols[0] }
        if (unit.isBlank()) null
        else ImportedRowDraft(
          weekLabel = cols[0].ifBlank { "आठवडा ${(idx % 5) + 1}" }.take(40),
          unitName = unit.take(200),
          subUnit = cols.getOrElse(2) { "" }.take(300),
          learningOutcomes = cols.getOrElse(3) { "" }.take(600),
          teachingMethod = cols.getOrElse(4) { "" }.take(300),
          teachingAids = cols.getOrElse(5) { "" }.take(300),
          evaluationMethod = cols.getOrElse(6) { "" }.take(300),
          homeworkActivity = cols.getOrElse(7) { "" }.take(400),
          periodsCount = (cols.getOrElse(8) { "4" }.toIntOrNull() ?: 4).coerceIn(0, 100),
          completed = false,
        )
      }
      if (draft != null) result.add(draft)
    }
    return result
  }

  private fun splitCsvRow(line: String, delimiter: Char): List<String> {
    if (delimiter == '\t') return line.split('\t')
    val out = mutableListOf<String>()
    val sb = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
      val ch = line[i]
      if (ch == '"') {
        if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
          sb.append('"')
          i++
        } else {
          inQuotes = !inQuotes
        }
      } else if (ch == delimiter && !inQuotes) {
        out.add(sb.toString())
        sb.setLength(0)
      } else {
        sb.append(ch)
      }
      i++
    }
    out.add(sb.toString())
    return out
  }
}
