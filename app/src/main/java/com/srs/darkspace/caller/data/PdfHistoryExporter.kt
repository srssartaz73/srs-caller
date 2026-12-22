package com.srs.darkspace.caller.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Environment
import android.provider.CallLog
import android.provider.MediaStore
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

object PdfHistoryExporter {

    fun exportAndShare(
        context: Context,
        contactName: String,
        contactNumber: String,
        records: List<RecentCallItem>
    ) {
        if (records.isEmpty()) {
            Toast.makeText(context, "No call history to export", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val pdf = PdfDocument()
            val pageWidth = 595 // A4
            val pageHeight = 842
            val margin = 36f
            val dateFmt = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
            val genFmt = SimpleDateFormat("dd MMM yyyy · hh:mm a", Locale.getDefault())

            val totalTalk = records.sumOf { it.durationSec }
            val incomingCnt = records.count { it.callType == CallLog.Calls.INCOMING_TYPE }
            val outgoingCnt = records.count { it.callType == CallLog.Calls.OUTGOING_TYPE }
            val missedCnt = records.count { it.callType == CallLog.Calls.MISSED_TYPE }

            val bgDark = Paint().apply { color = Color.parseColor("#0A0A0C") }
            val goldBar = Paint().apply { color = Color.parseColor("#D4AF37") }
            val goldText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F5D57A")
                textSize = 20f
                typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
            }
            val subWhite = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E5E0D0")
                textSize = 10f
            }
            val titleDark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#111111")
                textSize = 16f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyDark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#333333")
                textSize = 10f
            }
            val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#777777")
                textSize = 9f
            }
            val cardBg = Paint().apply { color = Color.parseColor("#F6F4EC") }
            val rowAlt = Paint().apply { color = Color.parseColor("#FAF9F5") }
            val linePaint = Paint().apply { color = Color.parseColor("#E2DEC9"); strokeWidth = 1f }
            val missedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#D91E18")
                textSize = 10f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }

            var pageNum = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            var canvas = page.canvas

            // Luxury Black & Gold Header Banner
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), 96f, bgDark)
            canvas.drawRect(0f, 92f, pageWidth.toFloat(), 96f, goldBar)
            canvas.drawText("SRS CALLER", margin, 44f, goldText)
            canvas.drawText("OFFICIAL CALL HISTORY REPORT  ·  POWERED BY SRS.DARKSPACE", margin, 68f, subWhite)
            canvas.drawText("Generated: ${genFmt.format(Date())}", pageWidth - 205f, 68f, subWhite)

            // Contact Info Card
            var y = 120f
            canvas.drawRoundRect(margin, y, pageWidth - margin, y + 72f, 10f, 10f, cardBg)
            canvas.drawText(contactName.ifBlank { contactNumber }, margin + 16f, y + 28f, titleDark)
            canvas.drawText("Phone: $contactNumber", margin + 16f, y + 48f, bodyDark)
            val summaryRight = "Total: ${records.size}  |  Talk: ${DeviceCallRepository.formatDuration(totalTalk).ifEmpty { "0s" }}"
            canvas.drawText(summaryRight, pageWidth - margin - 175f, y + 28f, titleDark.apply { textSize = 11f })
            canvas.drawText("In: $incomingCnt  ·  Out: $outgoingCnt  ·  Missed: $missedCnt", pageWidth - margin - 175f, y + 48f, mutedPaint)
            titleDark.textSize = 16f

            y += 94f
            fun drawTableHeader() {
                canvas.drawRect(margin, y, pageWidth - margin, y + 24f, bgDark)
                val hdr = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#F5D57A")
                    textSize = 9.5f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                canvas.drawText("#", margin + 10f, y + 16f, hdr)
                canvas.drawText("DATE & TIME", margin + 38f, y + 16f, hdr)
                canvas.drawText("TYPE", margin + 215f, y + 16f, hdr)
                canvas.drawText("SIM", margin + 325f, y + 16f, hdr)
                canvas.drawText("DURATION", margin + 405f, y + 16f, hdr)
                y += 26f
            }

            drawTableHeader()

            records.forEachIndexed { idx, item ->
                if (y > pageHeight - 70f) {
                    // Footer on current page
                    canvas.drawLine(margin, pageHeight - 40f, pageWidth - margin, pageHeight - 40f, linePaint)
                    canvas.drawText("SRS Caller · Powered by srs.darkspace  |  Page $pageNum", margin, pageHeight - 24f, mutedPaint)
                    pdf.finishPage(page)
                    pageNum++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = 48f
                    drawTableHeader()
                }
                if (idx % 2 == 1) {
                    canvas.drawRect(margin, y, pageWidth - margin, y + 22f, rowAlt)
                }
                val typeStr = when (item.callType) {
                    CallLog.Calls.INCOMING_TYPE -> "Incoming"
                    CallLog.Calls.OUTGOING_TYPE -> "Outgoing"
                    CallLog.Calls.MISSED_TYPE -> "Missed"
                    else -> "Other"
                }
                val typePaint = if (item.callType == CallLog.Calls.MISSED_TYPE) missedPaint else bodyDark
                val simStr = item.simSlot?.let { "SIM $it" } ?: "—"
                val durStr = DeviceCallRepository.formatDuration(item.durationSec).ifEmpty { "0s" }

                canvas.drawText("${idx + 1}", margin + 10f, y + 15f, bodyDark)
                canvas.drawText(dateFmt.format(Date(item.dateMillis)), margin + 38f, y + 15f, bodyDark)
                canvas.drawText(typeStr, margin + 215f, y + 15f, typePaint)
                canvas.drawText(simStr, margin + 325f, y + 15f, bodyDark)
                canvas.drawText(durStr, margin + 405f, y + 15f, bodyDark)
                canvas.drawLine(margin, y + 22f, pageWidth - margin, y + 22f, linePaint)
                y += 23f
            }

            // Final Footer
            canvas.drawLine(margin, pageHeight - 40f, pageWidth - margin, pageHeight - 40f, linePaint)
            canvas.drawText("© SRS Caller · Powered by srs.darkspace  |  Page $pageNum", margin, pageHeight - 24f, mutedPaint)
            pdf.finishPage(page)

            val safeName = contactName.ifBlank { contactNumber }
                .replace(Regex("[^a-zA-Z0-9_]"), "_")
                .take(24)
            val fileName = "SRS_Caller_${safeName}_${System.currentTimeMillis() / 1000}.pdf"

            val savedUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val cv = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
                uri?.also {
                    context.contentResolver.openOutputStream(it)?.use { os -> pdf.writeTo(os) }
                }
            } else {
                val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileName)
                FileOutputStream(file).use { pdf.writeTo(it) }
                android.net.Uri.fromFile(file)
            }
            pdf.close()

            Toast.makeText(context, "PDF saved in Downloads: $fileName", Toast.LENGTH_LONG).show()
            if (savedUri != null) {
                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(savedUri, "application/pdf")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                try {
                    context.startActivity(viewIntent)
                } catch (_: Exception) {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/pdf"
                        putExtra(Intent.EXTRA_STREAM, savedUri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share Call History PDF").apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                    })
                }
            }
        } catch (e: Exception) {
            Toast.makeText(context, "PDF export failed: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }
}
