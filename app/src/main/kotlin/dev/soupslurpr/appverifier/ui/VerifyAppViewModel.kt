package dev.soupslurpr.appverifier.ui

import android.app.Application
import android.content.ContentResolver
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri

import androidx.lifecycle.AndroidViewModel
import dev.soupslurpr.appverifier.Source
import dev.soupslurpr.appverifier.data.ApkSenderInfo
import dev.soupslurpr.appverifier.data.HashVerifier
import dev.soupslurpr.appverifier.data.Hashes
import dev.soupslurpr.appverifier.data.InternalDatabaseEntryMatch
import dev.soupslurpr.appverifier.data.InternalDatabaseInfo
import dev.soupslurpr.appverifier.data.InternalDatabaseStatus
import dev.soupslurpr.appverifier.data.KeyLineageHint
import dev.soupslurpr.appverifier.data.SourceContextHint
import dev.soupslurpr.appverifier.data.VerificationInfo
import dev.soupslurpr.appverifier.data.VerificationStatus
import dev.soupslurpr.appverifier.data.VerifyAppUiState
import dev.soupslurpr.appverifier.data.isPreservedDatabaseEntry
import dev.soupslurpr.appverifier.data.matchInternalDatabaseEntry
import dev.soupslurpr.appverifier.internalVerificationInfoDatabaseMap
import dev.soupslurpr.appverifier.internalVerificationInfoDatabasePreservedPackages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import android.util.Log
import androidx.lifecycle.ViewModelProvider
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipFile
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

data class AppHashMatch(
    val packageName: String,
    val name: String,
    val hashes: Hashes,
    val internalDatabaseInfo: InternalDatabaseInfo,
)

