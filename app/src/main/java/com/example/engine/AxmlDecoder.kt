package com.example.engine

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class DecodedManifestInfo(
  val xmlText: String,
  val packageName: String,
  val versionName: String,
  val versionCode: Int,
  val minSdk: Int,
  val targetSdk: Int,
  val permissions: List<String>,
  val exportedComponents: List<String>,
)

/**
 * Pure-Kotlin Android Binary XML (AXML) parser for decoding AndroidManifest.xml
 * directly on-device without desktop tools.
 */
object AxmlDecoder {
  private const val CHUNK_AXML_FILE = 0x0003
  private const val CHUNK_STRING_POOL = 0x0001
  private const val CHUNK_RESOURCE_IDS = 0x0180
  private const val CHUNK_START_NAMESPACE = 0x0100
  private const val CHUNK_END_NAMESPACE = 0x0101
  private const val CHUNK_START_ELEMENT = 0x0102
  private const val CHUNK_END_ELEMENT = 0x0103
  private const val CHUNK_TEXT = 0x0104

  private const val TYPE_NULL = 0x00
  private const val TYPE_REFERENCE = 0x01
  private const val TYPE_ATTRIBUTE = 0x02
  private const val TYPE_STRING = 0x03
  private const val TYPE_FLOAT = 0x04
  private const val TYPE_DIMENSION = 0x05
  private const val TYPE_FRACTION = 0x06
  private const val TYPE_INT_DEC = 0x10
  private const val TYPE_INT_HEX = 0x11
  private const val TYPE_INT_BOOLEAN = 0x12

