package com.example.data

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Lightweight, zero-dependency OOXML (.xlsx) workbook reader using JDK ZipInputStream and DOM XML parser.
 * Extracts worksheet names, shared strings, and populated rows into a structured tabular text format
 * suitable for Financial OS AI document parsing without bloating APK size.
 */
object XlsxSpreadsheetReader {

    private const val MAX_ENTRY_BYTES = 8 * 1024 * 1024
    private const val MAX_ROWS_TOTAL = 250
    private const val MAX_OUTPUT_CHARS = 38_000

    fun extractWorkbookText(inputStream: InputStream): String {
        val entries = readZipXmlEntries(inputStream)
        if (entries.isEmpty()) {
            throw IllegalArgumentException("Empty or invalid .xlsx workbook archive.")
        }

        val sharedStrings = entries["xl/sharedStrings.xml"]
            ?.let { parseSharedStrings(it) }
            ?: emptyList()

        val relMap = entries["xl/_rels/workbook.xml.rels"]
            ?.let { parseWorkbookRels(it) }
            ?: emptyMap()

        val orderedSheets = entries["xl/workbook.xml"]
            ?.let { parseWorkbookSheets(it, relMap) }
            ?.ifEmpty { null }
            ?: entries.keys
                .filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
                .sorted()
                .mapIndexed { index, path -> "Sheet${index + 1}" to path }

        val out = StringBuilder()
        var totalRows = 0

        for ((sheetName, path) in orderedSheets) {
            val xmlBytes = entries[path] ?: continue
            val rows = parseWorksheetRows(xmlBytes, sharedStrings)
            if (rows.isEmpty()) continue

            out.appendLine("=== SHEET: $sheetName ===")
            for (row in rows) {
                if (totalRows >= MAX_ROWS_TOTAL || out.length >= MAX_OUTPUT_CHARS) break
                val line = row.joinToString(" | ") { cell ->
                    cell.replace("\n", " ").replace("\r", " ").trim()
                }
                if (line.replace("|", "").isNotBlank()) {
                    out.appendLine(line)
                    totalRows++
                }
            }
            out.appendLine()
            if (totalRows >= MAX_ROWS_TOTAL || out.length >= MAX_OUTPUT_CHARS) {
                out.appendLine("... [truncated at $totalRows rows]")
                break
            }
        }

        return out.toString().trim()
    }

    private fun readZipXmlEntries(inputStream: InputStream): Map<String, ByteArray> {
        val map = LinkedHashMap<String, ByteArray>()
        ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && isRelevantXml(entry.name)) {
                    map[entry.name] = readBoundedBytes(zip, MAX_ENTRY_BYTES)
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return map
    }

    private fun isRelevantXml(name: String): Boolean {
        return name == "xl/sharedStrings.xml" ||
            name == "xl/workbook.xml" ||
            name == "xl/_rels/workbook.xml.rels" ||
            (name.startsWith("xl/worksheets/") && name.endsWith(".xml"))
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray {
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("Spreadsheet XML entry exceeds safe size limit.")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun parseXmlDocument(bytes: ByteArray) = DocumentBuilderFactory.newInstance().apply {
        isNamespaceAware = false
        try {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        } catch (_: Exception) {
            // Ignore on Android parser implementations that do not expose Xerces features
        }
    }.newDocumentBuilder().parse(ByteArrayInputStream(bytes))

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val doc = parseXmlDocument(bytes)
        val siNodes = doc.getElementsByTagName("si")
        val list = ArrayList<String>(siNodes.length)
        for (i in 0 until siNodes.length) {
            val si = siNodes.item(i) as? Element ?: continue
            val tNodes = si.getElementsByTagName("t")
            val sb = StringBuilder()
            for (j in 0 until tNodes.length) {
                sb.append(tNodes.item(j).textContent.orEmpty())
            }
            list += sb.toString()
        }
        return list
    }

    private fun parseWorkbookRels(bytes: ByteArray): Map<String, String> {
        val doc = parseXmlDocument(bytes)
        val nodes = doc.getElementsByTagName("Relationship")
        val map = mutableMapOf<String, String>()
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as? Element ?: continue
            val id = el.getAttribute("Id")
            val target = el.getAttribute("Target")
            if (id.isNotBlank() && target.isNotBlank()) {
                val normalized = when {
                    target.startsWith("/xl/") -> target.removePrefix("/")
                    target.startsWith("xl/") -> target
                    else -> "xl/${target.removePrefix("/")}"
                }
                map[id] = normalized
            }
        }
        return map
    }

