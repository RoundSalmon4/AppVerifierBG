package dev.soupslurpr.appverifier.data

import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.Color
import dev.soupslurpr.appverifier.Source

data class VerifyAppUiState(
    val name: String = "",
    val packageName: String = "",
    val hashes: Hashes = Hashes(listOf(Source.NONE), emptyList(), false),
    val icon: Drawable? = null,
    val verificationStatus: VerificationStatus = VerificationStatus.UNKNOWN,
    val appNotFoundOrInvalidFormat: Boolean = false,
    val apkFailedToParse: Boolean = false,
    val unsupportedFileType: Boolean = false,
    val invalidHashFormat: Boolean = false,
    val multipleHashesWithoutPackageName: Boolean = false,
    val expectedHashes: List<String> = emptyList(),
    val internalDatabaseInfo: InternalDatabaseInfo = InternalDatabaseInfo(
        InternalDatabaseStatus.NOT_FOUND,
        hashSources = listOf(Source.NONE)
    ),
    val extractedFromSplitBundle: Boolean = false,
    val sender: ApkSenderInfo? = null,
)

data class ApkSenderInfo(
    val packageName: String,
    val name: String,
    val internalDatabaseInfo: InternalDatabaseInfo,
)


data class InternalDatabaseInfo(
    val internalDatabaseStatus: InternalDatabaseStatus,
    val hashSources: List<Source>,
    val domainSources: List<Source> = emptyList(),
    val knownHashSources: List<Source> = emptyList(),
    /**
     * A key-lineage nuance on top of a plain MATCH or NOMATCH: the status stays
     * MATCH/NOMATCH, but the UI can tint it orange and explain the nuance.
     */
    val keyLineageHint: KeyLineageHint = KeyLineageHint.NONE,
    val issues: List<String> = emptyList(),
    val sourceHint: SourceContextHint = SourceContextHint.NONE,
    /**
     * The MATCH came from an entry that is no longer in the current Privacy Guides
     * database, so the match is historical rather than current.
     */
    val preservedEntry: Boolean = false,
)

/**
 * True for a MATCH against an entry currently listed in the Privacy Guides database.
 * A preserved entry still matches its recorded hashes, but it is not treated as
 * verified for UI filters and sorting because Privacy Guides no longer lists it.
 */
internal fun InternalDatabaseInfo.isCurrentInternalDatabaseMatch(): Boolean =
    internalDatabaseStatus == InternalDatabaseStatus.MATCH && !preservedEntry

/**
 * Difference between the install's signing history and a recorded entry that is
 * worth explaining without changing the MATCH/NOMATCH verdict.
 */
enum class KeyLineageHint {
    NONE,
    /** MATCH: the install's keys are a proper subset of a recorded entry, so it is likely an older version. */
    OLDER_KEY,
    /** NOMATCH: the install has keys beyond any recorded entry, usually a rotation or a stale database entry. */
    NEWER_KEY,
}

/**
 * Install source context that does not change the verdict, only the explanation.
 */
enum class SourceContextHint {
    NONE,
    /** MATCH, but Android reports a source not listed for the matched entry. */
    MATCH_OTHER_SOURCE,
    /** NOMATCH, and no recorded entry lists the source Android reports. */
    MISMATCH_OTHER_SOURCE,
}

enum class InternalDatabaseStatus(
    val simpleInternalDatabaseStatus: SimpleInternalDatabaseStatus,
) {
    NOT_FOUND(SimpleInternalDatabaseStatus.NOT_FOUND),
    MATCH(SimpleInternalDatabaseStatus.SUCCESS),
    NOMATCH(SimpleInternalDatabaseStatus.FAILURE),
}

enum class SimpleInternalDatabaseStatus(val color: Color) {
    NOT_FOUND(Color(0xFF9E9E9E)),
    SUCCESS(Color(0xFF4CAF50)),
    FAILURE(Color(0xFFE53935))
}

data class Hashes(
    val sources: List<Source>,
    val hashes: List<String>,
    val hasMultipleSigners: Boolean,
    val isDebug: Boolean = false,
    val installerPackage: String = "",
    val installerSource: String = "",
    val issues: List<String> = emptyList(),
)

data class VerificationInfo(val packageName: String, val hashes: Hashes)

enum class SimpleVerificationStatus(val color: Color) {
    UNKNOWN(Color(0xFF9E9E9E)),
    SUCCESS(Color(0xFF4CAF50)),
    WARNING(Color(0xFFFF9800)),
    FAILURE(Color(0xFFE53935))
}

enum class VerificationStatus(val info: String, val simpleVerificationStatus: SimpleVerificationStatus) {
    UNKNOWN(
        "No verification text has been compared against this app yet.",
        SimpleVerificationStatus.UNKNOWN,
    ),
    MATCH(
        "Both the package name and signing certificate hash match with the expected values",
        SimpleVerificationStatus.SUCCESS,
    ),
    NOMATCH(
        "Both the package name and the signing certificate hash DO NOT match with the expected values. Please make " +
                "sure you are verifying the correct app and check the formatting.",
        SimpleVerificationStatus.FAILURE,
    ),
    PKG_NOT_GIVEN_BUT_SIG_HASH_MATCH(
        "The package name was not given but the signing certificate hash matches",
        SimpleVerificationStatus.SUCCESS,
    ),
    PKG_NOMATCH_BUT_SIG_HASH_MATCH(
        "The package name does not match but the signing certificate hash matches. Please make sure you are verifying" +
                " the correct app.",
        SimpleVerificationStatus.WARNING,
    ),
    PKG_NOT_GIVEN_AND_SIG_HASH_NOMATCH(
        "The package name was not given and the signing certificate hash DOES NOT match. Please make sure you are " +
                "verifying the correct app.",
        SimpleVerificationStatus.FAILURE,
    ),
    PKG_MATCH_BUT_SIG_HASH_NOMATCH(
        "The package name matches but the signing certificate hash DOES NOT match. Be wary, the application might " +
                "be non-genuine.",
        SimpleVerificationStatus.FAILURE
    ),
}