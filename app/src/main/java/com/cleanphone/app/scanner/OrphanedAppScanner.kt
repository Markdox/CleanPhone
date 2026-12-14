package com.cleanphone.app.scanner

import android.content.Context
import android.content.pm.PackageManager
import android.os.Environment
import com.cleanphone.app.model.OrphanedAppFolder
import com.cleanphone.app.util.FormatUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class OrphanedAppScanner(private val context: Context) {

    data class OrphanScanResult(
        val folders: List<OrphanedAppFolder>,
        val isAndroidDataRestricted: Boolean
    )

    private val packageRegex = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+){1,}$")

    // Cartelle di sistema Android da non segnalare mai come orfane
    private val ignoredPackages = setOf(
        "com.android.providers.media",
        "com.google.android.gms",
        "com.google.android.gsf",
        "android",
        "com.cleanphone.app"
    )

    suspend fun scan(): OrphanScanResult = withContext(Dispatchers.IO) {
        val installedPackages = getInstalledPackageNames()
        val rootDir = Environment.getExternalStorageDirectory()
        val rootPath = rootDir.absolutePath

        val scanTargets = listOf(
            File(rootDir, "Android/data") to "Dati app (Android/data)",
            File(rootDir, "Android/obb") to "File OBB giochi/app (Android/obb)",
            File(rootDir, "Android/media") to "Media app (Android/media)"
        )

        var androidDataRestricted = false
        val orphaned = mutableListOf<OrphanedAppFolder>()

        for ((dir, label) in scanTargets) {
            if (!dir.exists()) continue
            val children = dir.listFiles()
            if (children == null) {
                if (dir.name == "data") {
                    androidDataRestricted = true
                }
                continue
            }
            if (dir.name == "data" && children.isEmpty()) {
                // Su Android 13/14+ listFiles() può risultare vuoto anche con MANAGE_EXTERNAL_STORAGE
                androidDataRestricted = true
            }

            for (child in children) {
                if (!child.isDirectory) continue
                val folderName = child.name
                if (folderName.startsWith(".")) continue
                if (!packageRegex.matches(folderName)) continue
                if (folderName in installedPackages || folderName in ignoredPackages) continue

                val stats = calculateFolderStats(child)
                if (stats.fileCount == 0 && stats.sizeBytes == 0L) continue

                orphaned.add(
                    OrphanedAppFolder(
                        packageName = folderName,
                        probableAppName = formatProbableAppName(folderName),
                        sourceLabel = label,
                        absolutePath = child.absolutePath,
                        displayPath = FormatUtils.toDisplayStoragePath(child.absolutePath, rootPath),
                        sizeBytes = stats.sizeBytes,
                        fileCount = stats.fileCount,
                        lastModifiedMillis = child.lastModified()
                    )
                )
            }
        }

        // Controlla anche eventuali cartelle con nome pacchetto nella root della memoria interna
        rootDir.listFiles()?.forEach { child ->
            if (!child.isDirectory) return@forEach
            val folderName = child.name
            if (!packageRegex.matches(folderName)) return@forEach
            if (folderName in installedPackages || folderName in ignoredPackages) return@forEach

            val stats = calculateFolderStats(child)
            if (stats.fileCount == 0 && stats.sizeBytes == 0L) return@forEach

            orphaned.add(
                OrphanedAppFolder(
                    packageName = folderName,
                    probableAppName = formatProbableAppName(folderName),
                    sourceLabel = "Cartella residua nella memoria",
                    absolutePath = child.absolutePath,
                    displayPath = FormatUtils.toDisplayStoragePath(child.absolutePath, rootPath),
                    sizeBytes = stats.sizeBytes,
                    fileCount = stats.fileCount,
                    lastModifiedMillis = child.lastModified()
                )
            )
        }

        OrphanScanResult(
            folders = orphaned.sortedByDescending { it.sizeBytes },
            isAndroidDataRestricted = androidDataRestricted
        )
    }

    private fun getInstalledPackageNames(): Set<String> {
        val pm = context.packageManager
        val packages = mutableSetOf<String>()
        try {
            @Suppress("DEPRECATION")
            val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            apps.forEach { packages.add(it.packageName) }
        } catch (_: Exception) {
        }
        return packages
    }

    private data class FolderStats(val sizeBytes: Long, val fileCount: Int)

    private fun calculateFolderStats(dir: File): FolderStats {
        var totalSize = 0L
        var count = 0
        val stack = ArrayDeque<File>()
        stack.add(dir)

        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            val files = current.listFiles() ?: continue
            for (file in files) {
                if (file.isDirectory) {
                    stack.add(file)
                } else {
                    totalSize += file.length()
                    count++
                }
            }
        }
        return FolderStats(totalSize, count)
    }

    private fun formatProbableAppName(packageName: String): String {
        val parts = packageName.split(".")
            .filter { it !in setOf("com", "org", "net", "io", "app", "android", "mobile", "client") }
        val candidate = parts.lastOrNull() ?: parts.firstOrNull() ?: packageName
        return candidate.replace('_', ' ')
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ITALY) else it.toString() }
    }
}