    private fun parseWorkbookSheets(
        bytes: ByteArray,
        relMap: Map<String, String>,
    ): List<Pair<String, String>> {
        val doc = parseXmlDocument(bytes)
        val nodes = doc.getElementsByTagName("sheet")
        val sheets = mutableListOf<Pair<String, String>>()
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as? Element ?: continue
            val name = el.getAttribute("name").ifBlank { "Sheet${i + 1}" }
            val relId = el.getAttribute("r:id").ifBlank {
                (0 until el.attributes.length).firstNotNullOfOrNull { idx ->
                    val attr = el.attributes.item(idx)
                    if (attr.nodeName == "r:id" || attr.nodeName.endsWith(":id")) attr.nodeValue else null
                }.orEmpty()
            }
            val path = relMap[relId]
            if (!path.isNullOrBlank()) {
                sheets += name to path
            }
        }
        return sheets
    }

    private fun parseWorksheetRows(
        bytes: ByteArray,
        sharedStrings: List<String>,
    ): List<List<String>> {
        val doc = parseXmlDocument(bytes)
        val rowNodes = doc.getElementsByTagName("row")
        val rows = mutableListOf<List<String>>()

        for (i in 0 until rowNodes.length) {
            val rowEl = rowNodes.item(i) as? Element ?: continue
            val cellMap = mutableMapOf<Int, String>()
            var nextSeqCol = 0

            val children = rowEl.childNodes
            for (j in 0 until children.length) {
                val child = children.item(j)
                if (child.nodeType != Node.ELEMENT_NODE || child.nodeName != "c") continue
                val cellEl = child as Element
                val ref = cellEl.getAttribute("r")
                val colIdx = if (ref.isNotBlank()) columnIndexFromRef(ref) else nextSeqCol
                nextSeqCol = colIdx + 1

                val cellType = cellEl.getAttribute("t")
                val resolved = when (cellType) {
                    "s" -> {
                        val vText = firstChildText(cellEl, "v").trim()
                        vText.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                    }
                    "inlineStr" -> collectTagTexts(cellEl, "t")
                    "b" -> if (firstChildText(cellEl, "v").trim() == "1") "TRUE" else "FALSE"
                    else -> firstChildText(cellEl, "v")
                }
                if (resolved.isNotBlank()) {
                    cellMap[colIdx] = resolved.trim()
                }
            }

            if (cellMap.isNotEmpty()) {
                val maxCol = cellMap.keys.maxOrNull() ?: 0
                rows += (0..maxCol).map { idx -> cellMap[idx].orEmpty() }
            }
        }
        return rows
    }

    private fun firstChildText(parent: Element, tagName: String): String {
        val nodes = parent.getElementsByTagName(tagName)
        return if (nodes.length > 0) nodes.item(0).textContent.orEmpty() else ""
    }

    private fun collectTagTexts(parent: Element, tagName: String): String {
        val nodes = parent.getElementsByTagName(tagName)
        val sb = StringBuilder()
        for (i in 0 until nodes.length) {
            sb.append(nodes.item(i).textContent.orEmpty())
        }
        return sb.toString()
    }

    internal fun columnIndexFromRef(cellRef: String): Int {
        var col = 0
        for (ch in cellRef) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return (col - 1).coerceAtLeast(0)
    }
}