  fun decode(bytes: ByteArray): DecodedManifestInfo {
    // If already plain XML (e.g. Java App template), parse directly
    val head = bytes.take(64).toByteArray().toString(Charsets.UTF_8).trimStart()
    if (head.startsWith("<")) {
      return parsePlainXmlMetadata(bytes.toString(Charsets.UTF_8))
    }

    if (bytes.size < 8) {
      return DecodedManifestInfo("<!-- Invalid or empty binary XML -->", "unknown", "1.0", 1, 24, 35, emptyList(), emptyList())
    }

    return try {
      val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
      val fileType = buf.short.toInt() and 0xFFFF
      val headerSize = buf.short.toInt() and 0xFFFF
      val fileSize = buf.int
      if (fileType != CHUNK_AXML_FILE) {
        return parsePlainXmlMetadata(bytes.toString(Charsets.UTF_8))
      }

      buf.position(headerSize)
      var strings: List<String> = emptyList()
      val namespaces = mutableMapOf<String, String>()
      val xml = StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n")
      var indent = 0

      var packageName = "com.example.unknown"
      var versionName = "1.0"
      var versionCode = 1
      var minSdk = 24
      var targetSdk = 35
      val permissions = mutableListOf<String>()
      val exportedComponents = mutableListOf<String>()

      while (buf.position() + 8 <= bytes.size && buf.position() < fileSize) {
        val chunkStart = buf.position()
        val chunkType = buf.short.toInt() and 0xFFFF
        val chunkHeaderSize = buf.short.toInt() and 0xFFFF
        val chunkSize = buf.int
        if (chunkSize < 8 || chunkStart + chunkSize > bytes.size) break

        when (chunkType) {
          CHUNK_STRING_POOL -> {
            strings = parseStringPool(bytes, chunkStart, chunkHeaderSize)
          }
          CHUNK_RESOURCE_IDS -> {
            // Skip resource ID map
          }
          CHUNK_START_NAMESPACE -> {
            buf.int // lineNumber
            buf.int // comment
            val prefixIdx = buf.int
            val uriIdx = buf.int
            val prefix = strings.getOrNull(prefixIdx).orEmpty()
            val uri = strings.getOrNull(uriIdx).orEmpty()
            if (uri.isNotEmpty()) namespaces[uri] = prefix
          }
          CHUNK_END_NAMESPACE -> {
            // Skip
          }
          CHUNK_START_ELEMENT -> {
            buf.int // lineNumber
            buf.int // comment
            val nsIdx = buf.int
            val nameIdx = buf.int
            buf.short // attrStart
            val attrSize = buf.short.toInt() and 0xFFFF
            val attrCount = buf.short.toInt() and 0xFFFF
            buf.short // idIndex
            buf.short // classIndex
            buf.short // styleIndex

            val tagName = strings.getOrNull(nameIdx) ?: "node"
            val tagNs = if (nsIdx >= 0) namespaces[strings.getOrNull(nsIdx)] else null
            val fullTag = if (!tagNs.isNullOrEmpty()) "$tagNs:$tagName" else tagName

            xml.append("  ".repeat(indent)).append('<').append(fullTag)
            if (indent == 0 && namespaces.isNotEmpty()) {
              namespaces.forEach { (uri, prefix) ->
                if (prefix.isNotEmpty()) {
                  xml.append(" xmlns:$prefix=\"$uri\"")
                }
              }
            }

            var componentName = ""
            var isExported = false

            val attrBase = chunkStart + chunkHeaderSize
            for (i in 0 until attrCount) {
              val pos = attrBase + i * attrSize
              if (pos + 20 > bytes.size) break
              buf.position(pos)
              val attrNsIdx = buf.int
              val attrNameIdx = buf.int
              val attrRawValIdx = buf.int
              val valueSize = buf.short.toInt() and 0xFFFF
              buf.get() // res0
              val dataType = buf.get().toInt() and 0xFF
              val data = buf.int

              val attrNs = if (attrNsIdx >= 0) namespaces[strings.getOrNull(attrNsIdx)] else null
              val attrName = strings.getOrNull(attrNameIdx) ?: "attr_$i"
              val formattedName = if (!attrNs.isNullOrEmpty()) "$attrNs:$attrName" else attrName

              val attrValue = formatAttributeValue(dataType, data, attrRawValIdx, strings)
              xml.append('\n').append("  ".repeat(indent + 1))
                .append(formattedName).append("=\"").append(escapeXml(attrValue)).append('"')

              when {
                tagName == "manifest" && attrName == "package" -> packageName = attrValue
                tagName == "manifest" && attrName == "versionName" -> versionName = attrValue
                tagName == "manifest" && attrName == "versionCode" -> versionCode = attrValue.toIntOrNull() ?: 1
                tagName == "uses-sdk" && attrName == "minSdkVersion" -> minSdk = attrValue.toIntOrNull() ?: minSdk
                tagName == "uses-sdk" && attrName == "targetSdkVersion" -> targetSdk = attrValue.toIntOrNull() ?: targetSdk
                tagName == "uses-permission" && attrName == "name" -> permissions += attrValue
                attrName == "name" -> componentName = attrValue
                attrName == "exported" && attrValue == "true" -> isExported = true
              }
            }

            if (isExported && componentName.isNotBlank()) {
              exportedComponents += "$tagName: $componentName"
            }
            xml.append(">\n")
            indent++
          }
          CHUNK_END_ELEMENT -> {
            indent = (indent - 1).coerceAtLeast(0)
            buf.int // lineNumber
            buf.int // comment
            val nsIdx = buf.int
            val nameIdx = buf.int
            val tagName = strings.getOrNull(nameIdx) ?: "node"
            val tagNs = if (nsIdx >= 0) namespaces[strings.getOrNull(nsIdx)] else null
            val fullTag = if (!tagNs.isNullOrEmpty()) "$tagNs:$tagName" else tagName
            xml.append("  ".repeat(indent)).append("</").append(fullTag).append(">\n")
          }
          CHUNK_TEXT -> {
            buf.int // lineNumber
            buf.int // comment
            val textIdx = buf.int
            val text = strings.getOrNull(textIdx).orEmpty().trim()
            if (text.isNotEmpty()) {
              xml.append("  ".repeat(indent)).append(escapeXml(text)).append('\n')
            }
          }
        }
        buf.position(chunkStart + chunkSize)
      }

      DecodedManifestInfo(
        xmlText = xml.toString(),
        packageName = packageName,
        versionName = versionName,
        versionCode = versionCode,
        minSdk = minSdk,
        targetSdk = targetSdk,
        permissions = permissions.distinct(),
        exportedComponents = exportedComponents.distinct(),
      )
    } catch (e: Exception) {
      DecodedManifestInfo(
        xmlText = "<!-- Failed to decode binary AndroidManifest.xml: ${e.message} -->",
        packageName = "unknown",
        versionName = "1.0",
        versionCode = 1,
        minSdk = 24,
        targetSdk = 35,
        permissions = emptyList(),
        exportedComponents = emptyList(),
      )
    }
  }

