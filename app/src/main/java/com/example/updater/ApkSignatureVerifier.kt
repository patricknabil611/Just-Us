package com.example.updater

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.io.File
import java.security.MessageDigest
import java.util.Locale

sealed interface ApkVerificationResult {
    data object Verified : ApkVerificationResult
    data class PackageNameMismatch(val foundPackageName: String?) : ApkVerificationResult
    data object SignatureMismatch : ApkVerificationResult
    data class UnreadableApk(val detail: String?) : ApkVerificationResult
}

/**
 * Verifies a downloaded APK's package name and signing certificate SHA-256 digest against
 * the currently installed Just Us app before handing off to Android's Package Installer.
 *
 * Catching signature mismatches early lets us give a clear keystore explanation instead of
 * Android's generic "App not installed as package conflicts with an existing package" error.
 */
object ApkSignatureVerifier {

    fun verifyDownloadedApk(context: Context, apkFile: File): ApkVerificationResult {
        if (!apkFile.exists() || !apkFile.isFile) {
            return ApkVerificationResult.UnreadableApk("APK file missing")
        }
        val pm = context.packageManager

        val installedInfo = getInstalledPackageInfo(pm, context.packageName)
            ?: return ApkVerificationResult.UnreadableApk("Could not inspect installed app certificate")
        val archiveInfo = getArchivePackageInfo(pm, apkFile.absolutePath)
            ?: return ApkVerificationResult.UnreadableApk("Downloaded file is not a valid Android APK")

        if (archiveInfo.packageName != context.packageName) {
            return ApkVerificationResult.PackageNameMismatch(archiveInfo.packageName)
        }

        val installedDigests = extractCertSha256Digests(installedInfo)
        val archiveDigests = extractCertSha256Digests(archiveInfo)

        if (installedDigests.isEmpty() || archiveDigests.isEmpty()) {
            return ApkVerificationResult.SignatureMismatch
        }

        val matches = installedDigests.any { it in archiveDigests }
        return if (matches) {
            ApkVerificationResult.Verified
        } else {
            ApkVerificationResult.SignatureMismatch
        }
    }

    @Suppress("DEPRECATION")
    private fun getInstalledPackageInfo(pm: PackageManager, packageName: String): PackageInfo? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
            }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun getArchivePackageInfo(pm: PackageManager, apkPath: String): PackageInfo? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    apkPath,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES)
            }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun extractCertSha256Digests(info: PackageInfo): Set<String> {
        val signatures: Array<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo ?: return emptySet()
            if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
        } else {
            info.signatures ?: emptyArray()
        }

        val digest = MessageDigest.getInstance("SHA-256")
        return signatures.map { sig ->
            digest.reset()
            digest.digest(sig.toByteArray())
                .joinToString(":") { b -> "%02X".format(Locale.US, b) }
        }.toSet()
    }
}
