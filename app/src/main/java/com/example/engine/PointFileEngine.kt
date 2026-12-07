package com.example.engine

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.util.Xml
import com.example.data.db.SurveyPointEntity
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

enum class PointColumnField { POINT_NUMBER, NORTHING, EASTING, ELEVATION, CODE, DESCRIPTION }

data class DelimitedImportConfig(
    val delimiter: Char = ',',
    val decimalSeparator: Char = '.',
    val hasHeaderRow: Boolean = true,
    val columns: List<PointColumnField> = listOf(
        PointColumnField.POINT_NUMBER,
        PointColumnField.NORTHING,
        PointColumnField.EASTING,
        PointColumnField.ELEVATION,
        PointColumnField.CODE
    )
)

data class PointImportReport(
    val points: List<SurveyPointEntity>,
    val skippedRows: List<String>,
    val totalLines: Int
)

object PointFileEngine {

    fun parseDelimited(
        content: String,
        config: DelimitedImportConfig,
        projectId: Long,
        sourceName: String
    ): PointImportReport {
        val lines = content.lines().filter { it.isNotBlank() }
        val points = mutableListOf<SurveyPointEntity>()
        val errors = mutableListOf<String>()
        val startIdx = if (config.hasHeaderRow && lines.isNotEmpty()) 1 else 0

        for (i in startIdx until lines.size) {
            val raw = lines[i]
            val parts = if (config.delimiter == ' ') {
                raw.trim().split(Regex("\\s+"))
            } else {
                raw.split(config.delimiter).map { it.trim().trim('"') }
            }
            if (parts.size < 3) {
                errors.add("Row ${i + 1}: Fewer than 3 columns")
                continue
            }
            var ptNum = ""
            var n: Double? = null
            var e: Double? = null
            var z = 0.0
            var code = ""
            var desc = ""

            config.columns.forEachIndexed { colIdx, field ->
                val rawVal = parts.getOrNull(colIdx)?.trim().orEmpty()
                val normalized = if (config.decimalSeparator == ',') rawVal.replace(',', '.') else rawVal
                when (field) {
                    PointColumnField.POINT_NUMBER -> ptNum = rawVal
                    PointColumnField.NORTHING -> n = normalized.toDoubleOrNull()
                    PointColumnField.EASTING -> e = normalized.toDoubleOrNull()
                    PointColumnField.ELEVATION -> z = normalized.toDoubleOrNull() ?: 0.0
                    PointColumnField.CODE -> code = rawVal
                    PointColumnField.DESCRIPTION -> desc = rawVal
                }
            }

            if (ptNum.isBlank()) ptNum = "${i + 1}"
            if (n == null || e == null) {
                errors.add("Row ${i + 1}: Invalid Northing/Easting in '$raw'")
            } else {
                points.add(
                    SurveyPointEntity(
                        projectId = projectId,
                        pointNumber = ptNum,
                        code = code,
                        northing = n!!,
                        easting = e!!,
                        elevation = z,
                        description = desc.ifBlank { code },
                        source = sourceName
                    )
                )
            }
        }
        return PointImportReport(points, errors, lines.size)
    }

    fun exportDelimited(
        points: List<SurveyPointEntity>,
        delimiter: Char = ',',
        decimalSeparator: Char = '.',
        includeHeader: Boolean = true,
        precision: Int = 3
    ): String {
        val sb = StringBuilder()
        if (includeHeader) {
            sb.appendLine(listOf("Point", "Northing", "Easting", "Elevation", "Code", "Description").joinToString(delimiter.toString()))
        }
        fun fmt(v: Double): String {
            val s = String.format(Locale.US, "%.${precision}f", v)
            return if (decimalSeparator == ',') s.replace('.', ',') else s
        }
        points.forEach { p ->
            sb.appendLine(
                listOf(
                    p.pointNumber,
                    fmt(p.northing),
                    fmt(p.easting),
                    fmt(p.elevation),
                    p.code,
                    p.description
                ).joinToString(delimiter.toString())
            )
        }
        return sb.toString()
    }

