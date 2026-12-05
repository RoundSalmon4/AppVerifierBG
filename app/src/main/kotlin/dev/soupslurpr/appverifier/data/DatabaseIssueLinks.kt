package dev.soupslurpr.appverifier.data

/** Link to the upstream submission issue named by a database issue reference. */
internal fun databaseIssueUrl(issue: String): String? {
    val match = Regex("(GH|CB)-([0-9]+)").matchEntire(issue) ?: return null
    val (tracker, number) = match.destructured
    return when (tracker) {
        "GH" -> "https://github.com/privacyguides/verified-apps/issues/$number"
        else -> "https://codeberg.org/privacyguides/verified-apps/issues/$number"
    }
}
