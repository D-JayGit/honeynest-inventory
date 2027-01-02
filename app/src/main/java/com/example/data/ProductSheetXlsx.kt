package com.example.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.TreeMap
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Creates and reads the app's XLSX bulk-product template without a large spreadsheet dependency. */
object ProductSheetXlsx {
    const val MIME_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    private const val MAX_ENTRY_BYTES = 20 * 1024 * 1024
    private const val MAX_COLOR_OPTIONS_ROW = 501
    private val headers = listOf(
        "name", "description", "category", "quantity", "threshold",
        "purchase_price", "mrp", "discount_percentage", "product_code", "color_code",
        "color_name", "size", "serial", "selling_price"
    )

    fun createTemplate(): ByteArray {
        val sizes = ProductSizeCatalog.options.map { it.label }
        val colors = ProductColorCatalog.options
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            zip.addText("[Content_Types].xml", contentTypesXml)
            zip.addText("_rels/.rels", rootRelationshipsXml)
            zip.addText("xl/workbook.xml", workbookXml(sizes.size))
            zip.addText("xl/_rels/workbook.xml.rels", workbookRelationshipsXml)
            zip.addText("xl/styles.xml", stylesXml)
            zip.addText("xl/worksheets/sheet1.xml", productsSheetXml())
            zip.addText("xl/worksheets/sheet2.xml", optionsSheetXml(sizes, colors))
        }
        return output.toByteArray()
    }

    /** Converts the first worksheet of an XLSX workbook to CSV for the existing import validator. */
    fun toCsv(workbook: ByteArray): String {
        val entries = mutableMapOf<String, ByteArray>()
        var totalBytes = 0
        ZipInputStream(ByteArrayInputStream(workbook)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name in setOf("xl/sharedStrings.xml", "xl/worksheets/sheet1.xml", "xl/worksheets/sheet2.xml")) {
                    val data = zip.readBounded(MAX_ENTRY_BYTES)
                    totalBytes += data.size
                    require(totalBytes <= MAX_ENTRY_BYTES) { "The Excel workbook is too large to import." }
                    entries[entry.name] = data
                }
                zip.closeEntry()
            }
        }
        val sheet = entries["xl/worksheets/sheet1.xml"]
            ?: throw IllegalArgumentException("This Excel workbook has no readable first worksheet.")
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let(::readSharedStrings).orEmpty()
        val colorCodesByName = entries["xl/worksheets/sheet2.xml"]
            ?.let { readSheetRows(it, sharedStrings).drop(1) }
            .orEmpty()
            .mapNotNull { row ->
                val name = row.getOrNull(1)?.trim().orEmpty()
                val code = row.getOrNull(2)?.trim().orEmpty()
                if (name.isBlank() || code.isBlank()) null else name.lowercase(Locale.ROOT) to code
            }
            .toMap()
        val rows = readSheetRows(sheet, sharedStrings)
            .filterNot { row -> row.all(String::isBlank) }
            .withColorCodesFromNames(colorCodesByName)
        require(rows.isNotEmpty()) { "The selected Excel worksheet is empty." }
        return rows.joinToString("\n") { row -> row.joinToString(",") { csvCell(it) } }
    }

    /** Formula cells can arrive without cached values, so resolve color names from the workbook options too. */
    private fun List<List<String>>.withColorCodesFromNames(colorCodesByName: Map<String, String>): List<List<String>> {
        val header = firstOrNull()?.map { it.trim().lowercase(Locale.ROOT) } ?: return this
        val codeIndex = header.indexOf("color_code")
        val nameIndex = header.indexOf("color_name")
        if (codeIndex < 0 || nameIndex < 0) return this

        return mapIndexed { rowIndex, row ->
            if (rowIndex == 0) return@mapIndexed row
            val values = row.toMutableList()
            val requiredSize = maxOf(codeIndex, nameIndex) + 1
            while (values.size < requiredSize) values += ""
            if (values[codeIndex].isBlank()) {
                val colorName = values[nameIndex].trim()
                val code = colorCodesByName[colorName.lowercase(Locale.ROOT)]
                    ?: ProductColorCatalog.codeForInput(colorName)
                code?.let { values[codeIndex] = it }
            }
            values
        }
    }

    private fun readSharedStrings(xml: ByteArray): List<String> {
        val result = mutableListOf<String>()
        val parser = newParser(xml)
        var current: StringBuilder? = null
        var insideText = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "si" -> current = StringBuilder()
                    "t" -> if (current != null) insideText = true
                }
                XmlPullParser.TEXT -> if (insideText) current?.append(parser.text)
                XmlPullParser.END_TAG -> when (parser.name) {
                    "t" -> insideText = false
                    "si" -> {
                        result += current?.toString().orEmpty()
                        current = null
                    }
                }
            }
            event = parser.next()
        }
        return result
    }

    private fun readSheetRows(xml: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = newParser(xml)
        var row: TreeMap<Int, String>? = null
        var column = -1
        var type = ""
        var value = StringBuilder()
        var inlineValue = StringBuilder()
        var readingValue = false
        var readingInlineText = false
        var event = parser.eventType

        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> row = TreeMap()
                    "c" -> {
                        column = columnIndex(parser.getAttributeValue(null, "r").orEmpty())
                        type = parser.getAttributeValue(null, "t").orEmpty()
                        value = StringBuilder()
                        inlineValue = StringBuilder()
                    }
                    "v" -> if (column >= 0) readingValue = true
                    "t" -> if (type == "inlineStr" && column >= 0) readingInlineText = true
                }
                XmlPullParser.TEXT -> {
                    if (readingValue) value.append(parser.text)
                    if (readingInlineText) inlineValue.append(parser.text)
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v" -> readingValue = false
                    "t" -> readingInlineText = false
                    "c" -> {
                        val raw = when (type) {
                            "s" -> sharedStrings.getOrNull(value.toString().toIntOrNull() ?: -1).orEmpty()
                            "inlineStr" -> inlineValue.toString()
                            else -> value.toString()
                        }
                        if (column >= 0) row?.set(column, raw)
                        column = -1
                    }
                    "row" -> {
                        val values = row
                        if (values != null && values.isNotEmpty()) {
                            rows += (0..values.lastKey()).map { values[it].orEmpty() }
                        }
                        row = null
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun newParser(xml: ByteArray): XmlPullParser = Xml.newPullParser().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        setInput(ByteArrayInputStream(xml), "UTF-8")
    }

    private fun columnIndex(reference: String): Int {
        var result = 0
        var found = false
        for (char in reference) {
            if (char !in 'A'..'Z') break
            found = true
            result = result * 26 + (char - 'A' + 1)
        }
        return if (found) result - 1 else -1
    }

    private fun csvCell(value: String): String = "\"${value.replace("\"", "\"\"")}\""

    private fun ZipOutputStream.addText(name: String, text: String) {
        putNextEntry(ZipEntry(name))
        write(text.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun ZipInputStream.readBounded(maxBytes: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val count = read(buffer)
            if (count < 0) break
            require(output.size() + count <= maxBytes) { "The Excel workbook contains an oversized worksheet." }
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun productsSheetXml(): String {
        val headingCells = headers.mapIndexed { index, text -> inlineCell(index, 1, text) }.joinToString("")
        val formulaRows = (2..501).joinToString("") { row ->
            val formula = "IF(K$row=\"\",\"\",IFERROR(VLOOKUP(K$row,ColorNameCodes,2,FALSE),\"\"))"
            "<row r=\"$row\"><c r=\"J$row\" t=\"str\"><f>$formula</f><v></v></c></row>"
        }
        return """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetViews><sheetView workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/><selection pane="bottomLeft" activeCell="A2" sqref="A2"/></sheetView></sheetViews>
              <sheetFormatPr defaultRowHeight="18"/>
              <cols>
                <col min="1" max="1" width="20" customWidth="1" style="1"/>
                <col min="2" max="2" width="24" customWidth="1"/>
                <col min="3" max="4" width="24" customWidth="1"/>
                <col min="5" max="9" width="16" customWidth="1"/>
                <col min="10" max="13" width="18" customWidth="1"/>
                <col min="14" max="14" width="18" customWidth="1" style="1"/>
              </cols>
              <sheetData><row r="1">$headingCells</row>$formulaRows</sheetData>
              <autoFilter ref="A1:N501"/>
              <dataValidations count="2">
                <dataValidation type="list" allowBlank="1" showErrorMessage="0" sqref="K2:K501"><formula1>ColorNameOptions</formula1></dataValidation>
                <dataValidation type="list" allowBlank="1" showErrorMessage="0" sqref="L2:L501"><formula1>SizeOptions</formula1></dataValidation>
              </dataValidations>
              <pageMargins left="0.25" right="0.25" top="0.5" bottom="0.5" header="0.2" footer="0.2"/>
            </worksheet>
        """.trimIndent()
    }

    private fun optionsSheetXml(sizes: List<String>, colors: List<ProductColorOption>): String {
        val rows = buildString {
            append("<row r=\"1\">${inlineCell(0, 1, "Sizes")} ${inlineCell(1, 1, "Color names")} ${inlineCell(2, 1, "Color codes")} ${inlineCell(3, 1, "Add a unique name and 1-4 character code in columns B and C below the list.")}</row>")
            val count = maxOf(sizes.size, colors.size)
            for (index in 0 until count) {
                val excelRow = index + 2
                append("<row r=\"$excelRow\">")
                sizes.getOrNull(index)?.let { append(inlineCell(0, excelRow, it)) }
                colors.getOrNull(index)?.let {
                    append(inlineCell(1, excelRow, it.label))
                    append(inlineCell(2, excelRow, it.code))
                }
                append("</row>")
            }
        }
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><cols><col min="1" max="1" width="24" customWidth="1"/><col min="2" max="2" width="24" customWidth="1"/><col min="3" max="3" width="16" customWidth="1"/><col min="4" max="4" width="58" customWidth="1"/></cols><sheetData>$rows</sheetData></worksheet>"""
    }

    private fun inlineCell(columnIndex: Int, row: Int, value: String): String {
        val ref = columnName(columnIndex) + row
        return "<c r=\"$ref\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${xmlEscape(value)}</t></is></c>"
    }

    private fun columnName(index: Int): String {
        var n = index + 1
        val result = StringBuilder()
        while (n > 0) {
            val digit = (n - 1) % 26
            result.insert(0, ('A'.code + digit).toChar())
            n = (n - 1) / 26
        }
        return result.toString()
    }

    private fun xmlEscape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun workbookXml(sizeCount: Int): String = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
          <bookViews><workbookView activeTab="0"/></bookViews>
          <sheets><sheet name="Products" sheetId="1" r:id="rId1"/><sheet name="Options" sheetId="2" r:id="rId2"/></sheets>
          <definedNames>
            <definedName name="SizeOptions">'Options'!${'$'}A${'$'}2:${'$'}A${'$'}${sizeCount + 1}</definedName>
            <definedName name="ColorNameOptions">OFFSET('Options'!${'$'}B${'$'}2,0,0,COUNTA('Options'!${'$'}B${'$'}2:${'$'}B${'$'}$MAX_COLOR_OPTIONS_ROW),1)</definedName>
            <definedName name="ColorNameCodes">'Options'!${'$'}B${'$'}2:${'$'}C${'$'}$MAX_COLOR_OPTIONS_ROW</definedName>
          </definedNames>
          <calcPr calcId="191029" fullCalcOnLoad="1" forceFullCalc="1"/>
        </workbook>
    """.trimIndent()

    private val contentTypesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/></Types>"""
    private val rootRelationshipsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>"""
    private val workbookRelationshipsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/><Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>"""
    private val stylesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><fonts count="1"><font><sz val="11"/><name val="Calibri"/></font></fonts><fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills><borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/><xf numFmtId="49" fontId="0" fillId="0" borderId="0" applyNumberFormat="1"/></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""
}
