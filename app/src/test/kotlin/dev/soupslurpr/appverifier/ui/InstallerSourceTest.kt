package dev.soupslurpr.appverifier.ui

import android.content.pm.PackageInstaller
import dev.soupslurpr.appverifier.Source
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class InstallerSourceTest {

    @Test
    fun mapsReportedInstallerPackages() {
        assertEquals(
            "ReVanced Manager",
            InstallerSource.labelFor("app.revanced.manager.flutter", null, PackageInstaller.PACKAGE_SOURCE_UNSPECIFIED),
        )
        assertEquals(
            "Meta App Installer",
            InstallerSource.labelFor("com.facebook.system", null, PackageInstaller.PACKAGE_SOURCE_UNSPECIFIED),
        )
        assertEquals(
            "Files by Google",
            InstallerSource.labelFor("com.google.android.apps.nbu.files", null, PackageInstaller.PACKAGE_SOURCE_UNSPECIFIED),
        )
    }

    @Test
    fun usesInitiatingInstallerWhenInstallingInstallerIsGeneric() {
        assertEquals(
            "Meta App Installer",
            InstallerSource.labelFor(
                "com.android.packageinstaller",
                "com.facebook.system",
                PackageInstaller.PACKAGE_SOURCE_UNSPECIFIED,
            ),
        )
    }

    @Test
    fun mapsGenericInstallerToApkInstaller() {
        assertEquals(
            "APK Installer",
            InstallerSource.labelFor(
                "com.android.packageinstaller",
                null,
                PackageInstaller.PACKAGE_SOURCE_LOCAL_FILE,
            ),
        )
    }

    @Test
    fun keepsUnknownInstallerAsRawPackage() {
        assertEquals(
            "com.example.unknown.installer",
            InstallerSource.labelFor(
                "com.example.unknown.installer",
                null,
                PackageInstaller.PACKAGE_SOURCE_UNSPECIFIED,
            ),
        )
    }

    @Test
    fun mapsInstallerLabelsToDatabaseSources() {
        assertEquals(setOf(Source.GOOGLE_PLAY_STORE), InstallerSource.databaseSourcesFor("Google Play"))
        assertEquals(setOf(Source.GOOGLE_PLAY_STORE), InstallerSource.databaseSourcesFor("Aurora Store"))
        assertEquals(setOf(Source.FDROID), InstallerSource.databaseSourcesFor("F-Droid"))
        assertEquals(setOf(Source.ACCRESCENT), InstallerSource.databaseSourcesFor("Accrescent"))
        assertEquals(emptySet<Source>(), InstallerSource.databaseSourcesFor("APK Installer"))
        assertEquals(emptySet<Source>(), InstallerSource.databaseSourcesFor("com.example.unknown"))
    }

    @Test
    fun mapsAccrescentInstallerPackageToDatabaseSource() {
        val label = InstallerSource.labelFor(
            "app.accrescent.client",
            null,
            PackageInstaller.PACKAGE_SOURCE_UNSPECIFIED,
        )
        assertEquals("Accrescent", label)
        assertEquals(setOf(Source.ACCRESCENT), InstallerSource.databaseSourcesFor(label))
    }
}