class VerifyAppViewModel(
    application: Application,
    private val hashVerifier: HashVerifier = HashVerifier(),
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(VerifyAppUiState())
    val uiState: StateFlow<VerifyAppUiState> = _uiState.asStateFlow()

    var onVerificationResult: ((VerificationStatus) -> Unit)? = null

    private var generationCounter = 0
    private var currentGeneration = 0

    private var stateBeforeSender: VerifyAppUiState? = null
    private val _isShowingSender = MutableStateFlow(false)
    val isShowingSender: StateFlow<Boolean> = _isShowingSender.asStateFlow()

    fun setAppVerificationInfo(
        name: String,
        packageName: String,
        hashes: Hashes,
        internalDatabaseInfo: InternalDatabaseInfo,
        extractedFromSplitBundle: Boolean = false,
    ) {
        stateBeforeSender = null
        _isShowingSender.value = false
        _uiState.update { it.copy(
            name = name,
            packageName = packageName,
            hashes = hashes,
            icon = null,
            internalDatabaseInfo = internalDatabaseInfo,
            verificationStatus = VerificationStatus.UNKNOWN,
            appNotFoundOrInvalidFormat = false,
            apkFailedToParse = false,
            unsupportedFileType = false,
            invalidHashFormat = false,
            multipleHashesWithoutPackageName = false,
            expectedHashes = emptyList(),
            extractedFromSplitBundle = extractedFromSplitBundle,
            sender = null,
        ) }
    }

    fun setAppIcon(icon: Drawable) {
        _uiState.update { it.copy(icon = icon) }
    }

    fun verifyFromText(text: String) {
        val verificationInfoText = hashVerifier.getVerificationInfoText(text)
        val lines = verificationInfoText.lines().filter { it.isNotBlank() }
        val packageName = _uiState.value.packageName

        val hashLines = if (lines.isNotEmpty() && (lines[0] == packageName || !hashVerifier.isValidSha256Hash(lines[0].trim()))) {
            lines.drop(1)
        } else {
            lines
        }

        val allHashesAreValid = hashLines.all { hashVerifier.isValidSha256Hash(it.trim()) }

        if (!allHashesAreValid) {
            _uiState.update { it.copy(
                invalidHashFormat = true,
                multipleHashesWithoutPackageName = false,
                verificationStatus = VerificationStatus.UNKNOWN,
            ) }
            onVerificationResult?.invoke(VerificationStatus.UNKNOWN)
            return
        }

        val currentHashes = _uiState.value.hashes
        val currentPackageName = _uiState.value.packageName
        val status = hashVerifier.parseTextToVerificationStatus(text, currentHashes, currentPackageName)
        _uiState.update { it.copy(
            expectedHashes = hashLines,
            invalidHashFormat = false,
            verificationStatus = status,
        ) }
        onVerificationResult?.invoke(status)
    }

    fun getVerificationInfoText(text: String): String {
        return hashVerifier.getVerificationInfoText(text)
    }

    suspend fun appsSharingSignerWith(packageName: String): List<String> = withContext(Dispatchers.IO) {
        val packageManager = getApplication<Application>().packageManager
        val targetInfo = try {
            packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        } catch (_: Exception) {
            return@withContext emptyList()
        }
        val targetHashes = getHashesFromPackageInfo(targetInfo, packageManager).hashes.toSet()
        if (targetHashes.isEmpty()) return@withContext emptyList()
        val names = mutableListOf<String>()
        packageManager.getInstalledPackages(0).forEach { pkg ->
            if (pkg.packageName == packageName) return@forEach
            val info = try {
                packageManager.getPackageInfo(pkg.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            } catch (_: Exception) {
                return@forEach
            }
            if (getHashesFromPackageInfo(info, packageManager).hashes.any { it in targetHashes }) {
                val label = info.applicationInfo?.let {
                    packageManager.getApplicationLabel(it).toString()
                } ?: pkg.packageName
                names.add(label)
            }
        }
        names.sorted()
    }

    fun getHashesFromPackageInfo(packageInfo: PackageInfo, packageManager: PackageManager): Hashes {
        val signingInfo = packageInfo.signingInfo ?: return Hashes(listOf(Source.NONE), emptyList(), false)
        val hasMultipleSigners = signingInfo.hasMultipleSigners()

        val certFactory = CertificateFactory.getInstance("X.509")

        val signatureList = if (hasMultipleSigners) {
            signingInfo.apkContentsSigners
        } else {
            signingInfo.signingCertificateHistory
        }

        val isDebug = signatureList.any { signature ->
            try {
                val cert = certFactory.generateCertificate(
                    ByteArrayInputStream(signature.toByteArray())
                ) as X509Certificate
                isAndroidDebugCertificateSubject(cert.subjectX500Principal.name)
            } catch (_: Exception) {
                false
            }
        }

        val signatures = signatureList.map { signature ->
            MessageDigest
                .getInstance("SHA-256")
                .digest(signature.toByteArray())
                .joinToString(":") {
                    "%02x".format(it)
                }
                .uppercase()
        }

        val installer = InstallerSource.detect(packageManager, packageInfo.packageName)

        return Hashes(
            listOf(Source.NONE),
            signatures,
            hasMultipleSigners,
            isDebug,
            installer.installerPackage,
            installer.source,
        )
    }

    fun isValidSha256Hash(hash: String): Boolean = hashVerifier.isValidSha256Hash(hash)

    fun findAppsByHash(lines: List<String>, packageManager: PackageManager): List<AppHashMatch> {
        val normalizedLines = lines.map { line ->
            val trimmed = line.trim()
            if (trimmed.length == 64 && hashVerifier.isValidSha256Hash(trimmed)) {
                hashVerifier.convertHexHashToColonFormat(trimmed)
            } else {
                trimmed.uppercase()
            }
        }.toSet()

        if (normalizedLines.isEmpty()) return emptyList()

        val userInstalledPackages = packageManager.getInstalledPackages(0)
            .filter { (it.applicationInfo?.flags?.and(ApplicationInfo.FLAG_SYSTEM) ?: 0) == 0 }

        return userInstalledPackages.mapNotNull { packageInfo ->
            val fullInfo = runCatching {
                packageManager.getPackageInfo(packageInfo.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            }.getOrNull() ?: return@mapNotNull null
            val hashes = getHashesFromPackageInfo(fullInfo, packageManager)
            if (normalizedLines.all { it in hashes.hashes }) {
                val applicationInfo = packageInfo.applicationInfo ?: return@mapNotNull null
                AppHashMatch(
                    packageName = packageInfo.packageName,
                    name = packageManager.getApplicationLabel(applicationInfo).toString(),
                    hashes = hashes,
                    internalDatabaseInfo = getInternalDatabaseInfoFromVerificationInfo(
                        VerificationInfo(packageInfo.packageName, hashes)
                    ),
                )
            } else {
                null
            }
        }
    }

    fun openSenderVerification(packageName: String, packageManager: PackageManager): Boolean {
        val original = _uiState.value
        stateBeforeSender = original
        if (!findAndSetAppVerificationInfoFromPackageName(packageName, packageManager)) {
            _uiState.value = original
            stateBeforeSender = null
            return false
        }
        _isShowingSender.value = true
        return true
    }

    fun closeSenderVerification() {
        stateBeforeSender?.let { _uiState.value = it }
        stateBeforeSender = null
        _isShowingSender.value = false
    }

    fun findAndSetAppVerificationInfoFromPackageName(packageName: String, packageManager: PackageManager): Boolean {
        val found = runCatching {
            packageManager.getInstalledPackages(0)
                .filter { (it.applicationInfo?.flags?.and(ApplicationInfo.FLAG_SYSTEM) ?: 0) == 0 }
                .find { it.packageName == packageName }
        }.getOrNull()

        if (found == null) {
            setAppNotFoundOrInvalidFormat(true)
            return false
        }

        return runCatching {
            val packageInfo = packageManager.getPackageInfo(found.packageName, apkInfoFlags())
            val applicationInfo = packageInfo.applicationInfo ?: ApplicationInfo()
            val hashes = getHashesFromPackageInfo(packageInfo, packageManager)

            setAppVerificationInfo(
                packageManager.getApplicationLabel(applicationInfo).toString(),
                packageInfo.packageName,
                hashes,
                getInternalDatabaseInfoFromVerificationInfo(VerificationInfo(packageName, hashes)),
            )
            runCatching { setAppIcon(packageManager.getApplicationIcon(applicationInfo)) }
            true
        }.getOrElse {
            setAppNotFoundOrInvalidFormat(true)
            false
        }
    }

    fun setAppNotFoundOrInvalidFormat(b: Boolean) {
        _uiState.update { it.copy(
            appNotFoundOrInvalidFormat = b,
            multipleHashesWithoutPackageName = false,
            apkFailedToParse = if (b) false else it.apkFailedToParse
        ) }
    }

    fun setMultipleHashesWithoutPackageName(b: Boolean) {
        _uiState.update { it.copy(
            multipleHashesWithoutPackageName = b,
            appNotFoundOrInvalidFormat = if (b) false else it.appNotFoundOrInvalidFormat,
            apkFailedToParse = false,
        ) }
    }

    fun setApkFailedToParse(b: Boolean) {
        _uiState.update { it.copy(
            apkFailedToParse = b,
            appNotFoundOrInvalidFormat = if (b) false else it.appNotFoundOrInvalidFormat,
            multipleHashesWithoutPackageName = false,
        ) }
    }

    fun getInternalDatabaseInfoFromVerificationInfo(verificationInfo: VerificationInfo): InternalDatabaseInfo {
        if (verificationInfo.packageName == getApplication<Application>().packageName) {
            return InternalDatabaseInfo(InternalDatabaseStatus.NOT_FOUND, listOf(Source.NONE))
        }

        val entry = internalVerificationInfoDatabaseMap[verificationInfo.packageName]
            ?: return InternalDatabaseInfo(InternalDatabaseStatus.NOT_FOUND, listOf(Source.NONE))

        val preservedEntry = isPreservedDatabaseEntry(
            verificationInfo.packageName,
            internalVerificationInfoDatabasePreservedPackages,
        )

        val matchResult = matchInternalDatabaseEntry(entry.hashesList, verificationInfo.hashes)
        val domainSourceValues = listOf(Source.VERIFIED_DOMAIN, Source.VERIFIED_DOMAIN_HTTPS, Source.VERIFIED_DOMAIN_DNS)
        val knownHashSources = entry.hashesList
            .flatMap { it.sources }
            .filter { it !in domainSourceValues }
            .distinct()
        val allDomainSources = entry.hashesList
            .flatMap { it.sources }
            .filter { it in domainSourceValues }
            .distinct()
        val detectedSources = InstallerSource.databaseSourcesFor(verificationInfo.hashes.installerSource)
        fun sourceHintFor(recorded: List<Source>, matched: Boolean): SourceContextHint =
            if (detectedSources.isNotEmpty() && detectedSources.none { it in recorded }) {
                if (matched) SourceContextHint.MATCH_OTHER_SOURCE
                else SourceContextHint.MISMATCH_OTHER_SOURCE
            } else {
                SourceContextHint.NONE
            }

        return when (matchResult.match) {
            InternalDatabaseEntryMatch.MATCH -> {
                val matchedHashes = matchResult.matchedHashes
                val hashSources = matchedHashes?.sources.orEmpty().filter { it !in domainSourceValues }
                val domainSources = matchedHashes?.sources.orEmpty().filter { it in domainSourceValues }
                InternalDatabaseInfo(
                    InternalDatabaseStatus.MATCH,
                    hashSources,
                    domainSources,
                    hashSources,
                    issues = matchedHashes?.issues.orEmpty(),
                    sourceHint = sourceHintFor(hashSources, true),
                    preservedEntry = preservedEntry,
                )
            }
            InternalDatabaseEntryMatch.KEY_OLDER -> {
                val matchedHashes = matchResult.matchedHashes
                val hashSources = matchedHashes?.sources.orEmpty().filter { it !in domainSourceValues }
                val domainSources = matchedHashes?.sources.orEmpty().filter { it in domainSourceValues }
                InternalDatabaseInfo(
                    InternalDatabaseStatus.MATCH,
                    hashSources,
                    domainSources,
                    knownHashSources,
                    keyLineageHint = KeyLineageHint.OLDER_KEY,
                    issues = matchedHashes?.issues.orEmpty(),
                    sourceHint = sourceHintFor(hashSources, true),
                    preservedEntry = preservedEntry,
                )
            }
            InternalDatabaseEntryMatch.KEY_NEWER -> {
                val matchedHashes = matchResult.matchedHashes
                val hashSources = matchedHashes?.sources.orEmpty().filter { it !in domainSourceValues }
                val domainSources = matchedHashes?.sources.orEmpty().filter { it in domainSourceValues }
                InternalDatabaseInfo(
                    InternalDatabaseStatus.NOMATCH,
                    hashSources,
                    domainSources,
                    knownHashSources,
                    keyLineageHint = KeyLineageHint.NEWER_KEY,
                    issues = matchedHashes?.issues.orEmpty(),
                    sourceHint = sourceHintFor(knownHashSources, false),
                )
            }
            InternalDatabaseEntryMatch.NOMATCH ->
                InternalDatabaseInfo(
                    InternalDatabaseStatus.NOMATCH,
                    listOf(Source.NONE),
                    allDomainSources,
                    knownHashSources,
                    issues = entry.hashesList.flatMap { it.issues }.distinct(),
                    sourceHint = sourceHintFor(knownHashSources, false),
                )
        }
    }

    private fun copyBounded(input: InputStream, output: java.io.OutputStream, maxBytes: Long = 4L * 1024 * 1024 * 1024) {
        val buffer = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = input.read(buffer)
            if (n == -1) break
            total += n
            if (total > maxBytes) {
                throw java.io.IOException("Input stream exceeded maximum size of $maxBytes bytes")
            }
            output.write(buffer, 0, n)
        }
    }

    private fun senderInfo(packageManager: PackageManager, packageName: String?): ApkSenderInfo? {
        if (packageName.isNullOrBlank()) return null
        return try {
            val info = packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val appInfo = info.applicationInfo ?: ApplicationInfo()
            val hashes = getHashesFromPackageInfo(info, packageManager)
            ApkSenderInfo(
                packageName = packageName,
                name = packageManager.getApplicationLabel(appInfo).toString(),
                internalDatabaseInfo = getInternalDatabaseInfoFromVerificationInfo(
                    VerificationInfo(packageName, hashes)
                ),
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun setApkVerificationInfoAndInternalDatabaseStatusFromUri(
        contentResolver: ContentResolver,
        uri: Uri,
        packageManager: PackageManager,
        senderPackage: String? = null,
    ) = withContext(Dispatchers.IO) {
        val generation = ++generationCounter
        currentGeneration = generation

        _uiState.value = VerifyAppUiState()
        stateBeforeSender = null
        _isShowingSender.value = false

        var baseApkFile: File? = null
        var extractedFromSplitBundle = false

        try {
            val inputStream = contentResolver.openInputStream(uri)
            if (inputStream == null) {
                Log.e("VerifyAppViewModel", "openInputStream returned null for URI: $uri")
                setApkFailedToParse(true)
                return@withContext
            }

            val supportedExtensions = setOf("apk", "apks", "apkm", "xapk", "zip")
            val fileName = contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
            if (fileName == null) {
                inputStream.close()
                _uiState.update { it.copy(unsupportedFileType = true) }
                return@withContext
            }
            val fileExtension = fileName.substringAfterLast('.', "").lowercase()
            if (fileExtension !in supportedExtensions) {
                inputStream.close()
                _uiState.update { it.copy(unsupportedFileType = true) }
                return@withContext
            }

            val tempFile = File.createTempFile("temp", null, getApplication<Application>().cacheDir)

            try {
                inputStream.use { fileIn ->
                    tempFile.outputStream().use { fileOut ->
                        copyBounded(fileIn, fileOut)
                    }
                }

                if (generation != currentGeneration) return@withContext

                try {
                    ZipFile(tempFile).use { zip ->
                        val apkEntries = zip.entries().asSequence()
                            .filter { !it.isDirectory && !it.name.contains('/') && it.name.endsWith(".apk", ignoreCase = true) }
                            .toList()

                        if (apkEntries.isNotEmpty()) {
                            val selectedEntry = apkEntries.firstOrNull { it.name.equals("base.apk", ignoreCase = true) }
                                ?: apkEntries.firstOrNull { it.name.contains("base", ignoreCase = true) }
                                ?: apkEntries.firstOrNull { it.name.contains("main", ignoreCase = true) || it.name.contains("master", ignoreCase = true) }
                                ?: apkEntries.maxByOrNull { it.size }
                                ?: apkEntries.sortedBy { it.name }.first()

                            baseApkFile = File.createTempFile("base", ".apk", getApplication<Application>().cacheDir)
                            zip.getInputStream(selectedEntry).use { input ->
                                baseApkFile!!.outputStream().use { output ->
                                    copyBounded(input, output)
                                }
                            }
                            extractedFromSplitBundle = true
                        }
                    }
                } catch (_: Exception) {
                }

                if (generation != currentGeneration) return@withContext

                val apkPath = baseApkFile?.path ?: tempFile.path

                // Android 9 only collects an archive's certificates when GET_SIGNATURES
                // is set; without it signingInfo comes back null there.
                val packageInfo = packageManager.getPackageArchiveInfo(apkPath, apkInfoFlags())
                val applicationInfo = packageInfo?.applicationInfo ?: ApplicationInfo()

                if (packageInfo == null) {
                    setApkFailedToParse(true)
                    return@withContext
                }

                applicationInfo.sourceDir = apkPath
                applicationInfo.publicSourceDir = apkPath

                val packageName = packageInfo.packageName

                val hashes = getHashesFromPackageInfo(packageInfo, packageManager)

                if (generation != currentGeneration) return@withContext

                setAppVerificationInfo(
                    packageManager.getApplicationLabel(applicationInfo).toString(),
                    packageName,
                    hashes,
                    getInternalDatabaseInfoFromVerificationInfo(VerificationInfo(packageName, hashes)),
                    extractedFromSplitBundle,
                )
                setAppIcon(packageManager.getApplicationIcon(applicationInfo))
                if (generation == currentGeneration) {
                    val info = senderInfo(packageManager, senderPackage)
                    _uiState.update { it.copy(sender = info) }
                }
            } finally {
                if (!tempFile.delete()) {
                    Log.e("VerifyAppViewModel", "Failed to delete temporary file")
                }
                baseApkFile?.let {
                    if (!it.delete()) {
                        Log.e("VerifyAppViewModel", "Failed to delete temporary base APK")
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("VerifyAppViewModel", "Failed to process APK file", e)
            setApkFailedToParse(true)
        }
    }

    fun clearUiState() {
        stateBeforeSender = null
        _isShowingSender.value = false
        _uiState.value = VerifyAppUiState()
    }

    class VerifyAppViewModelFactory(private val application: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(VerifyAppViewModel::class.java)) {
                return VerifyAppViewModel(application) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}

/**
 * [subject] in RFC 2253 form, as X500Principal.getName() returns it. Build tools
 * and keytool use different orderings for the standard debug subject. The third
 * form is the debug keystore used by this project's CI builds. An exact match
 * avoids flagging an unrelated certificate whose subject merely contains the
 * same text.
 */
internal fun isAndroidDebugCertificateSubject(subject: String): Boolean =
    subject == "C=US,O=Android,CN=Android Debug" ||
        subject == "CN=Android Debug,O=Android,C=US" ||
        subject == "CN=Android Debug,OU=Debug,O=AppVerifier,L=Unknown,ST=Unknown,C=US"

internal fun appsSharingSignerFromCache(
    packageName: String,
    hashesByPackage: Map<String, Hashes>,
    namesByPackage: Map<String, String>,
): List<String> {
    val targetHashes = hashesByPackage[packageName]?.hashes?.toSet() ?: return emptyList()
    if (targetHashes.isEmpty()) return emptyList()
    return hashesByPackage
        .filter { (pkg, hashes) -> pkg != packageName && hashes.hashes.any { it in targetHashes } }
        .mapNotNull { (pkg, _) -> namesByPackage[pkg] }
        .sorted()
}

@Suppress("DEPRECATION")
internal fun apkInfoFlags(): Int =
    PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
