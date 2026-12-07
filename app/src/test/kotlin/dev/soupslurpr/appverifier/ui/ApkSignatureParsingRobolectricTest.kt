package dev.soupslurpr.appverifier.ui

import android.content.pm.PackageManager
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ApkSignatureParsingRobolectricTest {

    private fun apkPath(): String {
        val resource = requireNotNull(javaClass.getResource("/apk/debug-v1.apk"))
        return File(resource.toURI()).absolutePath
    }

    @Test
    fun getPackageArchiveInfo_withBothFlags_returnsSigningInfo() {
        val packageManager = RuntimeEnvironment.getApplication().packageManager
        val info = packageManager.getPackageArchiveInfo(apkPath(), apkInfoFlags())

        assertNotNull(info)
        assertNotNull(info!!.signingInfo)
    }

    @Test
    fun getPackageArchiveInfo_withoutLegacyFlag_returnsNoSigningInfo() {
        val packageManager = RuntimeEnvironment.getApplication().packageManager
        val info = packageManager.getPackageArchiveInfo(
            apkPath(),
            PackageManager.GET_SIGNING_CERTIFICATES,
        )

        assertNotNull(info)
        assertNull(info!!.signingInfo)
    }
}
