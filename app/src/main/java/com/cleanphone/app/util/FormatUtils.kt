package com.cleanphone.app.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

object FormatUtils {

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val digitGroups = (log10(bytes.toDouble()) / log10(1024.0)).toInt()
            .coerceIn(0, units.lastIndex)
        val value = bytes / 1024.0.pow(digitGroups.toDouble())
        return String.format(Locale.ITALY, "%.1f %s", value, units[digitGroups])
    }

    fun formatDate(millis: Long): String {
        if (millis <= 0L) return "Data sconosciuta"
        val formatter = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ITALY)
        return formatter.format(Date(millis))
    }

    fun toDisplayStoragePath(absolutePath: String, rootPath: String): String {
        return if (absolutePath.startsWith(rootPath)) {
            val relative = absolutePath.removePrefix(rootPath).trimStart('/')
            if (relative.isEmpty()) "Memoria interna" else "Memoria interna/$relative"
        } else {
            absolutePath
        }
    }
}
