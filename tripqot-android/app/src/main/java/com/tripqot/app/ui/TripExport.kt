package com.tripqot.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.tripqot.app.data.model.TripPlan
import java.io.File
import java.io.FileOutputStream

/** 旅程ルート1行(画像・動画は含めない) */
data class TripExportRow(
    val dayLabel: String,
    val name: String,
    val arrival: String,
    val departure: String,
    val transport: String,
    val address: String,
    val nearestStation: String,
    val hours: String,
    val note: String,
)

fun buildTripExportRows(plan: TripPlan): List<TripExportRow> {
    val rows = mutableListOf<TripExportRow>()
    plan.routes.orEmpty().forEachIndexed { ri, route ->
        route.spots.orEmpty().forEach { spot ->
            val hours = listOfNotNull(
                spot.businessHourOpen?.takeIf { it.isNotBlank() },
                spot.businessHourClose?.takeIf { it.isNotBlank() },
            ).joinToString("-")
            rows.add(
                TripExportRow(
                    dayLabel = "${ri + 1}日目",
                    name = spot.name.orEmpty(),
                    arrival = spot.arrivalTime.orEmpty(),
                    departure = spot.departureTime.orEmpty(),
                    transport = listOfNotNull(
                        spot.transportation?.takeIf { it.isNotBlank() },
                        spot.transportationNote?.takeIf { it.isNotBlank() },
                    ).joinToString(" "),
                    address = spot.address.orEmpty(),
                    nearestStation = spot.nearestStation.orEmpty(),
                    hours = hours,
                    note = spot.note.orEmpty().replace("\n", " "),
                ),
            )
        }
    }
    return rows
}

private fun safeFileName(name: String): String =
    name.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "tripqot" }

/** Excel 互換の CSV(UTF-8 BOM)を作成して共有する */
fun shareTripPlanAsExcel(context: Context, plan: TripPlan) {
    val rows = buildTripExportRows(plan)
    val sb = StringBuilder("\uFEFF")
    sb.append("日,地点名,到着,出発,交通,住所,最寄り駅,営業時間,メモ\n")
    fun q(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
    rows.forEach { r ->
        sb.append(
            listOf(
                r.dayLabel, r.name, r.arrival, r.departure, r.transport,
                r.address, r.nearestStation, r.hours, r.note,
            ).joinToString(",") { q(it) },
        ).append('\n')
    }
    val file = File(context.cacheDir, "${safeFileName(plan.tripPlanName ?: "trip")}-route.csv")
    file.writeText(sb.toString(), Charsets.UTF_8)
    shareFile(context, file, "text/csv", "旅程をExcel用CSVで共有")
}

/** ルート一覧の PDF を作成して共有する */
fun shareTripPlanAsPdf(context: Context, plan: TripPlan) {
    val rows = buildTripExportRows(plan)
    val doc = PdfDocument()
    val paint = Paint().apply { textSize = 10f; isAntiAlias = true }
    val titlePaint = Paint().apply { textSize = 14f; isFakeBoldText = true; isAntiAlias = true }
    var pageNumber = 1
    var y = 40f
    fun newPage(): PdfDocument.Page {
        val page = doc.startPage(
            PdfDocument.PageInfo.Builder(595, 842, pageNumber++).create(),
        )
        y = 40f
        page.canvas.drawText(plan.tripPlanName ?: "旅程", 40f, y, titlePaint)
        y += 22f
        page.canvas.drawText("ルートのみ（画像・動画なし）", 40f, y, paint)
        y += 18f
        return page
    }
    var page = newPage()
    rows.forEach { r ->
        val line = "${r.dayLabel} | ${r.name} | ${r.arrival}-${r.departure} | ${r.transport}"
        val line2 = listOf(r.address, r.nearestStation, r.hours, r.note)
            .filter { it.isNotBlank() }
            .joinToString(" / ")
        if (y > 800f) {
            doc.finishPage(page)
            page = newPage()
        }
        page.canvas.drawText(line.take(90), 40f, y, paint)
        y += 14f
        if (line2.isNotBlank()) {
            page.canvas.drawText(line2.take(95), 48f, y, paint)
            y += 14f
        }
        y += 4f
    }
    doc.finishPage(page)
    val file = File(context.cacheDir, "${safeFileName(plan.tripPlanName ?: "trip")}-route.pdf")
    FileOutputStream(file).use { doc.writeTo(it) }
    doc.close()
    shareFile(context, file, "application/pdf", "旅程をPDFで共有")
}

private fun shareFile(context: Context, file: File, mime: String, title: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, title))
}