    /**
     * Pure-Kotlin OpenXML Spreadsheet (.xlsx) Reader reading sharedStrings + sheet1.xml
     */
    fun parseXlsx(inputStream: InputStream, projectId: Long, sourceName: String = "XLSX"): PointImportReport {
        val zipBytes = inputStream.readBytes()
        val sharedStrings = mutableListOf<String>()
        var sheetXml: ByteArray? = null

        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                when (entry.name) {
                    "xl/sharedStrings.xml" -> sharedStrings.addAll(parseSharedStrings(zis.readBytes()))
                    "xl/worksheets/sheet1.xml" -> sheetXml = zis.readBytes()
                }
                entry = zis.nextEntry
            }
        }

        val sheetData = sheetXml ?: return PointImportReport(emptyList(), listOf("Missing xl/worksheets/sheet1.xml"), 0)
        val rows = parseSheetRows(sheetData, sharedStrings)
        if (rows.isEmpty()) return PointImportReport(emptyList(), listOf("Empty worksheet"), 0)

        val points = mutableListOf<SurveyPointEntity>()
        val errors = mutableListOf<String>()
        val firstRowIsHeader = rows.first().getOrNull(1)?.toDoubleOrNull() == null
        val start = if (firstRowIsHeader) 1 else 0

        for (r in start until rows.size) {
            val row = rows[r]
            if (row.size < 3) {
                errors.add("XLSX Row ${r + 1}: Fewer than 3 cells")
                continue
            }
            val pt = row.getOrNull(0).orEmpty().ifBlank { "${r + 1}" }
            val n = row.getOrNull(1)?.toDoubleOrNull()
            val e = row.getOrNull(2)?.toDoubleOrNull()
            val z = row.getOrNull(3)?.toDoubleOrNull() ?: 0.0
            val code = row.getOrNull(4).orEmpty()
            val desc = row.getOrNull(5).orEmpty()
            if (n == null || e == null) {
                errors.add("XLSX Row ${r + 1}: Invalid numeric coordinate")
            } else {
                points.add(
                    SurveyPointEntity(
                        projectId = projectId,
                        pointNumber = pt,
                        code = code,
                        northing = n,
                        easting = e,
                        elevation = z,
                        description = desc,
                        source = sourceName
                    )
                )
            }
        }
        return PointImportReport(points, errors, rows.size)
    }

    /**
     * Pure-Kotlin OpenXML Spreadsheet (.xlsx) Writer compatible with Excel & LibreOffice
     */
    fun exportXlsx(points: List<SurveyPointEntity>, outputStream: OutputStream) {
        ZipOutputStream(outputStream).use { zos ->
            fun addEntry(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            addEntry(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                  <Default Extension="xml" ContentType="application/xml"/>
                  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                </Types>""".trimIndent()
            )
            addEntry(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                </Relationships>""".trimIndent()
            )
            addEntry(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                </Relationships>""".trimIndent()
            )
            addEntry(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                  <sheets><sheet name="SurveyPoints" sheetId="1" r:id="rId1"/></sheets>
                </workbook>""".trimIndent()
            )

            val sheet = StringBuilder()
            sheet.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            sheet.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            fun strCell(ref: String, v: String) = """<c r="$ref" t="inlineStr"><is><t>${esc(v)}</t></is></c>"""
            fun numCell(ref: String, v: Double) = """<c r="$ref"><v>${String.format(Locale.US, "%.4f", v)}</v></c>"""

            sheet.append("""<row r="1">""")
            sheet.append(strCell("A1", "Point"))
            sheet.append(strCell("B1", "Northing"))
            sheet.append(strCell("C1", "Easting"))
            sheet.append(strCell("D1", "Elevation"))
            sheet.append(strCell("E1", "Code"))
            sheet.append(strCell("F1", "Description"))
            sheet.append("</row>")

            points.forEachIndexed { idx, p ->
                val r = idx + 2
                sheet.append("""<row r="$r">""")
                sheet.append(strCell("A$r", p.pointNumber))
                sheet.append(numCell("B$r", p.northing))
                sheet.append(numCell("C$r", p.easting))
                sheet.append(numCell("D$r", p.elevation))
                sheet.append(strCell("E$r", p.code))
                sheet.append(strCell("F$r", p.description))
                sheet.append("</row>")
            }
            sheet.append("</sheetData></worksheet>")
            addEntry("xl/worksheets/sheet1.xml", sheet.toString())
        }
    }

    fun exportSurveyPdf(
        title: String,
        subtitle: String,
        points: List<SurveyPointEntity>,
        outputStream: OutputStream
    ) {
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val titlePaint = Paint().apply { color = Color.rgb(11, 37, 69); textSize = 16f; isFakeBoldText = true }
        val subPaint = Paint().apply { color = Color.rgb(71, 85, 105); textSize = 10f }
        val headerPaint = Paint().apply { color = Color.rgb(21, 101, 192); textSize = 10f; isFakeBoldText = true }
        val rowPaint = Paint().apply { color = Color.BLACK; textSize = 9.5f }
        val linePaint = Paint().apply { color = Color.LTGRAY; strokeWidth = 1f }

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        var y = 44f

        fun drawHeader() {
            canvas.drawText("MORESDR – $title", 36f, y, titlePaint)
            y += 16f
            canvas.drawText("$subtitle | Surveyor Shabana", 36f, y, subPaint)
            y += 14f
            canvas.drawLine(36f, y, 559f, y, linePaint)
            y += 16f
            canvas.drawText("Pt", 36f, y, headerPaint)
            canvas.drawText("Northing", 95f, y, headerPaint)
            canvas.drawText("Easting", 205f, y, headerPaint)
            canvas.drawText("Elev", 315f, y, headerPaint)
            canvas.drawText("Code", 390f, y, headerPaint)
            canvas.drawText("Desc", 465f, y, headerPaint)
            y += 8f
            canvas.drawLine(36f, y, 559f, y, linePaint)
            y += 14f
        }

        drawHeader()
        points.forEach { pt ->
            if (y > pageHeight - 48) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                y = 44f
                drawHeader()
            }
            canvas.drawText(pt.pointNumber.take(10), 36f, y, rowPaint)
            canvas.drawText(String.format(Locale.US, "%.3f", pt.northing), 95f, y, rowPaint)
            canvas.drawText(String.format(Locale.US, "%.3f", pt.easting), 205f, y, rowPaint)
            canvas.drawText(String.format(Locale.US, "%.3f", pt.elevation), 315f, y, rowPaint)
            canvas.drawText(pt.code.take(10), 390f, y, rowPaint)
            canvas.drawText(pt.description.take(16), 465f, y, rowPaint)
            y += 15f
        }

        doc.finishPage(page)
        doc.writeTo(outputStream)
        doc.close()
    }

    private fun parseSharedStrings(bytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var currentText = StringBuilder()
        var insideSi = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (parser.name == "si") {
                        insideSi = true
                        currentText = StringBuilder()
                    }
                }
                XmlPullParser.TEXT -> {
                    if (insideSi) currentText.append(parser.text)
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "si") {
                        list.add(currentText.toString())
                        insideSi = false
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseSheetRows(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        var currentRow = mutableListOf<String>()
        var cellType = ""
        var cellValue = StringBuilder()
        var inCell = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> currentRow = mutableListOf()
                        "c" -> {
                            inCell = true
                            cellType = parser.getAttributeValue(null, "t") ?: ""
                            cellValue = StringBuilder()
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inCell) cellValue.append(parser.text)
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "c" -> {
                            val raw = cellValue.toString().trim()
                            val resolved = if (cellType == "s") {
                                raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) }.orEmpty()
                            } else raw
                            currentRow.add(resolved)
                            inCell = false
                        }
                        "row" -> if (currentRow.isNotEmpty()) rows.add(currentRow)
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }
}
