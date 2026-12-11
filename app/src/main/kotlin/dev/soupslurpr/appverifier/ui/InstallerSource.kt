package dev.soupslurpr.appverifier.ui

import android.annotation.SuppressLint
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import dev.soupslurpr.appverifier.Source

/**
 * Resolves an installed app's installer into the label shown on the verify screen.
 *
 * Detection is best effort. The installer of record can be a generic package installer, so the
 * initiating installer and package source are considered as fallbacks on newer Android versions.
 * Unknown installers keep the raw package name so new sources can be reported and added here.
 */
object InstallerSource {

    data class Info(
        val installerPackage: String,
        val source: String,
    )

    private val INSTALLER_TO_LABEL = mapOf(
        "com.android.vending" to "Google Play",
        "org.fdroid.fdroid" to "F-Droid",
        "org.fdroid.basic" to "F-Droid",
        "com.looker.droidify" to "F-Droid",
        "com.machiav3lli.fdroid" to "F-Droid",
        "in.sunilpaulmathew.izzyondroid" to "F-Droid",
        "com.aurora.store" to "Aurora Store",
        "dev.imranr.obtainium" to "Obtainium",
        "dev.imranr.obtainium.fdroid" to "Obtainium",
        "app.accrescent.client" to "Accrescent",
        "app.morphe.manager" to "Morphe",
        "com.sec.android.app.samsungapps" to "Galaxy Store",
        "com.huawei.appmarket" to "AppGallery",
        "com.amazon.venezia" to "Amazon Appstore",
        "com.xiaomi.market" to "GetApps",
        "com.xiaomi.mipicks" to "GetApps",
        "ru.vk.store" to "RuStore",
        "app.revanced.manager.flutter" to "ReVanced Manager",
        "com.facebook.system" to "Meta App Installer",
        "com.google.android.apps.nbu.files" to "Files by Google",
    )

    private val PACKAGE_INSTALLERS = setOf(
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.miui.packageinstaller",
        "com.samsung.android.packageinstaller",
        "com.android.shell",
    )

    fun detect(packageManager: PackageManager, packageName: String): Info {
        val (installing, initiating, packageSource) = readInstallInfo(packageManager, packageName)
        return Info(
            installerPackage = installing ?: initiating ?: "",
            source = labelFor(installing, initiating, packageSource),
        )
    }

    internal fun labelFor(installing: String?, initiating: String?, packageSource: Int): String {
        INSTALLER_TO_LABEL[installing]?.let { return it }
        INSTALLER_TO_LABEL[initiating]?.let { return it }
        if (installing in PACKAGE_INSTALLERS || initiating in PACKAGE_INSTALLERS) {
            return "APK Installer"
        }
        if (packageSource == PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE ||
            packageSource == PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE
        ) {
            return "APK Installer"
        }
        return installing ?: initiating ?: ""
    }

    /** Installer labels that can be compared with database source labels. */
    internal fun databaseSourcesFor(label: String): Set<Source> = when (label) {
        "Google Play", "Aurora Store" -> setOf(Source.GOOGLE_PLAY_STORE)
        "F-Droid" -> setOf(Source.FDROID)
        "Accrescent" -> setOf(Source.ACCRESCENT)
        else -> emptySet()
    }

    @SuppressLint("InlinedApi")
    private fun readInstallInfo(
        packageManager: PackageManager,
        packageName: String,
    ): Triple<String?, String?, Int> = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val sourceInfo = packageManager.getInstallSourceInfo(packageName)
            Triple(
                sourceInfo.installingPackageName,
                sourceInfo.initiatingPackageName,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    sourceInfo.packageSource
                } else {
                    PackageInstaller.PACKAGE_SOURCE_UNSPECIFIED
                },
            )
        } else {
            @Suppress("DEPRECATION")
            Triple(packageManager.getInstallerPackageName(packageName), null, PackageInstaller.PACKAGE_SOURCE_UNSPECIFIED)
        }
    } catch (_: Exception) {
        Triple(null, null, PackageInstaller.PACKAGE_SOURCE_UNSPECIFIED)
    }
}
