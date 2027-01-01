package com.rafiramadhan.komikbrowser.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.File

interface UpdateInstaller {
    fun canInstallPackages(): Boolean
    fun openInstallPermissionSettings()
    fun install(apkFile: File): Boolean
}

class UnavailableUpdateInstaller : UpdateInstaller {
    override fun canInstallPackages(): Boolean = false
    override fun openInstallPermissionSettings() = Unit
    override fun install(apkFile: File): Boolean = false
}

class AndroidUpdateInstaller(private val context: Context) : UpdateInstaller {
    override fun canInstallPackages(): Boolean =
        context.packageManager.canRequestPackageInstalls()

    override fun openInstallPermissionSettings() {
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    override fun install(apkFile: File): Boolean {
        if (!apkFile.isFile) return false
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.updatefileprovider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, APK_MIME)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    companion object {
        const val APK_MIME = "application/vnd.android.package-archive"
    }
}
