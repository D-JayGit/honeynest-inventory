package com.example.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.BillingSession
import com.example.data.BillingSessionItem
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val RECEIPT_WIDTH = 144
private const val RECEIPT_MARGIN = 8f
private const val RECEIPT_CONTENT_WIDTH = RECEIPT_WIDTH - RECEIPT_MARGIN * 2

fun shareSalesReceiptPdf(
    context: Context,
    session: BillingSession,
    lines: List<BillingSessionItem>,
    subtotal: Double,
    discountAmount: Double,
    total: Double
) {
    if (lines.isEmpty()) return
    try {
        val directory = File(context.cacheDir, "receipts").apply { mkdirs() }
        val timestamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        val pdfFile = File(directory, "Honeynest-receipt-${session.id}-$timestamp.pdf")
        FileOutputStream(pdfFile).use { output ->
            writeReceiptPdf(output, session, lines, subtotal, discountAmount, total)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, pdfFile.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share or print receipt"))
    } catch (error: Exception) {
        Toast.makeText(
            context,
            "Purchase completed, but the receipt PDF could not be created: ${error.localizedMessage ?: "unknown error"}",
            Toast.LENGTH_LONG
        ).show()
    }
}

private fun writeReceiptPdf(
    output: FileOutputStream,
    session: BillingSession,
    lines: List<BillingSessionItem>,
    subtotal: Double,
    discountAmount: Double,
    total: Double
) {
    val titlePaint = receiptPaint(12f, bold = true)
    val headingPaint = receiptPaint(8.2f, bold = true)
    val bodyPaint = receiptPaint(7.5f)
    val smallPaint = receiptPaint(6.7f)
    val totalPaint = receiptPaint(9f, bold = true)
    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.DKGRAY
        strokeWidth = 0.55f
    }

    val itemRows = lines.map { line ->
        val nameLines = wrapReceiptText(line.productName, bodyPaint, RECEIPT_CONTENT_WIDTH, maxLines = 2)
        nameLines to line
    }
    val estimatedHeight = (210 + itemRows.sumOf { (nameLines, _) -> nameLines.size * 10 + 20 }).coerceAtLeast(250)
    val document = PdfDocument()
    try {
        val page = document.startPage(PdfDocument.PageInfo.Builder(RECEIPT_WIDTH, estimatedHeight, 1).create())
        val canvas = page.canvas
        var y = 19f

        drawCentered(canvas, "HONEYNEST", y, titlePaint)
        y += 12f
        drawCentered(canvas, "SALES RECEIPT", y, headingPaint)
        y += 13f
        canvas.drawText("Bill No: HN-${session.id.toString().padStart(5, '0')}", RECEIPT_MARGIN, y, bodyPaint)
        y += 10f
        canvas.drawText(
            SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date()),
            RECEIPT_MARGIN,
            y,
            smallPaint
        )
        y += 11f
        y = drawReceiptWrapped(canvas, "Customer: ${session.customerName}", RECEIPT_MARGIN, y, bodyPaint, RECEIPT_CONTENT_WIDTH, 2)
        y += 3f
        canvas.drawLine(RECEIPT_MARGIN, y, RECEIPT_WIDTH - RECEIPT_MARGIN, y, linePaint)
        y += 11f

        canvas.drawText("ITEM", RECEIPT_MARGIN, y, headingPaint)
        canvas.drawText("QTY / AMOUNT", RECEIPT_WIDTH - RECEIPT_MARGIN, y, headingPaint.apply { textAlign = Paint.Align.RIGHT })
        headingPaint.textAlign = Paint.Align.LEFT
        y += 7f
        canvas.drawLine(RECEIPT_MARGIN, y, RECEIPT_WIDTH - RECEIPT_MARGIN, y, linePaint)
        y += 11f

        itemRows.forEach { (nameLines, line) ->
            nameLines.forEach { text ->
                canvas.drawText(text, RECEIPT_MARGIN, y, bodyPaint)
                y += 9f
            }
            val left = "${line.quantity} x ₹${money(line.unitPrice)}"
            val right = "₹${money(line.quantity * line.unitPrice)}"
            canvas.drawText(left, RECEIPT_MARGIN, y, smallPaint)
            canvas.drawText(right, RECEIPT_WIDTH - RECEIPT_MARGIN, y, bodyPaint.apply { textAlign = Paint.Align.RIGHT })
            bodyPaint.textAlign = Paint.Align.LEFT
            y += 13f
        }

        canvas.drawLine(RECEIPT_MARGIN, y, RECEIPT_WIDTH - RECEIPT_MARGIN, y, linePaint)
        y += 12f
        drawReceiptAmount(canvas, "Subtotal", subtotal, y, bodyPaint)
        y += 12f
        val discountPercent = if (subtotal > 0.0) discountAmount / subtotal * 100.0 else 0.0
        drawReceiptAmount(canvas, "Discount (${String.format(Locale.getDefault(), "%.2f", discountPercent)}%)", -discountAmount, y, bodyPaint)
        y += 14f
        canvas.drawLine(RECEIPT_MARGIN, y - 3f, RECEIPT_WIDTH - RECEIPT_MARGIN, y - 3f, linePaint)
        drawReceiptAmount(canvas, "TOTAL", total, y + 7f, totalPaint)
        y += 27f
        canvas.drawLine(RECEIPT_MARGIN, y, RECEIPT_WIDTH - RECEIPT_MARGIN, y, linePaint)
        y += 13f
        drawCentered(canvas, "Thank you for shopping with us!", y, smallPaint)

        document.finishPage(page)
        document.writeTo(output)
    } finally {
        document.close()
    }
}

