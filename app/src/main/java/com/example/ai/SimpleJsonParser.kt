package com.example.ai

/**
 * Pure Kotlin RFC 8259 JSON parser used by AI response parsing so unit parsing and
 * validation work identically on Android runtime and pure JVM unit tests without
 * depending on Android framework org.json stubs.
 */
internal object SimpleJsonParser {

  fun parseObject(raw: String): Map<String, Any?> {
    val clean = stripMarkdownCodeFences(raw).trim()
    val reader = Reader(clean)
    val value = reader.readValue()
    @Suppress("UNCHECKED_CAST")
    return value as? Map<String, Any?>
      ?: throw IllegalArgumentException("JSON मजकूर ऑब्जेक्ट स्वरूपात नाही.")
  }

  private fun stripMarkdownCodeFences(input: String): String {
    val trimmed = input.trim()
    if (!trimmed.startsWith("```")) return trimmed
    val firstNewline = trimmed.indexOf('\n')
    if (firstNewline == -1) return trimmed
    val withoutStart = trimmed.substring(firstNewline + 1)
    val endFence = withoutStart.lastIndexOf("```")
    return if (endFence >= 0) withoutStart.substring(0, endFence) else withoutStart
  }

  private class Reader(private val src: String) {
    private var pos = 0

    fun readValue(): Any? {
      skipWhitespace()
      if (pos >= src.length) throw IllegalArgumentException("अपूर्ण JSON प्रतिसाद.")
      return when (val ch = src[pos]) {
        '{' -> readObject()
        '[' -> readArray()
        '"' -> readString()
        't', 'f' -> readBoolean()
        'n' -> readNull()
        '-', in '0'..'9' -> readNumber()
        else -> throw IllegalArgumentException("अवैध JSON अक्षर '$ch' स्थान $pos वर.")
      }
    }

    private fun readObject(): Map<String, Any?> {
      pos++ // '{'
      val map = linkedMapOf<String, Any?>()
      skipWhitespace()
      if (pos < src.length && src[pos] == '}') {
        pos++
        return map
      }
      while (pos < src.length) {
        skipWhitespace()
        if (pos >= src.length || src[pos] != '"') {
          throw IllegalArgumentException("JSON key अपेक्षित होते स्थान $pos वर.")
        }
        val key = readString()
        skipWhitespace()
        if (pos >= src.length || src[pos] != ':') {
          throw IllegalArgumentException("':' अपेक्षित होते स्थान $pos वर.")
        }
        pos++ // ':'
        map[key] = readValue()
        skipWhitespace()
        if (pos >= src.length) throw IllegalArgumentException("'}' अपेक्षित होते.")
        when (src[pos]) {
          ',' -> pos++
          '}' -> {
            pos++
            return map
          }
          else -> throw IllegalArgumentException("',' किंवा '}' अपेक्षित होते स्थान $pos वर.")
        }
      }
      throw IllegalArgumentException("JSON ऑब्जेक्ट बंद झाले नाही.")
    }

    private fun readArray(): List<Any?> {
      pos++ // '['
      val list = mutableListOf<Any?>()
      skipWhitespace()
      if (pos < src.length && src[pos] == ']') {
        pos++
        return list
      }
      while (pos < src.length) {
        list.add(readValue())
        skipWhitespace()
        if (pos >= src.length) throw IllegalArgumentException("']' अपेक्षित होते.")
        when (src[pos]) {
          ',' -> pos++
          ']' -> {
            pos++
            return list
          }
          else -> throw IllegalArgumentException("',' किंवा ']' अपेक्षित होते स्थान $pos वर.")
        }
      }
      throw IllegalArgumentException("JSON यादी बंद झाली नाही.")
    }

    private fun readString(): String {
      pos++ // '"'
      val sb = StringBuilder()
      while (pos < src.length) {
        val ch = src[pos++]
        if (ch == '"') return sb.toString()
        if (ch == '\\') {
          if (pos >= src.length) throw IllegalArgumentException("अपूर्ण escape sequence.")
          when (val esc = src[pos++]) {
            '"' -> sb.append('"')
            '\\' -> sb.append('\\')
            '/' -> sb.append('/')
            'b' -> sb.append('\b')
            'f' -> sb.append('\u000C')
            'n' -> sb.append('\n')
            'r' -> sb.append('\r')
            't' -> sb.append('\t')
            'u' -> {
              if (pos + 4 > src.length) throw IllegalArgumentException("अपूर्ण unicode escape.")
              val hex = src.substring(pos, pos + 4)
              sb.append(hex.toInt(16).toChar())
              pos += 4
            }
            else -> sb.append(esc)
          }
        } else {
          sb.append(ch)
        }
      }
      throw IllegalArgumentException("JSON मजकूर बंद झाला नाही.")
    }

    private fun readBoolean(): Boolean {
      return if (src.startsWith("true", pos)) {
        pos += 4
        true
      } else if (src.startsWith("false", pos)) {
        pos += 5
        false
      } else {
        throw IllegalArgumentException("अवैध boolean मूल्य स्थान $pos वर.")
      }
    }

    private fun readNull(): Any? {
      if (src.startsWith("null", pos)) {
        pos += 4
        return null
      }
      throw IllegalArgumentException("अवैध null मूल्य स्थान $pos वर.")
    }

    private fun readNumber(): Number {
      val start = pos
      if (src[pos] == '-') pos++
      while (pos < src.length && src[pos].isDigit()) pos++
      var isDouble = false
      if (pos < src.length && src[pos] == '.') {
        isDouble = true
        pos++
        while (pos < src.length && src[pos].isDigit()) pos++
      }
      if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
        isDouble = true
        pos++
        if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
        while (pos < src.length && src[pos].isDigit()) pos++
      }
      val raw = src.substring(start, pos)
      return if (isDouble) raw.toDouble() else raw.toLong()
    }

    private fun skipWhitespace() {
      while (pos < src.length && src[pos].isWhitespace()) pos++
    }
  }
}

internal fun Map<String, Any?>.str(key: String): String =
  (this[key] as? String)?.trim().orEmpty()

internal fun Map<String, Any?>.bool(key: String, default: Boolean = false): Boolean =
  when (val v = this[key]) {
    is Boolean -> v
    is String -> v.equals("true", ignoreCase = true)
    else -> default
  }

internal fun Map<String, Any?>.obj(key: String): Map<String, Any?>? {
  @Suppress("UNCHECKED_CAST")
  return this[key] as? Map<String, Any?>
}

internal fun Map<String, Any?>.arr(key: String): List<Any?> =
  (this[key] as? List<Any?>).orEmpty()
