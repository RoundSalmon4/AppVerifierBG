package dev.soupslurpr.appverifier.data

import dev.soupslurpr.appverifier.internalVerificationInfoDatabase
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BundledDatabaseTest {

    private val packagePattern = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")
    private val fingerprintPattern = Regex("^[0-9A-Fa-f]{2}(:[0-9A-Fa-f]{2})*$")

    @Test
    fun allPackagesHaveValidNames() {
        internalVerificationInfoDatabase.forEach { entry ->
            assertTrue(
                packagePattern.matches(entry.packageName),
                "Invalid package name: ${entry.packageName}",
            )
        }
    }

    @Test
    fun bundledDatabaseIncludesUpstreamIssueReferences() {
        assertTrue(
            internalVerificationInfoDatabase.any { entry ->
                entry.hashesList.any { it.issues.isNotEmpty() }
            },
        )
    }

    @Test
    fun allFingerprintsAreWellFormed() {
        internalVerificationInfoDatabase.forEach { entry ->
            entry.hashesList.forEach { hashes ->
                hashes.hashes.forEach { fingerprint ->
                    assertTrue(
                        fingerprintPattern.matches(fingerprint),
                        "Invalid fingerprint for ${entry.packageName}: $fingerprint",
                    )
                }
            }
        }
    }
}
