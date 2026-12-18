package dev.soupslurpr.appverifier.ui

import android.content.pm.PackageInstaller
import dev.soupslurpr.appverifier.Source
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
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
    fun mapsAdditionalKnownInstallerPackages() {
        val unspecified = PackageInstaller.PACKAGE_SOURCE_UNSPECIFIED
        assertEquals(
            "Google Play",
            InstallerSource.labelFor("com.google.android.feedback", null, unspecified),
        )
        assertEquals(
            "Aurora Store",
            InstallerSource.labelFor("com.aurora.store.nightly", null, unspecified),
        )
        assertEquals(
            "F-Droid",
            InstallerSource.labelFor("com.aurora.adroid", null, unspecified),
        )
        assertEquals(
            "Accrescent",
            InstallerSource.labelFor("app.accrescent.client", null, unspecified),
        )
        assertEquals(
            "Triplebit Apps",
            InstallerSource.labelFor("org.triplebit.apps", null, unspecified),
        )
        assertEquals(
            "GitHub",
            InstallerSource.labelFor("com.github.android", null, unspecified),
        )
        assertEquals(
            "GitLab",
            InstallerSource.labelFor("com.gitlab.android", null, unspecified),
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
    fun usesBrowserInitiatorAsDeveloperWebsite() {
        assertEquals(
            "Developer's Website",
            InstallerSource.labelFor(
                "com.android.packageinstaller",
                "org.mozilla.fenix",
                PackageInstaller.PACKAGE_SOURCE_UNSPECIFIED,
            ),
        )
    }

    @Test
    fun mapsStorePackageSourceToGooglePlay() {
        assertEquals(
            "Google Play",
            InstallerSource.labelFor(null, null, PackageInstaller.PACKAGE_SOURCE_STORE),
        )
    }

    @Test
    fun mapsKnownInstallerNameSubstrings() {
        val unspecified = PackageInstaller.PACKAGE_SOURCE_UNSPECIFIED
        assertEquals(
            "F-Droid",
            InstallerSource.labelFor("org.example.fdroid.client", null, unspecified),
        )
        assertEquals(
            "Codeberg",
            InstallerSource.labelFor("org.example.codeberg.installer", null, unspecified),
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
        assertTrue(Source.APP_FDROID_REPO in InstallerSource.databaseSourcesFor("F-Droid"))
        assertEquals(setOf(Source.ACCRESCENT), InstallerSource.databaseSourcesFor("Accrescent"))
        assertEquals(setOf(Source.TRIPLEBIT_APPS), InstallerSource.databaseSourcesFor("Triplebit Apps"))
        assertEquals(setOf(Source.GITHUB), InstallerSource.databaseSourcesFor("GitHub"))
        assertEquals(setOf(Source.GITLAB), InstallerSource.databaseSourcesFor("GitLab"))
        assertEquals(setOf(Source.CODEBERG), InstallerSource.databaseSourcesFor("Codeberg"))
        val directSources = setOf(
            Source.DIRECT_APK_LINK,
            Source.WEBSITE,
            Source.GITHUB,
            Source.GITLAB,
            Source.CODEBERG,
        )
        assertEquals(directSources, InstallerSource.databaseSourcesFor("Developer's Website"))
        assertEquals(directSources, InstallerSource.databaseSourcesFor("Obtainium"))
        assertEquals(emptySet<Source>(), InstallerSource.databaseSourcesFor("APK Installer"))
        assertEquals(emptySet<Source>(), InstallerSource.databaseSourcesFor("com.example.unknown"))
    }
}
