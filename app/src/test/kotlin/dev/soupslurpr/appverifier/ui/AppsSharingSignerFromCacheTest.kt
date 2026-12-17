package dev.soupslurpr.appverifier.ui

import dev.soupslurpr.appverifier.Source
import dev.soupslurpr.appverifier.data.Hashes
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AppsSharingSignerFromCacheTest {

    private fun hashes(vararg values: String) = Hashes(listOf(Source.NONE), values.toList(), false)

    @Test
    fun findsAndSortsAppsWithSharedHash() {
        val hashesByPackage = mapOf(
            "com.example.target" to hashes("AA:BB"),
            "com.example.zebra" to hashes("AA:BB"),
            "com.example.alpha" to hashes("AA:BB"),
            "com.example.other" to hashes("CC:DD"),
        )
        val namesByPackage = mapOf(
            "com.example.target" to "Target",
            "com.example.zebra" to "Zebra",
            "com.example.alpha" to "Alpha",
            "com.example.other" to "Other",
        )

        assertEquals(
            listOf("Alpha", "Zebra"),
            appsSharingSignerFromCache("com.example.target", hashesByPackage, namesByPackage),
        )
    }

    @Test
    fun excludesTargetAndIgnoresEmptyHashes() {
        val hashesByPackage = mapOf(
            "com.example.target" to hashes("AA:BB"),
            "com.example.empty" to hashes(),
        )
        val namesByPackage = mapOf(
            "com.example.target" to "Target",
            "com.example.empty" to "Empty",
        )

        assertEquals(
            emptyList<String>(),
            appsSharingSignerFromCache("com.example.target", hashesByPackage, namesByPackage),
        )
    }

    @Test
    fun returnsEmptyWhenPackageIsNotCached() {
        assertEquals(
            emptyList<String>(),
            appsSharingSignerFromCache("com.example.missing", emptyMap(), emptyMap()),
        )
    }
}