  private fun parseStringPool(bytes: ByteArray, chunkStart: Int, chunkHeaderSize: Int): List<String> {
    val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    buf.position(chunkStart + 8)
    val stringCount = buf.int
    val styleCount = buf.int
    val flags = buf.int
    val stringsStart = buf.int
    buf.int // stylesStart

    val isUtf8 = (flags and (1 shl 8)) != 0
    val offsets = IntArray(stringCount) { buf.int }
    val poolBase = chunkStart + stringsStart

    val result = ArrayList<String>(stringCount)
    for (i in 0 until stringCount) {
      val pos = poolBase + offsets[i]
      if (pos < 0 || pos >= bytes.size) {
        result += ""
        continue
      }
      result += if (isUtf8) readUtf8String(bytes, pos) else readUtf16String(bytes, pos)
    }
    return result
  }

  private fun readUtf8String(bytes: ByteArray, start: Int): String {
    var pos = start
    // Skip char length (1 or 2 bytes)
    if (pos >= bytes.size) return ""
    if ((bytes[pos].toInt() and 0x80) != 0) pos += 2 else pos += 1
    if (pos >= bytes.size) return ""
    // Read byte length (1 or 2 bytes)
    val byteLen = if ((bytes[pos].toInt() and 0x80) != 0) {
      val hi = bytes[pos].toInt() and 0x7F
      val lo = if (pos + 1 < bytes.size) bytes[pos + 1].toInt() and 0xFF else 0
      pos += 2
      (hi shl 8) or lo
    } else {
      val len = bytes[pos].toInt() and 0x7F
      pos += 1
      len
    }
    val safeLen = byteLen.coerceIn(0, (bytes.size - pos).coerceAtLeast(0))
    return String(bytes, pos, safeLen, Charsets.UTF_8)
  }

  private fun readUtf16String(bytes: ByteArray, start: Int): String {
    var pos = start
    if (pos + 1 >= bytes.size) return ""
    var charLen = ((bytes[pos + 1].toInt() and 0xFF) shl 8) or (bytes[pos].toInt() and 0xFF)
    pos += 2
    if ((charLen and 0x8000) != 0) {
      if (pos + 1 >= bytes.size) return ""
      val low = ((bytes[pos + 1].toInt() and 0xFF) shl 8) or (bytes[pos].toInt() and 0xFF)
      charLen = ((charLen and 0x7FFF) shl 16) or low
      pos += 2
    }
    val byteLen = (charLen * 2).coerceIn(0, (bytes.size - pos).coerceAtLeast(0))
    return String(bytes, pos, byteLen, Charsets.UTF_16LE)
  }

  private fun formatAttributeValue(
    type: Int,
    data: Int,
    rawValIdx: Int,
    strings: List<String>,
  ): String {
    if (rawValIdx >= 0 && rawValIdx < strings.size) {
      val raw = strings[rawValIdx]
      if (raw.isNotEmpty()) return raw
    }
    return when (type) {
      TYPE_STRING -> strings.getOrNull(data).orEmpty()
      TYPE_REFERENCE -> "@0x${Integer.toHexString(data)}"
      TYPE_ATTRIBUTE -> "?0x${Integer.toHexString(data)}"
      TYPE_INT_DEC -> data.toString()
      TYPE_INT_HEX -> "0x${Integer.toHexString(data)}"
      TYPE_INT_BOOLEAN -> if (data != 0) "true" else "false"
      TYPE_FLOAT -> java.lang.Float.intBitsToFloat(data).toString()
      TYPE_DIMENSION -> "${data shr 8}px"
      TYPE_FRACTION -> "${data shr 8}%"
      TYPE_NULL -> ""
      else -> "0x${Integer.toHexString(data)}"
    }
  }

  private fun escapeXml(input: String): String =
    input.replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")

