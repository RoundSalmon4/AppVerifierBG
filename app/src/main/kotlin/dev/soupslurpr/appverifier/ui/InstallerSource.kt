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
 * Known installer names are also matched by substring when the exact package is not listed.
 * Unknown installers keep the raw package name so new sources can be reported and added here.
 */
object InstallerSource {

    private const val SOURCE_GOOGLE_PLAY = "Google Play"
    private const val SOURCE_AURORA_STORE = "Aurora Store"
    private const val SOURCE_F_DROID = "F-Droid"
    private const val SOURCE_ACCRESCENT = "Accrescent"
    private const val SOURCE_TRIPLEBIT_APPS = "Triplebit Apps"
    private const val SOURCE_OBTAINIUM = "Obtainium"
    private const val SOURCE_GITHUB = "GitHub"
    private const val SOURCE_GITLAB = "GitLab"
    private const val SOURCE_CODEBERG = "Codeberg"
    private const val SOURCE_DEVELOPER_WEBSITE = "Developer's Website"
    private const val SOURCE_APK_INSTALLER = "APK Installer"

    data class Info(
        val installerPackage: String,
        val source: String,
    )

    private val INSTALLER_TO_LABEL = mapOf(
        "com.android.vending" to SOURCE_GOOGLE_PLAY,
        "com.google.android.feedback" to SOURCE_GOOGLE_PLAY,
        "org.fdroid.fdroid" to SOURCE_F_DROID,
        "org.fdroid.basic" to SOURCE_F_DROID,
        "com.looker.droidify" to SOURCE_F_DROID,
        "com.machiav3lli.fdroid" to SOURCE_F_DROID,
        "in.sunilpaulmathew.izzyondroid" to SOURCE_F_DROID,
        "com.aurora.adroid" to SOURCE_F_DROID,
        "com.aurora.store" to SOURCE_AURORA_STORE,
        "com.aurora.store.nightly" to SOURCE_AURORA_STORE,
        "dev.imranr.obtainium" to SOURCE_OBTAINIUM,
        "dev.imranr.obtainium.fdroid" to SOURCE_OBTAINIUM,
        "app.accrescent.client" to SOURCE_ACCRESCENT,
        "org.triplebit.apps" to SOURCE_TRIPLEBIT_APPS,
        "com.github.android" to SOURCE_GITHUB,
        "com.gitlab.android" to SOURCE_GITLAB,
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

    /** Browsers that can start an install without remaining the installer of record. */
    private val BROWSER_INITIATORS = setOf(
        "com.android.chrome",
        "com.google.android.apps.chrome",
        "org.mozilla.firefox",
        "org.mozilla.firefox_beta",
        "org.mozilla.fenix",
        "com.brave.browser",
        "com.sec.android.app.sbrowser",
    )

    fun detect(packageManager: PackageManager, packageName: String): Info {
        val (installing, initiating, packageSource) = readInstallInfo(packageManager, packageName)
        return Info(
            installerPackage = installing ?: initiating ?: "",
            source = labelFor(installing, initiating, packageSource),
        )
    }

    @SuppressLint("InlinedApi")
    internal fun labelFor(installing: String?, initiating: String?, packageSource: Int): String {
        INSTALLER_TO_LABEL[installing]?.let { return it }
        INSTALLER_TO_LABEL[initiating]?.let { return it }
        installerLabelFromName(installing)?.let { return it }
        installerLabelFromName(initiating)?.let { return it }
        if (initiating in BROWSER_INITIATORS) {
            return SOURCE_DEVELOPER_WEBSITE
        }
        if (installing in PACKAGE_INSTALLERS || initiating in PACKAGE_INSTALLERS) {
            return SOURCE_APK_INSTALLER
        }
        if (packageSource == PackageInstaller.PACKAGE_SOURCE_STORE) {
            return SOURCE_GOOGLE_PLAY
        }
        if (packageSource == PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE ||
            packageSource == PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE
        ) {
            return SOURCE_APK_INSTALLER
        }
        return installing ?: initiating ?: ""
    }

    /** Recognizes a known source when Android reports a fork or rebranded installer package. */
    private fun installerLabelFromName(installerPackage: String?): String? {
        if (installerPackage.isNullOrBlank()) return null
        return when {
            installerPackage.contains("fdroid", ignoreCase = true) -> SOURCE_F_DROID
            installerPackage.contains("aurora", ignoreCase = true) -> SOURCE_AURORA_STORE
            installerPackage.contains("accrescent", ignoreCase = true) -> SOURCE_ACCRESCENT
            installerPackage.contains("github", ignoreCase = true) -> SOURCE_GITHUB
            installerPackage.contains("gitlab", ignoreCase = true) -> SOURCE_GITLAB
            installerPackage.contains("codeberg", ignoreCase = true) -> SOURCE_CODEBERG
            else -> null
        }
    }

    /** Installer labels that can be compared with database source labels. */
    internal fun databaseSourcesFor(label: String): Set<Source> = when (label) {
        SOURCE_GOOGLE_PLAY, SOURCE_AURORA_STORE -> setOf(Source.GOOGLE_PLAY_STORE)
        SOURCE_F_DROID -> Source.entries.filterTo(HashSet()) { "F-Droid" in it.displayName }
        SOURCE_ACCRESCENT -> setOf(Source.ACCRESCENT)
        SOURCE_TRIPLEBIT_APPS -> setOf(Source.TRIPLEBIT_APPS)
        SOURCE_GITHUB -> setOf(Source.GITHUB)
        SOURCE_GITLAB -> setOf(Source.GITLAB)
        SOURCE_CODEBERG -> setOf(Source.CODEBERG)
        SOURCE_OBTAINIUM, SOURCE_DEVELOPER_WEBSITE -> setOf(
            Source.DIRECT_APK_LINK,
            Source.WEBSITE,
            Source.GITHUB,
            Source.GITLAB,
            Source.CODEBERG,
        )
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
