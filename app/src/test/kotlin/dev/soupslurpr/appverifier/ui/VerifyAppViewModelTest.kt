package dev.soupslurpr.appverifier.ui

import android.app.Application
import android.content.pm.PackageManager
import dev.soupslurpr.appverifier.Source
import dev.soupslurpr.appverifier.internalVerificationInfoDatabaseMap
import dev.soupslurpr.appverifier.data.HashVerifier
import dev.soupslurpr.appverifier.data.Hashes
import dev.soupslurpr.appverifier.data.InternalDatabaseStatus
import dev.soupslurpr.appverifier.data.KeyLineageHint
import dev.soupslurpr.appverifier.data.SourceContextHint
import dev.soupslurpr.appverifier.data.VerificationInfo
import dev.soupslurpr.appverifier.data.VerificationStatus
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class VerifyAppViewModelTest {

    private val application = mockk<Application>(relaxed = true)
    private val hashVerifier = mockk<HashVerifier>()
    private lateinit var viewModel: VerifyAppViewModel

    @BeforeEach
    fun setUp() {
        viewModel = VerifyAppViewModel(application, hashVerifier)
    }

    @Test
    fun verifyFromText_delegatesToHashVerifier() {
        val hashes = Hashes(listOf(Source.NONE), listOf("AA:BB:CC:DD"), false)
        viewModel.setAppVerificationInfo(
            name = "TestApp",
            packageName = "com.example.app",
            hashes = hashes,
            internalDatabaseInfo = mockk(relaxed = true),
        )

        every { hashVerifier.getVerificationInfoText(any()) } returns "com.example.app\nAA:BB:CC:DD"
        every { hashVerifier.isValidSha256Hash(any()) } returns true
        every { hashVerifier.parseTextToVerificationStatus(any(), any(), any()) } returns VerificationStatus.MATCH

        viewModel.verifyFromText("com.example.app\nAA:BB:CC:DD")

        verify { hashVerifier.getVerificationInfoText("com.example.app\nAA:BB:CC:DD") }
        verify { hashVerifier.parseTextToVerificationStatus(any(), any(), any()) }
        assertEquals(VerificationStatus.MATCH, viewModel.uiState.value.verificationStatus)
    }

    @Test
    fun verifyFromText_withInvalidHash_showsError() {
        val hashes = Hashes(listOf(Source.NONE), listOf("AA:BB:CC:DD"), false)
        viewModel.setAppVerificationInfo(
            name = "TestApp",
            packageName = "com.example.app",
            hashes = hashes,
            internalDatabaseInfo = mockk(relaxed = true),
        )

        every { hashVerifier.getVerificationInfoText(any()) } returns "com.example.app\ninvalid"
        every { hashVerifier.isValidSha256Hash("invalid") } returns false

        viewModel.verifyFromText("com.example.app\ninvalid")

        assertEquals(VerificationStatus.UNKNOWN, viewModel.uiState.value.verificationStatus)
        assertEquals(true, viewModel.uiState.value.invalidHashFormat)
    }

    @Test
    fun setAppVerificationInfo_clearsPreviousState() {
        viewModel.setAppVerificationInfo(
            name = "TestApp",
            packageName = "com.example.app",
            hashes = Hashes(listOf(Source.NONE), listOf("AA:BB:CC:DD"), false),
            internalDatabaseInfo = mockk(relaxed = true),
        )

        val state = viewModel.uiState.value
        assertEquals("TestApp", state.name)
        assertEquals("com.example.app", state.packageName)
        assertEquals(VerificationStatus.UNKNOWN, state.verificationStatus)
        assertEquals(false, state.invalidHashFormat)
        assertEquals(false, state.appNotFoundOrInvalidFormat)
    }

    @Test
    fun clearUiState_resetsToDefaults() {
        viewModel.setAppVerificationInfo(
            name = "TestApp",
            packageName = "com.example.app",
            hashes = Hashes(listOf(Source.NONE), listOf("AA:BB:CC:DD"), false),
            internalDatabaseInfo = mockk(relaxed = true),
        )

        viewModel.clearUiState()

        assertEquals("", viewModel.uiState.value.packageName)
    }

    @Test
    fun getInternalDatabaseInfoFromVerificationInfo_nomatch_returnsKnownHashSources() {
        every { application.packageName } returns "dev.soupslurpr.appverifier"

        val info = viewModel.getInternalDatabaseInfoFromVerificationInfo(
            VerificationInfo(
                packageName = "it.belloworld.mercurygram",
                hashes = Hashes(
                    listOf(Source.NONE),
                    listOf("AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99:AA:BB:CC:DD:EE:FF:00:11:22:33:44:55:66:77:88:99"),
                    false,
                ),
            )
        )

        assertEquals(InternalDatabaseStatus.NOMATCH, info.internalDatabaseStatus)
        assertEquals(listOf(Source.FDROID), info.knownHashSources)
    }

    @Test
    fun getInternalDatabaseInfoFromVerificationInfo_installSuperset_returnsKeyNewer() {
        every { application.packageName } returns "dev.soupslurpr.appverifier"

        val (packageName, entry) = internalVerificationInfoDatabaseMap.entries.first { (pkg, entry) ->
            pkg != "dev.soupslurpr.appverifier" &&
                entry.hashesList.any { !it.hasMultipleSigners && it.hashes.isNotEmpty() }
        }
        val singleSignerBlock = entry.hashesList.first {
            !it.hasMultipleSigners && it.hashes.isNotEmpty()
        }
        val installHashes = singleSignerBlock.hashes +
            "FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF"

        val info = viewModel.getInternalDatabaseInfoFromVerificationInfo(
            VerificationInfo(
                packageName = packageName,
                hashes = Hashes(
                    listOf(Source.NONE),
                    installHashes,
                    false,
                ),
            )
        )

        assertEquals(InternalDatabaseStatus.NOMATCH, info.internalDatabaseStatus)
        assertEquals(KeyLineageHint.NEWER_KEY, info.keyLineageHint)
    }

    @Test
    fun getInternalDatabaseInfoFromVerificationInfo_installSubset_staysMatchAsOlderKey() {
        every { application.packageName } returns "dev.soupslurpr.appverifier"

        // Pick a single-signer block with at least two fingerprints whose first
        // fingerprint does not equal another block, so the subset install cannot
        // be preempted by an exact MATCH against a different block.
        val candidate = internalVerificationInfoDatabaseMap.entries
            .firstNotNullOfOrNull { (pkg, entry) ->
                if (pkg == "dev.soupslurpr.appverifier") return@firstNotNullOfOrNull null
                val block = entry.hashesList.firstOrNull { b ->
                    !b.hasMultipleSigners && b.hashes.size >= 2 &&
                        entry.hashesList.none { other ->
                            other !== b && other.hashes.toSet() == setOf(b.hashes.first())
                        }
                }
                if (block == null) null else Triple(pkg, entry, block)
            }
        val (packageName, entry, multiHashBlock) = requireNotNull(candidate)
        val installHashes = listOf(multiHashBlock.hashes.first())

        val info = viewModel.getInternalDatabaseInfoFromVerificationInfo(
            VerificationInfo(
                packageName = packageName,
                hashes = Hashes(
                    listOf(Source.NONE),
                    installHashes,
                    false,
                ),
            )
        )

        assertEquals(InternalDatabaseStatus.MATCH, info.internalDatabaseStatus)
        assertEquals(KeyLineageHint.OLDER_KEY, info.keyLineageHint)
    }

    @Test
    fun isAndroidDebugCertificateSubject_matchesKnownDebugSubjects() {
        assertEquals(true, isAndroidDebugCertificateSubject("C=US,O=Android,CN=Android Debug"))
        assertEquals(true, isAndroidDebugCertificateSubject("CN=Android Debug,O=Android,C=US"))
        assertEquals(
            true,
            isAndroidDebugCertificateSubject("CN=Android Debug,OU=Debug,O=AppVerifier,L=Unknown,ST=Unknown,C=US"),
        )
    }

    @Test
    fun isAndroidDebugCertificateSubject_rejectsSimilarSubjects() {
        assertEquals(false, isAndroidDebugCertificateSubject("CN=Android Debug,O=Not Android,C=US"))
        assertEquals(false, isAndroidDebugCertificateSubject("CN=Debug,O=Android,C=US"))
        assertEquals(false, isAndroidDebugCertificateSubject("E=Android Debug"))
    }

    @Test
    @Suppress("DEPRECATION")
    fun apkInfoFlags_includeBothCertificateFlags() {
        val flags = apkInfoFlags()
        assertEquals(true, flags and PackageManager.GET_SIGNING_CERTIFICATES != 0)
        assertEquals(true, flags and PackageManager.GET_SIGNATURES != 0)
    }

    @Test
    fun matchFromUnlistedSource_showsSourceHint() {
        every { application.packageName } returns "dev.soupslurpr.appverifier"
        val packageName = "it.belloworld.mercurygram"
        val entry = requireNotNull(internalVerificationInfoDatabaseMap[packageName])
        val hashes = entry.hashesList.first().hashes

        val info = viewModel.getInternalDatabaseInfoFromVerificationInfo(
            VerificationInfo(
                packageName = packageName,
                hashes = Hashes(listOf(Source.NONE), hashes, false, installerSource = "Google Play"),
            )
        )

        assertEquals(InternalDatabaseStatus.MATCH, info.internalDatabaseStatus)
        assertEquals(SourceContextHint.MATCH_OTHER_SOURCE, info.sourceHint)
    }

    @Test
    fun matchFromListedSource_hasNoSourceHint() {
        every { application.packageName } returns "dev.soupslurpr.appverifier"
        val packageName = "it.belloworld.mercurygram"
        val entry = requireNotNull(internalVerificationInfoDatabaseMap[packageName])
        val hashes = entry.hashesList.first().hashes

        val info = viewModel.getInternalDatabaseInfoFromVerificationInfo(
            VerificationInfo(
                packageName = packageName,
                hashes = Hashes(listOf(Source.NONE), hashes, false, installerSource = "F-Droid"),
            )
        )

        assertEquals(InternalDatabaseStatus.MATCH, info.internalDatabaseStatus)
        assertEquals(SourceContextHint.NONE, info.sourceHint)
    }

    @Test
    fun mismatchFromUnlistedSource_showsSourceHint() {
        every { application.packageName } returns "dev.soupslurpr.appverifier"
        val info = viewModel.getInternalDatabaseInfoFromVerificationInfo(
            VerificationInfo(
                packageName = "it.belloworld.mercurygram",
                hashes = Hashes(
                    listOf(Source.NONE),
                    listOf("FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF:FF"),
                    false,
                    installerSource = "Google Play",
                ),
            )
        )

        assertEquals(InternalDatabaseStatus.NOMATCH, info.internalDatabaseStatus)
        assertEquals(SourceContextHint.MISMATCH_OTHER_SOURCE, info.sourceHint)
    }
}