  private fun parsePlainXmlMetadata(xml: String): DecodedManifestInfo {
    val pkg = Regex("""package\s*=\s*"([^"]+)"""").find(xml)?.groupValues?.get(1) ?: "com.example.app"
    val vName = Regex("""versionName\s*=\s*"([^"]+)"""").find(xml)?.groupValues?.get(1) ?: "1.0"
    val vCode = Regex("""versionCode\s*=\s*"(\d+)"""").find(xml)?.groupValues?.get(1)?.toIntOrNull() ?: 1
    val minSdk = Regex("""minSdkVersion\s*=\s*"(\d+)"""").find(xml)?.groupValues?.get(1)?.toIntOrNull() ?: 24
    val targetSdk = Regex("""targetSdkVersion\s*=\s*"(\d+)"""").find(xml)?.groupValues?.get(1)?.toIntOrNull() ?: 35
    val perms = Regex("""<uses-permission[^>]*android:name\s*=\s*"([^"]+)"""").findAll(xml).map { it.groupValues[1] }.toList()
    return DecodedManifestInfo(
      xmlText = xml,
      packageName = pkg,
      versionName = vName,
      versionCode = vCode,
      minSdk = minSdk,
      targetSdk = targetSdk,
      permissions = perms.distinct(),
      exportedComponents = emptyList(),
    )
  }

  /**
   * Builds a minimal valid binary AndroidManifest.xml (AXML) so newly compiled Java APKs
   * can be parsed by Android's package installer & PackageManager.
   */
  fun encodeSimpleManifest(
    packageName: String,
    appLabel: String,
    activityClassName: String,
    minSdk: Int = 24,
    targetSdk: Int = 35,
    versionCode: Int = 1,
    versionName: String = "1.0",
  ): ByteArray {
    val androidNs = "http://schemas.android.com/apk/res/android"
    val strings = mutableListOf(
      "android",
      androidNs,
      "manifest",
      "package",
      "versionCode",
      "versionName",
      "uses-sdk",
      "minSdkVersion",
      "targetSdkVersion",
      "application",
      "label",
      "activity",
      "name",
      "exported",
      "intent-filter",
      "action",
      "category",
      packageName,
      versionName,
      appLabel,
      activityClassName,
      "android.intent.action.MAIN",
      "android.intent.category.LAUNCHER",
    )

    val stringIndex = strings.withIndex().associate { it.value to it.index }
    val resIds = intArrayOf(
      0, 0, 0, 0, 0x0101021b, 0x0101021c, 0, 0x0101020c, 0x01010270, 0, 0x01010001, 0, 0x01010003, 0x01010010,
    )

    // Encode string pool (UTF-16LE)
    val poolStringsOut = ByteArrayOutputStream()
    val offsets = IntArray(strings.size)
    for (i in strings.indices) {
      offsets[i] = poolStringsOut.size()
      val chars = strings[i]
      val lenBytes = ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(chars.length.toShort()).array()
      poolStringsOut.write(lenBytes)
      poolStringsOut.write(chars.toByteArray(Charsets.UTF_16LE))
      poolStringsOut.write(byteArrayOf(0, 0))
    }
    while (poolStringsOut.size() % 4 != 0) poolStringsOut.write(0)
    val poolBytes = poolStringsOut.toByteArray()
    val stringPoolHeaderSize = 28
    val stringsStart = stringPoolHeaderSize + strings.size * 4
    val stringPoolChunkSize = stringsStart + poolBytes.size

    val bodyOut = ByteArrayOutputStream()
    fun writeInt(out: ByteArrayOutputStream, v: Int) {
      out.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array())
    }
    fun writeShort(out: ByteArrayOutputStream, v: Int) {
      out.write(ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v.toShort()).array())
    }

    // String pool chunk
    writeShort(bodyOut, CHUNK_STRING_POOL)
    writeShort(bodyOut, stringPoolHeaderSize)
    writeInt(bodyOut, stringPoolChunkSize)
    writeInt(bodyOut, strings.size)
    writeInt(bodyOut, 0) // styleCount
    writeInt(bodyOut, 0) // UTF-16LE
    writeInt(bodyOut, stringsStart)
    writeInt(bodyOut, 0)
    offsets.forEach { writeInt(bodyOut, it) }
    bodyOut.write(poolBytes)

    // Resource IDs chunk
    writeShort(bodyOut, CHUNK_RESOURCE_IDS)
    writeShort(bodyOut, 8)
    writeInt(bodyOut, 8 + resIds.size * 4)
    resIds.forEach { writeInt(bodyOut, it) }

    // Start namespace
    writeShort(bodyOut, CHUNK_START_NAMESPACE)
    writeShort(bodyOut, 16)
    writeInt(bodyOut, 24)
    writeInt(bodyOut, 1)
    writeInt(bodyOut, -1)
    writeInt(bodyOut, stringIndex["android"]!!)
    writeInt(bodyOut, stringIndex[androidNs]!!)

    data class Attr(val ns: Int, val name: String, val rawVal: Int, val type: Int, val data: Int)

    fun writeStartElement(tag: String, attrs: List<Attr>) {
      val chunkSize = 36 + attrs.size * 20
      writeShort(bodyOut, CHUNK_START_ELEMENT)
      writeShort(bodyOut, 16)
      writeInt(bodyOut, chunkSize)
      writeInt(bodyOut, 1)
      writeInt(bodyOut, -1)
      writeInt(bodyOut, -1)
      writeInt(bodyOut, stringIndex[tag]!!)
      writeShort(bodyOut, 0x0014)
      writeShort(bodyOut, 0x0014)
      writeShort(bodyOut, attrs.size)
      writeShort(bodyOut, 0)
      writeShort(bodyOut, 0)
      writeShort(bodyOut, 0)
      for (a in attrs) {
        writeInt(bodyOut, a.ns)
        writeInt(bodyOut, stringIndex[a.name]!!)
        writeInt(bodyOut, a.rawVal)
        writeShort(bodyOut, 8)
        bodyOut.write(0)
        bodyOut.write(a.type)
        writeInt(bodyOut, a.data)
      }
    }

    fun writeEndElement(tag: String) {
      writeShort(bodyOut, CHUNK_END_ELEMENT)
      writeShort(bodyOut, 16)
      writeInt(bodyOut, 24)
      writeInt(bodyOut, 1)
      writeInt(bodyOut, -1)
      writeInt(bodyOut, -1)
      writeInt(bodyOut, stringIndex[tag]!!)
    }

    val nsIdx = stringIndex[androidNs]!!
    writeStartElement(
      "manifest",
      listOf(
        Attr(-1, "package", stringIndex[packageName]!!, TYPE_STRING, stringIndex[packageName]!!),
        Attr(nsIdx, "versionCode", -1, TYPE_INT_DEC, versionCode),
        Attr(nsIdx, "versionName", stringIndex[versionName]!!, TYPE_STRING, stringIndex[versionName]!!),
      ),
    )
    writeStartElement(
      "uses-sdk",
      listOf(
        Attr(nsIdx, "minSdkVersion", -1, TYPE_INT_DEC, minSdk),
        Attr(nsIdx, "targetSdkVersion", -1, TYPE_INT_DEC, targetSdk),
      ),
    )
    writeEndElement("uses-sdk")
    writeStartElement(
      "application",
      listOf(
        Attr(nsIdx, "label", stringIndex[appLabel]!!, TYPE_STRING, stringIndex[appLabel]!!),
      ),
    )
    writeStartElement(
      "activity",
      listOf(
        Attr(nsIdx, "name", stringIndex[activityClassName]!!, TYPE_STRING, stringIndex[activityClassName]!!),
        Attr(nsIdx, "exported", -1, TYPE_INT_BOOLEAN, -1),
      ),
    )
    writeStartElement("intent-filter", emptyList())
    writeStartElement(
      "action",
      listOf(Attr(nsIdx, "name", stringIndex["android.intent.action.MAIN"]!!, TYPE_STRING, stringIndex["android.intent.action.MAIN"]!!)),
    )
    writeEndElement("action")
    writeStartElement(
      "category",
      listOf(Attr(nsIdx, "name", stringIndex["android.intent.category.LAUNCHER"]!!, TYPE_STRING, stringIndex["android.intent.category.LAUNCHER"]!!)),
    )
    writeEndElement("category")
    writeEndElement("intent-filter")
    writeEndElement("activity")
    writeEndElement("application")
    writeEndElement("manifest")

    // End namespace
    writeShort(bodyOut, CHUNK_END_NAMESPACE)
    writeShort(bodyOut, 16)
    writeInt(bodyOut, 24)
    writeInt(bodyOut, 1)
    writeInt(bodyOut, -1)
    writeInt(bodyOut, stringIndex["android"]!!)
    writeInt(bodyOut, stringIndex[androidNs]!!)

    val bodyBytes = bodyOut.toByteArray()
    val totalSize = 8 + bodyBytes.size
    val finalOut = ByteArrayOutputStream(totalSize)
    writeShort(finalOut, CHUNK_AXML_FILE)
    writeShort(finalOut, 8)
    writeInt(finalOut, totalSize)
    finalOut.write(bodyBytes)
    return finalOut.toByteArray()
  }
}