private fun receiptPaint(size: Float, bold: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = android.graphics.Color.BLACK
    textSize = size
    typeface = if (bold) Typeface.create(Typeface.DEFAULT, Typeface.BOLD) else Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
}

private fun money(value: Double): String = String.format(Locale.getDefault(), "%.2f", value)

private fun drawCentered(canvas: Canvas, text: String, y: Float, paint: Paint) {
    canvas.drawText(text, RECEIPT_WIDTH / 2f, y, paint.apply { textAlign = Paint.Align.CENTER })
    paint.textAlign = Paint.Align.LEFT
}

private fun drawReceiptAmount(canvas: Canvas, label: String, amount: Double, y: Float, paint: Paint) {
    canvas.drawText(label, RECEIPT_MARGIN, y, paint)
    val sign = if (amount < 0.0) "−" else ""
    canvas.drawText("$sign₹${money(kotlin.math.abs(amount))}", RECEIPT_WIDTH - RECEIPT_MARGIN, y, paint.apply { textAlign = Paint.Align.RIGHT })
    paint.textAlign = Paint.Align.LEFT
}

private fun drawReceiptWrapped(
    canvas: Canvas,
    text: String,
    x: Float,
    startY: Float,
    paint: Paint,
    maxWidth: Float,
    maxLines: Int
): Float {
    val rows = wrapReceiptText(text, paint, maxWidth, maxLines)
    var y = startY
    rows.forEach { row ->
        canvas.drawText(row, x, y, paint)
        y += 9f
    }
    return y
}

private fun wrapReceiptText(text: String, paint: Paint, maxWidth: Float, maxLines: Int): List<String> {
    val words = text.trim().split(Regex("\\s+")).filter(String::isNotBlank)
    if (words.isEmpty()) return listOf("")
    val rows = mutableListOf<String>()
    var current = ""
    for (word in words) {
        val candidate = if (current.isEmpty()) word else "$current $word"
        if (paint.measureText(candidate) <= maxWidth || current.isEmpty()) {
            current = candidate
        } else {
            rows += current
            current = word
            if (rows.size == maxLines - 1) break
        }
    }
    if (rows.size < maxLines) rows += current
    if (rows.size == maxLines && words.joinToString(" ").length > rows.joinToString(" ").length) {
        var last = rows.last()
        while (last.isNotEmpty() && paint.measureText("$last…") > maxWidth) last = last.dropLast(1)
        rows[rows.lastIndex] = "$last…"
    }
    return rows.take(maxLines)
}
