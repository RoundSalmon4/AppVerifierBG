package dev.soupslurpr.appverifier.data

internal enum class InternalDatabaseEntryMatch {
    MATCH,
    KEY_NEWER,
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
 * A database block that contains every install hash is a MATCH. When both the
 * install and a database block are single-signer and the block is a proper
 * subset of the install, the install has keys the database does not. That is
 * reported as KEY_NEWER so the UI can warn about a possible rotation or a
 * stale database entry without treating it as verified.
 */
internal fun matchInternalDatabaseEntry(
    hashBlocks: List<Hashes>,
    installHashes: Hashes,
): InternalDatabaseEntryMatchResult {
    val installFingerprints = installHashes.hashes.toSet()

    hashBlocks.find { it.hashes.toSet().containsAll(installFingerprints) }?.let { block ->
        return InternalDatabaseEntryMatchResult(InternalDatabaseEntryMatch.MATCH, block)
    }

    if (installHashes.hasMultipleSigners) {
        return InternalDatabaseEntryMatchResult(InternalDatabaseEntryMatch.NOMATCH)
    }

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
