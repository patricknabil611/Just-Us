package com.example.updater

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

/**
 * Handles "Install unknown apps" permission checks and FileProvider-backed handoff
 * to Android's system Package Installer.
 */
object ApkInstaller {

    private const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    /**
     * Builds the system settings Intent taking the user directly to the
     * "Install unknown apps" permission toggle for Just Us.
     */
    fun buildUnknownSourcesSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    /**
     * Resolves the strictly confined `cacheDir/app_updates` directory matching
     * `res/xml/updater_file_paths.xml`.
     */
    fun getUpdatesCacheDir(context: Context): File {
        return File(context.applicationContext.cacheDir, UpdaterConfig.UPDATE_CACHE_SUBDIR).apply {
            if (!exists()) mkdirs()
        }
    }

    /**
     * Launches Android's system Package Installer for a verified APK file located inside
     * `cacheDir/app_updates/`.
     */
    fun launchPackageInstaller(context: Context, apkFile: File): Result<Unit> {
        return runCatching {
            val baseDir = getUpdatesCacheDir(context).canonicalFile
            val canonicalApk = apkFile.canonicalFile
            require(canonicalApk.path.startsWith(baseDir.path + File.separator)) {
                "APK path must stay inside updates cache directory"
            }
            require(canonicalApk.exists() && canonicalApk.isFile) {
                "Update APK file not found"
            }

            val authority = "${context.packageName}.fileprovider"
            val contentUri = FileProvider.getUriForFile(context, authority, canonicalApk)

            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
        }
    }
}
