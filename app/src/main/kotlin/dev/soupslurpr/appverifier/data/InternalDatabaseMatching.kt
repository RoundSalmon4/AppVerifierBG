package dev.soupslurpr.appverifier.data

internal enum class InternalDatabaseEntryMatch {
    MATCH,
    KEY_NEWER,
    KEY_OLDER,
    NOMATCH,
}

internal data class InternalDatabaseEntryMatchResult(
    val match: InternalDatabaseEntryMatch,
    val matchedHashes: Hashes? = null,
)

/**
 * Matches an install's signing hashes against a package's internal database
 * hash blocks.
 *
 * MATCH is strict set equality of fingerprints, so it can only ever produce a
 * false mismatch, never a false verification. When there is no exact match and
 * both the install and a database block are single-signer, the direction of a
 * proper super/subset is reported as KEY_NEWER or KEY_OLDER so the UI can warn
 * without treating the app as verified:
 * - a block that is a proper subset of the install means the install has keys
 *   the database does not, which is usually a key rotation or a stale entry;
 * - a block that is a proper superset of the install means the install is an
 *   older version of a lineage the database already knows.
 * Overlapping keys without containment, multi-signer histories, and empty
 * installs stay NOMATCH: subset reasoning is only sound for single-signer
 * histories on both sides.
 */
internal fun matchInternalDatabaseEntry(
    hashBlocks: List<Hashes>,
    installHashes: Hashes,
): InternalDatabaseEntryMatchResult {
    val installFingerprints = installHashes.hashes.toSet()

    // Strict set equality is the only state treated as verified.
    hashBlocks.find { it.hashes.toSet() == installFingerprints }?.let { block ->
        return InternalDatabaseEntryMatchResult(InternalDatabaseEntryMatch.MATCH, block)
    }

    if (installHashes.hasMultipleSigners || installFingerprints.isEmpty()) {
        return InternalDatabaseEntryMatchResult(InternalDatabaseEntryMatch.NOMATCH)
    }

    // The install is an older version of a lineage the database knows.
    val olderKeyBlock = hashBlocks.find { block ->
        !block.hasMultipleSigners &&
            block.hashes.isNotEmpty() &&
            block.hashes.toSet() != installFingerprints &&
            block.hashes.toSet().containsAll(installFingerprints)
    }
    if (olderKeyBlock != null) {
        return InternalDatabaseEntryMatchResult(InternalDatabaseEntryMatch.KEY_OLDER, olderKeyBlock)
    }

    // The install has keys the database does not record: possible rotation.
    val newerKeyBlock = hashBlocks.find { block ->
        !block.hasMultipleSigners &&
            block.hashes.isNotEmpty() &&
            block.hashes.toSet() != installFingerprints &&
            installFingerprints.containsAll(block.hashes.toSet())
    }

    return if (newerKeyBlock != null) {
        InternalDatabaseEntryMatchResult(InternalDatabaseEntryMatch.KEY_NEWER, newerKeyBlock)
    } else {
        InternalDatabaseEntryMatchResult(InternalDatabaseEntryMatch.NOMATCH)
    }
}

/**
 * Whether [packageName] matched an entry that is preserved because Privacy Guides
 * no longer lists it. The package name and certificate set still agree, but the
 * entry is not part of the current Privacy Guides database, so the match is historical.
 */
internal fun isPreservedDatabaseEntry(
    packageName: String,
    preservedPackages: Set<String>,
): Boolean = packageName in preservedPackages
