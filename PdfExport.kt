package com.kioq.expenses

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Creates a multi-page PDF for the selected reporting period and opens Android sharing. */
fun exportPdf(context: Context, items: List<MoneyTransaction>, tab: Int) {
    val labels = listOf("اليومي", "الأسبوعي", "الشهري")
    val safeTab = tab.coerceIn(0, labels.lastIndex)
    val label = labels[safeTab]
    val now = System.currentTimeMillis()
    val start = Calendar.getInstance().run {
        timeInMillis = now
        when (safeTab) {
            0 -> set(Calendar.HOUR_OF_DAY, 0).also {
                set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            1 -> {
                set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            else -> {
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
        }
        timeInMillis
    }
    val rows = items.filter { it.occurredAt in start..now }.sortedBy { it.occurredAt }
    val expenses = rows.filter { it.kind == "expense" }.sumOf { it.amount }
    val incomes = rows.filter { it.kind == "income" }.sumOf { it.amount }

    val document = PdfDocument()
    val pageWidth = 595
    val pageHeight = 842
    val margin = 40f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK }
    var pageNumber = 0
    var page: PdfDocument.Page? = null
    var y = 0f

    fun newPage() {
        page?.let { document.finishPage(it) }
        pageNumber++
        val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
        page = document.startPage(info)
        y = 48f
    }
    fun drawLine(text: String, size: Float = 12f, bold: Boolean = false, gap: Float = 8f) {
        if (page == null || y > pageHeight - 55f) newPage()
        paint.textSize = size
        paint.isFakeBoldText = bold
        page!!.canvas.drawText(text, margin, y, paint)
        y += size + gap
    }

    newPage()
    drawLine("KIOQ.EXPENSES - تقرير $label", 20f, true, 14f)
    val formatter = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US)
    drawLine("الفترة: ${formatter.format(Date(start))} - ${formatter.format(Date(now))}", 10f)
    drawLine("إجمالي المصاريف: $expenses دج", 14f, true)
    drawLine("إجمالي المداخيل: $incomes دج", 14f, true)
    drawLine("الصافي: ${incomes - expenses} دج", 14f, true, 18f)
    drawLine("التاريخ والوقت | النوع | التصنيف | المبلغ", 11f, true, 10f)

    if (rows.isEmpty()) {
        drawLine("لا توجد عمليات خلال هذه الفترة.", 12f)
    } else {
        rows.forEach { item ->
            val date = SimpleDateFormat("yy/MM/dd HH:mm", Locale.US).format(Date(item.occurredAt))
            val kind = if (item.kind == "income") "مدخول" else "مصروف"
            val line = "$date | $kind | ${item.categoryName} | ${item.amount} دج"
            drawLine(line, 9f, false, 5f)
            if (item.note.isNotBlank()) drawLine("ملاحظة: ${item.note}", 8f, false, 6f)
        }
    }
    page?.let { document.finishPage(it) }

    val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
    val file = File(reportsDir, "KIOQ-Expenses-$label-$now.pdf")
    try {
        FileOutputStream(file).use { document.writeTo(it) }
    } finally {
        document.close()
    }
    val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, "تقرير مصاريف المحل - $label")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(shareIntent, "مشاركة التقرير"))
}
