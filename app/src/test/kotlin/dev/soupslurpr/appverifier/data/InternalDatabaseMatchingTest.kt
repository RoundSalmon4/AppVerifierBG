package dev.soupslurpr.appverifier.data

import dev.soupslurpr.appverifier.Source
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class InternalDatabaseMatchingTest {

    private fun hashes(
        vararg fingerprints: String,
        multipleSigners: Boolean = false,
    ) = Hashes(
        sources = listOf(Source.NONE),
        hashes = fingerprints.toList(),
        hasMultipleSigners = multipleSigners,
    )

    @Test
    fun exactMatch_returnsMatch() {
        val result = matchInternalDatabaseEntry(
            hashBlocks = listOf(hashes("AA", "BB")),
            installHashes = hashes("AA", "BB"),
        )

        assertEquals(InternalDatabaseEntryMatch.MATCH, result.match)
    }

    @Test
    fun databaseSuperset_returnsKeyOlder() {
        val result = matchInternalDatabaseEntry(
            hashBlocks = listOf(hashes("AA", "BB")),
            installHashes = hashes("AA"),
        )

        assertEquals(InternalDatabaseEntryMatch.KEY_OLDER, result.match)
    }

    @Test
    fun keyOlder_beatsKeyNewer() {
        val result = matchInternalDatabaseEntry(
            hashBlocks = listOf(hashes("AA"), hashes("AA", "BB", "CC")),
            installHashes = hashes("AA", "BB"),
        )

        assertEquals(InternalDatabaseEntryMatch.KEY_OLDER, result.match)
    }

    @Test
    fun emptyInstall_returnsNomatch() {
        val result = matchInternalDatabaseEntry(
            hashBlocks = listOf(hashes("AA")),
            installHashes = hashes(),
        )

        assertEquals(InternalDatabaseEntryMatch.NOMATCH, result.match)
    }

    @Test
    fun installSupersetSingleSigner_returnsKeyNewer() {
        val result = matchInternalDatabaseEntry(
            hashBlocks = listOf(hashes("AA")),
            installHashes = hashes("AA", "BB"),
        )

        assertEquals(InternalDatabaseEntryMatch.KEY_NEWER, result.match)
    }

    @Test
    fun overlappingKeysWithoutContainment_returnsNomatch() {
        val result = matchInternalDatabaseEntry(
            hashBlocks = listOf(hashes("AA", "BB")),
            installHashes = hashes("BB", "CC"),
        )

        assertEquals(InternalDatabaseEntryMatch.NOMATCH, result.match)
    }

    @Test
    fun multiSignerInstall_returnsNomatch() {
        val result = matchInternalDatabaseEntry(
            hashBlocks = listOf(hashes("AA")),
            installHashes = hashes("AA", "BB", multipleSigners = true),
        )

        assertEquals(InternalDatabaseEntryMatch.NOMATCH, result.match)
    }

    @Test
    fun multiSignerDatabaseBlock_returnsNomatch() {
        val result = matchInternalDatabaseEntry(
            hashBlocks = listOf(hashes("AA", multipleSigners = true)),
            installHashes = hashes("AA", "BB"),
        )

        assertEquals(InternalDatabaseEntryMatch.NOMATCH, result.match)
    }

    @Test
    fun emptyDatabaseBlock_doesNotReturnKeyNewer() {
        val result = matchInternalDatabaseEntry(
            hashBlocks = listOf(hashes()),
            installHashes = hashes("AA", "BB"),
        )

        assertEquals(InternalDatabaseEntryMatch.NOMATCH, result.match)
    }

    @Test
    fun multiSignerDatabaseBlockContainingInstall_returnsMatch() {
        val result = matchInternalDatabaseEntry(
            hashBlocks = listOf(hashes("AA", "BB", multipleSigners = true)),
            installHashes = hashes("AA", "BB"),
        )

        assertEquals(InternalDatabaseEntryMatch.MATCH, result.match)
    }

    @Test
    fun preservedPackagesMarkOnlyTheirOwnEntries() {
        val preserved = setOf("com.old.app")

        assertEquals(true, isPreservedDatabaseEntry("com.old.app", preserved))
        assertEquals(false, isPreservedDatabaseEntry("com.current.app", preserved))
        assertEquals(false, isPreservedDatabaseEntry("com.old.app", emptySet()))
    }

    @Test
    fun currentInternalMatchExcludesPreservedEntries() {
        val current = InternalDatabaseInfo(InternalDatabaseStatus.MATCH, listOf(Source.NONE))
        val legacy = current.copy(preservedEntry = true)
        val notFound = InternalDatabaseInfo(InternalDatabaseStatus.NOT_FOUND, listOf(Source.NONE))
        val mismatch = InternalDatabaseInfo(InternalDatabaseStatus.NOMATCH, listOf(Source.NONE))

        assertEquals(true, current.isCurrentInternalDatabaseMatch())
        assertEquals(false, legacy.isCurrentInternalDatabaseMatch())
        assertEquals(false, notFound.isCurrentInternalDatabaseMatch())
        assertEquals(false, mismatch.isCurrentInternalDatabaseMatch())
    }
}
