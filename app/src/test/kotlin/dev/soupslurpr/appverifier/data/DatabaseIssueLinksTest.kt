package dev.soupslurpr.appverifier.data

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DatabaseIssueLinksTest {

    @Test
    fun gitHubIssueReferenceMapsToIssueUrl() {
        assertEquals(
            "https://github.com/privacyguides/verified-apps/issues/198",
            databaseIssueUrl("GH-198"),
        )
    }

    @Test
    fun codebergIssueReferenceMapsToIssueUrl() {
        assertEquals(
            "https://codeberg.org/privacyguides/verified-apps/issues/467",
            databaseIssueUrl("CB-467"),
        )
    }

    @Test
    fun unrelatedReferenceHasNoUrl() {
        assertNull(databaseIssueUrl("OTHER-1"))
        assertNull(databaseIssueUrl("GH-abc"))
        assertNull(databaseIssueUrl(""))
    }
}
