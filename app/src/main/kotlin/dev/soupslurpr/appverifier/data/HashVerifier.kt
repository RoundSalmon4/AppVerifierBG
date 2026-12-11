package dev.soupslurpr.appverifier.data

class HashVerifier {

    fun isValidSha256Hash(hash: String): Boolean {
        if (Regex("^[0-9A-Fa-f]{64}$").matches(hash)) return true
        if (Regex("^[0-9A-Fa-f]{2}(:[0-9A-Fa-f]{2}){31}$").matches(hash)) return true
        return false
    }

    fun getVerificationInfoText(text: String): String {
        val trimmedText = text.trim().trim('"').lines().joinToString("") { it.trim().plus('\n') }

        return if (trimmedText.contains('"') || trimmedText.contains(' ')) {
            trimmedText
                .lines()
                .filter { it.isNotBlank() }
                .flatMap { line ->
                    line.trim()
                        .replace('"', ' ')
                        .split(' ')
                        .map { it.trim() }
                        .filter { it.isNotBlank() }
                }
                .filterNot { Regex("^[A-Za-z][A-Za-z0-9-]*:$").matches(it) }
                .joinToString("\n")
                .trim() + "\n"
        } else {
            trimmedText
        }
    }

    fun parseTextToVerificationStatus(
        text: String,
        currentHashes: Hashes,
        currentPackageName: String,
    ): VerificationStatus {
        val verificationInfoText = getVerificationInfoText(text)
        return parseVerificationInfoTextToVerificationStatus(verificationInfoText, currentHashes, currentPackageName)
    }

    fun convertHexHashToColonFormat(hexHash: String): String {
        return hexHash.chunked(2).joinToString(":").uppercase()
    }

    private fun normalizeHashLine(line: String): String {
        val trimmed = line.trim()
        return if (isValidSha256Hash(trimmed)) {
            if (trimmed.length == 64) convertHexHashToColonFormat(trimmed) else trimmed.uppercase()
        } else {
            trimmed
        }
    }

    private fun parseVerificationInfoTextToVerificationStatus(
        verificationInfoText: String,
        currentHashes: Hashes,
        currentPackageName: String,
    ): VerificationStatus {
        val lines = verificationInfoText.trimEnd().lines().map { normalizeHashLine(it) }
        val currentHashesNormalized = currentHashes.hashes.map { normalizeHashLine(it) }

        if (currentHashesNormalized.isNotEmpty() && currentHashesNormalized.toSet() == lines.toSet()) {
            return VerificationStatus.PKG_NOT_GIVEN_BUT_SIG_HASH_MATCH
        }

        if (lines.size == 1 && isValidSha256Hash(lines[0])) {
            if (lines[0] in currentHashesNormalized) {
                return VerificationStatus.PKG_NOT_GIVEN_BUT_SIG_HASH_MATCH
            }
            return VerificationStatus.PKG_NOT_GIVEN_AND_SIG_HASH_NOMATCH
        }

        if (lines.size == 2) {
            val combinedColonHash = (lines[0] + ":" + lines[1]).uppercase()
            if (combinedColonHash.length == 95 && combinedColonHash in currentHashesNormalized) {
                return VerificationStatus.PKG_NOT_GIVEN_BUT_SIG_HASH_MATCH
            }
        }

        if (lines.all { isValidSha256Hash(it) }) {
            return VerificationStatus.PKG_NOT_GIVEN_AND_SIG_HASH_NOMATCH
        }

        val isPackageNameMatch = lines[0] == currentPackageName
        val hashSet = currentHashesNormalized.toSet()
        val textHashSet = lines.drop(1).toSet()
        val verificationStatus = if (hashSet.isNotEmpty() && hashSet == textHashSet) {
            VerificationStatus.MATCH
        } else {
            VerificationStatus.NOMATCH
        }

        return when {
            isPackageNameMatch && verificationStatus == VerificationStatus.NOMATCH ->
                VerificationStatus.PKG_MATCH_BUT_SIG_HASH_NOMATCH
            !isPackageNameMatch && verificationStatus == VerificationStatus.MATCH ->
                VerificationStatus.PKG_NOMATCH_BUT_SIG_HASH_MATCH
            verificationStatus == VerificationStatus.NOMATCH -> VerificationStatus.NOMATCH
            verificationStatus == VerificationStatus.MATCH -> VerificationStatus.MATCH
            else -> VerificationStatus.NOMATCH
        }
    }
}
