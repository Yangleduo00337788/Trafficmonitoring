package com.yangleduo.trafficmonitoring.service

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.yangleduo.trafficmonitoring.common.Formatters
import com.yangleduo.trafficmonitoring.data.db.entity.TrafficUsageEntity
import com.yangleduo.trafficmonitoring.data.model.ReportExport
import java.io.File

class ReportExporter(private val context: Context) {

    fun exportCsv(fileName: String, rows: List<TrafficUsageEntity>): ReportExport {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportDir, fileName)
        val csv = buildString {
            appendLine("appName,packageName,category,startAt,endAt,rxBytes,txBytes,totalBytes")
            rows.forEach { row ->
                appendLine(
                    listOf(
                        escape(row.appName),
                        escape(row.packageName),
                        escape(row.category),
                        Formatters.formatTimestamp(row.startAt),
                        Formatters.formatTimestamp(row.endAt),
                        row.rxBytes.toString(),
                        row.txBytes.toString(),
                        (row.rxBytes + row.txBytes).toString()
                    ).joinToString(",")
                )
            }
        }
        file.writeText(csv)
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return ReportExport(fileName = file.name, uriString = uri.toString())
    }

    private fun escape(value: String): String {
        return "\"${value.replace("\"", "\"\"")}\""
    }
}
