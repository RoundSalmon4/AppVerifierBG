package dev.soupslurpr.appverifier.ui

import android.app.ActivityOptions
import android.content.ClipData
import android.content.Intent
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily

import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat.startActivity
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import dev.soupslurpr.appverifier.R
import dev.soupslurpr.appverifier.Source
import dev.soupslurpr.appverifier.data.ApkSenderInfo
import dev.soupslurpr.appverifier.data.DatabaseStatusDisplayMode
import dev.soupslurpr.appverifier.data.databaseIssueUrl
import dev.soupslurpr.appverifier.data.Hashes
import dev.soupslurpr.appverifier.data.InternalDatabaseInfo
import dev.soupslurpr.appverifier.data.InternalDatabaseStatus
import dev.soupslurpr.appverifier.data.KeyLineageHint
import dev.soupslurpr.appverifier.data.SourceContextHint
import dev.soupslurpr.appverifier.data.SimpleInternalDatabaseStatus
import dev.soupslurpr.appverifier.data.SimpleVerificationStatus
import dev.soupslurpr.appverifier.data.UserDatabaseEntry
import dev.soupslurpr.appverifier.data.VerificationStatus
import dev.soupslurpr.appverifier.ui.theme.InfoTeal
import dev.soupslurpr.appverifier.ui.theme.UserDbPurple
import dev.soupslurpr.appverifier.ui.theme.WarningOrange

@Composable
fun VerifyAppScreen(
    icon: Drawable?,
    name: String,
    packageName: String,
    hashes: Hashes,
    verificationStatus: VerificationStatus,
    appNotFound: Boolean,
    invalidHashFormat: Boolean,
    multipleHashesWithoutPackageName: Boolean,
    expectedHashes: List<String>,
    onVerifyFromClipboard: (String) -> Unit,
    onLaunchedEffectHashEmpty: () -> Unit,
    internalDatabaseInfo: InternalDatabaseInfo,
    apkFailedToParse: Boolean,
    showHasMultipleSigners: Boolean,
    showUnknownInstallSource: Boolean,
    showClipboardEmptyMessage: () -> Unit,
    databaseStatusDisplayMode: DatabaseStatusDisplayMode = DatabaseStatusDisplayMode.BOTH,
    userDbEntry: UserDatabaseEntry? = null,
    userDbMatch: Boolean = false,
    onAddToUserDatabase: () -> Unit = {},
    sharedTextHashMatch: Boolean? = null,
    onDone: () -> Unit = {},
    extractedFromSplitBundle: Boolean = false,
    unsupportedFileType: Boolean = false,
    showSharedSigners: Boolean = false,
    sharedSignerApps: List<String> = emptyList(),
    sender: ApkSenderInfo? = null,
    onOpenSender: (String) -> Unit = {},
    onClipboardAccessDenied: () -> Unit = {},
    isShowingSender: Boolean = false,
    onExitSender: () -> Unit = {},
) {
    BackHandler(enabled = isShowingSender) { onExitSender() }

    val context = LocalContext.current
    val isSelfVerification = packageName == context.packageName

    val clipboardManager = LocalClipboardManager.current

    val verticalScroll = rememberScrollState()

    // A key-lineage nuance (older or newer keys versus a recorded entry) does
    // not change the MATCH/NOMATCH verdict, but it is worth tinting orange and
    // explaining in the info dialog.
    val internalDbStatusColor =
        if (hashes.isDebug || internalDatabaseInfo.keyLineageHint != KeyLineageHint.NONE) {
            WarningOrange
        } else {
            internalDatabaseInfo.internalDatabaseStatus.simpleInternalDatabaseStatus.color
        }

    var showMoreInfoAboutVerificationStatusDialog by rememberSaveable { mutableStateOf(false) }

    var showMoreInfoAboutHashStatusDialog by rememberSaveable { mutableStateOf(false) }

    var showMoreInfoAboutDomainStatusDialog by rememberSaveable { mutableStateOf(false) }

    var showMoreInfoAboutUserDatabaseStatusDialog by rememberSaveable { mutableStateOf(false) }

    var showMoreInfoAboutDebugDialog by rememberSaveable { mutableStateOf(false) }

    var showSharedSignerDialog by rememberSaveable { mutableStateOf(false) }

    var showHashComparison by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (hashes.hashes.isEmpty() && !apkFailedToParse && !unsupportedFileType) {
            onLaunchedEffectHashEmpty()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp)
            .verticalScroll(verticalScroll),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (unsupportedFileType) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("UNSUPPORTED FILE TYPE", style = typography.titleMedium)
                    Text(stringResource(R.string.unsupported_file_type_message))
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = onDone, modifier = Modifier.align(Alignment.End)) {
                        Text("Done")
                    }
                }
            }
        } else if (apkFailedToParse) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer
                ),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("APK FAILED TO PARSE", style = typography.titleMedium)
                    Text("Make sure you provided a valid apk file.")
                }
            }
        } else if (appNotFound) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("APP NOT INSTALLED OR INVALID FORMAT", style = typography.titleMedium)
                    Text(
                        "The package name doesn't seem to correspond to any installed user app." +
                                "\nPlease note system apps are not included in the search."
                    )
                    Text(
                        "Also please make sure the provided text is in the correct format, like one " +
                                "of the following:\n\ncom.example" +
                                ".app\n96:C0:2C:55:75:5C:17:1C:68:13:70:29:3B:37:11:2B:4A:5D:F7:B9:82:C2:C5:58:05:4C:45:51:AD:F5:50:DC" +
                                "\n\nOr just a SHA-256 hash on its own."
                    )
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = onDone, modifier = Modifier.align(Alignment.End)) {
                        Text("Done")
                    }
                }
            }
        } else if (multipleHashesWithoutPackageName) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("MULTIPLE HASHES WITHOUT A PACKAGE NAME", style = typography.titleMedium)
                    Text(
                        "Hashes without package names can only be verified one hash at a time, " +
                                "share or paste a single hash and try again."
                    )
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = onDone, modifier = Modifier.align(Alignment.End)) {
                        Text("Done")
                    }
                }
            }
        } else if (invalidHashFormat) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("INVALID HASH FORMAT", style = typography.titleMedium)
                    Text(
                        "The provided verification info does not contain a valid SHA-256 hash. " +
                                "A valid hash is 64 hexadecimal characters or 95 characters in " +
                                "XX:XX:XX:... format."
                    )
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = onDone, modifier = Modifier.align(Alignment.End)) {
                        Text("Done")
                    }
                }
            }
        } else {
            val showInternal = databaseStatusDisplayMode != DatabaseStatusDisplayMode.USER_ONLY
            val showUser = databaseStatusDisplayMode != DatabaseStatusDisplayMode.INTERNAL_ONLY

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (showInternal || showUser || hashes.isDebug || (showHasMultipleSigners && hashes.hasMultipleSigners) || sharedSignerApps.isNotEmpty()) {
                        Text("Status:", style = typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.Start,
                        ) {
                        if (showInternal) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                SuggestionChip(
                                    onClick = {
                                        if (hashes.isDebug) {
                                            showMoreInfoAboutDebugDialog = true
                                        } else {
                                            showMoreInfoAboutHashStatusDialog = true
                                        }
                                    },
                                    icon = if (hashes.isDebug) {
                                        {
                                            Icon(
                                                Icons.Filled.Warning,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    label = {
                                        Text(
                                            if (hashes.isDebug) {
                                                "DEBUG"
                                            } else {
                                                "Hash: ${internalDatabaseInfo.internalDatabaseStatus.name.replace('_', ' ').replace("NOMATCH", "NO MATCH")}"
                                            }
                                        )
                                    },
                                    colors = SuggestionChipDefaults.suggestionChipColors(
                                        containerColor = internalDbStatusColor.copy(alpha = 0.12f),
                                        labelColor = internalDbStatusColor,
                                        iconContentColor = internalDbStatusColor,
                                    ),
                                )
                                if (internalDatabaseInfo.domainSources.isNotEmpty()) {
                                    Spacer(Modifier.width(8.dp))
                                    val domainStatusText = internalDatabaseInfo.internalDatabaseStatus.name.replace('_', ' ').replace("NOMATCH", "NO MATCH")
                                    SuggestionChip(
                                        onClick = { showMoreInfoAboutDomainStatusDialog = true },
                                        label = { Text("Domain: $domainStatusText") },
                                        colors = SuggestionChipDefaults.suggestionChipColors(
                                            containerColor = internalDbStatusColor.copy(alpha = 0.12f),
                                            labelColor = internalDbStatusColor,
                                            iconContentColor = internalDbStatusColor,
                                        ),
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                        if (showUser) {
                            val userStatusText = if (userDbEntry != null) {
                                if (userDbMatch) "MATCH" else "NO MATCH"
                            } else {
                                "NOT FOUND"
                            }
                            val userStatusColor = if (userDbEntry != null) {
                                if (userDbMatch) SimpleInternalDatabaseStatus.SUCCESS.color else SimpleInternalDatabaseStatus.FAILURE.color
                            } else {
                                SimpleInternalDatabaseStatus.NOT_FOUND.color
                            }
                            SuggestionChip(
                                onClick = { showMoreInfoAboutUserDatabaseStatusDialog = true },
                                label = { Text("User: $userStatusText") },
                                colors = SuggestionChipDefaults.suggestionChipColors(
                                    containerColor = userStatusColor.copy(alpha = 0.12f),
                                    labelColor = userStatusColor,
                                    iconContentColor = userStatusColor,
                                ),
                            )
                            Spacer(Modifier.height(4.dp))
                        }
                        if (sender != null) {
                            Spacer(Modifier.height(4.dp))
                            val senderColor = sender.internalDatabaseInfo.internalDatabaseStatus.simpleInternalDatabaseStatus.color
                            SuggestionChip(
                                onClick = { onOpenSender(sender.packageName) },
                                label = { Text("Shared by: ${sender.name}") },
                                colors = SuggestionChipDefaults.suggestionChipColors(
                                    containerColor = senderColor.copy(alpha = 0.12f),
                                    labelColor = senderColor,
                                    iconContentColor = senderColor,
                                ),
                            )
                        }
                        if (showHasMultipleSigners && hashes.hasMultipleSigners) {
                            Spacer(Modifier.height(4.dp))
                            SuggestionChip(
                                onClick = { },
                                icon = {
                                    Icon(
                                        Icons.Filled.Info,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                label = { Text("MULTI-SIGNER") },
                                colors = SuggestionChipDefaults.suggestionChipColors(
                                    containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    labelColor = MaterialTheme.colorScheme.primary,
                                    iconContentColor = MaterialTheme.colorScheme.primary,
                                ),
                            )
                        }
                        if (showSharedSigners && sharedSignerApps.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            SuggestionChip(
                                onClick = { showSharedSignerDialog = true },
                                label = { Text("SHARED SIGNER (${sharedSignerApps.size})") },
                                colors = SuggestionChipDefaults.suggestionChipColors(
                                    containerColor = InfoTeal.copy(alpha = 0.12f),
                                    labelColor = InfoTeal,
                                    iconContentColor = InfoTeal,
                                ),
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        }
                    }

                    if (icon != null) {
                        Image(
                            rememberDrawablePainter(drawable = icon),
                            null,
                            Modifier.size(80.dp),
                        )
                    }
                    Text(name, style = typography.titleLarge)
                    Text(packageName, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (extractedFromSplitBundle) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.split_bundle_notice),
                            style = typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (expectedHashes.isNotEmpty() && (verificationStatus.simpleVerificationStatus == SimpleVerificationStatus.FAILURE || verificationStatus.simpleVerificationStatus == SimpleVerificationStatus.WARNING)) {
                        Spacer(Modifier.height(8.dp))
                        SuggestionChip(
                            onClick = { showHashComparison = !showHashComparison },
                            label = { Text(if (showHashComparison) "Hide hash comparison" else "Show hash comparison") },
                            modifier = Modifier.align(Alignment.CenterHorizontally),
                            colors = SuggestionChipDefaults.suggestionChipColors(
                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                labelColor = MaterialTheme.colorScheme.primary,
                            ),
                        )
                        if (showHashComparison) {
                            Text("Expected:", style = typography.titleMedium)
                            Text(
                                text = expectedHashes.joinToString("\n"),
                                fontFamily = FontFamily.Monospace,
                                style = typography.bodySmall,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text("Found:", style = typography.titleMedium)
                            Text(
                                text = hashes.hashes.joinToString("\n"),
                                fontFamily = FontFamily.Monospace,
                                style = typography.bodySmall,
                            )
                        }
                    } else {
                        Text(
                            text = hashes.hashes.joinToString("\n"),
                            fontFamily = FontFamily.Monospace,
                            style = typography.bodySmall,
                        )
                    }
                    Spacer(Modifier.height(16.dp))

                    val displayVerificationStatus = if (isSelfVerification) {
                        "SKIPPED"
                    } else if (sharedTextHashMatch != null) {
                        if (sharedTextHashMatch) "MATCH" else "NO MATCH"
                    } else if (verificationStatus == VerificationStatus.UNKNOWN) {
                        "NONE"
                    } else {
                        verificationStatus.simpleVerificationStatus.name
                    }
                    val displayVerificationColor = if (isSelfVerification) {
                        Color.Gray
                    } else if (sharedTextHashMatch != null) {
                        if (sharedTextHashMatch) WarningOrange else SimpleVerificationStatus.FAILURE.color
                    } else {
                        verificationStatus.simpleVerificationStatus.color
                    }
                    Text("Verification info:", style = typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    SuggestionChip(
                        onClick = { showMoreInfoAboutVerificationStatusDialog = true },
                        label = { Text(displayVerificationStatus) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = displayVerificationColor.copy(alpha = 0.12f),
                            labelColor = displayVerificationColor,
                            iconContentColor = displayVerificationColor,
                        ),
                        icon = {
                            Icon(
                                Icons.Filled.Info,
                                "More info about verification status",
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                }
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                ),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val verificationData = "$packageName\n${hashes.hashes.joinToString("\n")}"
                                val sendIntent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, verificationData)
                                    type = "text/plain"
                                }
                                startActivity(context, Intent.createChooser(sendIntent, null), ActivityOptions.makeBasic().toBundle())
                            }
                            .padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.Share,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text("Share Verification Info", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Send this app's verification data to another app",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val verificationData = "$packageName\n${hashes.hashes.joinToString("\n")}"
                                val clip: ClipData = ClipData.newPlainText("text/plain", verificationData)
                                clipboardManager.setClip(ClipEntry(clip))
                            }
                            .padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text("Copy Verification Info", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Copy this app's verification data to the clipboard",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                try {
                                    if (clipboardManager.hasText()) {
                                        val clip = clipboardManager.getText()
                                        if (clip != null) {
                                            onVerifyFromClipboard(clip.text)
                                        } else {
                                            showClipboardEmptyMessage()
                                        }
                                    } else {
                                        showClipboardEmptyMessage()
                                    }
                                } catch (_: SecurityException) {
                                    onClipboardAccessDenied()
                                }
                            }
                            .padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Filled.ContentPaste,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text(stringResource(R.string.compare_clipboard_title), style = MaterialTheme.typography.titleMedium)
                            Text(
                                stringResource(R.string.compare_clipboard_description),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    if (databaseStatusDisplayMode != DatabaseStatusDisplayMode.INTERNAL_ONLY) {
                        HorizontalDivider()

                        val alreadyInUserDb = userDbEntry != null && userDbMatch
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !alreadyInUserDb) { onAddToUserDatabase() }
                                .padding(20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Filled.PersonAdd,
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                                tint = if (alreadyInUserDb) {
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                            Spacer(Modifier.width(16.dp))
                            Column {
                                Text(
                                    "Add to user database",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (alreadyInUserDb) {
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                                Text(
                                    if (alreadyInUserDb) {
                                        "Already saved with these hashes"
                                    } else {
                                        "Save this app's hashes to your personal database"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.padding(WindowInsets.navigationBars.asPaddingValues()))
    }

    val uriHandler = LocalUriHandler.current

    if (showMoreInfoAboutHashStatusDialog) {
        val hashInfoText = when (internalDatabaseInfo.internalDatabaseStatus) {
            InternalDatabaseStatus.MATCH -> if (internalDatabaseInfo.keyLineageHint == KeyLineageHint.OLDER_KEY) {
                "This app matches an entry in the internal database, but the entry also records newer signing keys this install does not have. The install is likely an older version, so try updating the app."
            } else {
                "This app's signing certificate hash matches an entry in the internal database. You don't need to verify normally."
            }
            InternalDatabaseStatus.NOMATCH -> if (internalDatabaseInfo.keyLineageHint == KeyLineageHint.NEWER_KEY) {
                "Found in the database, but the install's signing certificate history also has keys the database does not record. The app may have rotated to a newer signing key, or the database entry may be out of date. Verify the app another way."
            } else {
                "Found in the database, but the hash does not match. The app may be tampered with or has a new signing key."
            }
            InternalDatabaseStatus.NOT_FOUND -> "This app was not found in the internal database. This isn't anything to worry about, but please verify the app normally."
        }
        val detectedInstallSource = when {
            hashes.installerSource.isNotEmpty() -> hashes.installerSource
            hashes.installerPackage.isNotEmpty() -> hashes.installerPackage
            showUnknownInstallSource -> "Unknown (Android did not report an installer)"
            else -> null
        }
        AlertDialog(
            onDismissRequest = { showMoreInfoAboutHashStatusDialog = false },
            confirmButton = {
                TextButton(
                    { showMoreInfoAboutHashStatusDialog = false }
                ) {
                    Text(stringResource(id = android.R.string.ok))
                }
            },
            title = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        internalDatabaseInfo.internalDatabaseStatus.name.replace('_', ' ').replace("NOMATCH", "NO MATCH"),
                        style = typography.headlineSmall,
                        color = internalDbStatusColor,
                    )
                }
            },
            text = {
                Column {
                    Text(hashInfoText)
                    if (detectedInstallSource != null) {
                        Text(
                            "\nDetected install source: $detectedInstallSource",
                            style = typography.bodyMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    if (internalDatabaseInfo.internalDatabaseStatus == InternalDatabaseStatus.MATCH && internalDatabaseInfo.hashSources.isNotEmpty()) {
                        Text("\nThe matched hash entry for this app is from the following sources:\n")
                        Text(
                            text = internalDatabaseInfo.hashSources.joinToString("\n") { it.displayName },
                            style = typography.bodyMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        if (internalDatabaseInfo.keyLineageHint == KeyLineageHint.OLDER_KEY) {
                            Text(
                                "\nThis install's signing history contains only part of the keys recorded for this entry. The app is likely an older version, so try updating it."
                            )
                        } else {
                            Text(
                                "\nThis information can be useful if you distrust a specific source and want to make" +
                                        " sure the app isn't from them."
                            )
                        }
                        if (internalDatabaseInfo.sourceHint == SourceContextHint.MATCH_OTHER_SOURCE) {
                            Text(
                                "\nAndroid reports an install source that is not listed for this database entry. Check where you got the app before trusting this match."
                            )
                        }
                    } else if (internalDatabaseInfo.internalDatabaseStatus == InternalDatabaseStatus.NOMATCH && internalDatabaseInfo.knownHashSources.isNotEmpty()) {
                        Text("\nKnown internal database sources for this package (no matching hash):\n")
                        Text(
                            text = internalDatabaseInfo.knownHashSources.joinToString("\n") { it.displayName },
                            style = typography.bodyMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        if (internalDatabaseInfo.keyLineageHint == KeyLineageHint.NEWER_KEY) {
                            Text(
                                "\nThe recorded keys are still in the install's signing history, but the install also has keys the database does not. The app may have rotated its key, or the database entry may be out of date."
                            )
                        } else {
                            Text(
                                "\nThe installed app's signing certificate did not match any of these source entries. It may be from a different source, a new signing key, or tampered with."
                            )
                        }
                        if (internalDatabaseInfo.sourceHint == SourceContextHint.MISMATCH_OTHER_SOURCE) {
                            Text(
                                "\nNone of the recorded entries list the source Android reports for this install. The mismatch may be due to a different signing key used for that source, so verify the app another way."
                            )
                        }
                    }
                    if (internalDatabaseInfo.issues.isNotEmpty()) {
                        Text("\nUpstream submission issue:\n")
                        internalDatabaseInfo.issues.forEach { issue ->
                            val url = databaseIssueUrl(issue)
                            if (url != null) {
                                Text(
                                    text = issue,
                                    style = typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.clickable { uriHandler.openUri(url) },
                                )
                            } else {
                                Text(issue)
                            }
                        }
                    }
                }
            }
        )
    }

    if (showMoreInfoAboutDomainStatusDialog) {
        val domainSegments = packageName.split(".")
        val domain = if (domainSegments.size >= 2) {
            "${domainSegments[1]}.${domainSegments[0]}"
        } else {
            null
        }
        val domainMethods = buildList {
            if (Source.VERIFIED_DOMAIN_HTTPS in internalDatabaseInfo.domainSources) add("HTTPS (assetlinks.json)")
            if (Source.VERIFIED_DOMAIN_DNS in internalDatabaseInfo.domainSources) add("DNS (TXT record)")
            if (isEmpty() && Source.VERIFIED_DOMAIN in internalDatabaseInfo.domainSources) add("Domain")
        }
        val methodPhrase = when {
            Source.VERIFIED_DOMAIN_HTTPS in internalDatabaseInfo.domainSources &&
                Source.VERIFIED_DOMAIN_DNS in internalDatabaseInfo.domainSources ->
                "domain-verified records (HTTPS assetlinks.json and DNS TXT)"
            Source.VERIFIED_DOMAIN_DNS in internalDatabaseInfo.domainSources ->
                "a domain-verified DNS TXT record"
            else -> "a domain-verified assetlinks.json record"
        }
        val domainInfoText = when (internalDatabaseInfo.internalDatabaseStatus) {
            InternalDatabaseStatus.MATCH -> if (internalDatabaseInfo.keyLineageHint == KeyLineageHint.OLDER_KEY) {
                "This app's package name is listed in $methodPhrase, and its signing certificate history contains only part of the recorded keys. The app is likely an older version, so try updating it."
            } else {
                "This app's package name is listed in $methodPhrase, and its signing certificate hash matches a known entry in the database. You don't need to verify normally."
            }
            InternalDatabaseStatus.NOMATCH -> if (internalDatabaseInfo.keyLineageHint == KeyLineageHint.NEWER_KEY) {
                "This app's package name is listed in $methodPhrase, but the install's signing certificate history also has keys the database does not record. The app may have rotated to a newer signing key, or the database entry may be out of date. Verify the app another way."
            } else {
                "This app's package name is listed in $methodPhrase, but the signing certificate hash does not match. The app may be tampered with or has a new signing key."
            }
            InternalDatabaseStatus.NOT_FOUND -> "This app was not found in the internal database. This isn't anything to worry about, but please verify the app normally."
        }
        AlertDialog(
            onDismissRequest = { showMoreInfoAboutDomainStatusDialog = false },
            confirmButton = {
                TextButton(
                    { showMoreInfoAboutDomainStatusDialog = false }
                ) {
                    Text(stringResource(id = android.R.string.ok))
                }
            },
            title = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        internalDatabaseInfo.internalDatabaseStatus.name.replace('_', ' ').replace("NOMATCH", "NO MATCH"),
                        style = typography.headlineSmall,
                        color = internalDbStatusColor,
                    )
                }
            },
            text = {
                Column {
                    Text(domainInfoText)
                    if (internalDatabaseInfo.domainSources.isNotEmpty() && domain != null) {
                        Text("\nDomain associated with this package:\n")
                        Text(
                            text = domain,
                            style = typography.bodyMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        if (domainMethods.isNotEmpty()) {
                            Text("\nVerification method${if (domainMethods.size > 1) "s" else ""}:\n")
                            Text(
                                text = domainMethods.joinToString("\n"),
                                style = typography.bodyMedium,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }
            }
        )
    }

    if (showMoreInfoAboutUserDatabaseStatusDialog) {
        val userDialogTitle = if (userDbEntry != null) {
            if (userDbMatch) "MATCH" else "NO MATCH"
        } else {
            "NOT FOUND"
        }
        val userDialogColor = if (userDbEntry != null) {
            if (userDbMatch) UserDbPurple else SimpleVerificationStatus.FAILURE.color
        } else {
            Color.Gray
        }
        AlertDialog(
            onDismissRequest = { showMoreInfoAboutUserDatabaseStatusDialog = false },
            confirmButton = {
                TextButton(
                    { showMoreInfoAboutUserDatabaseStatusDialog = false }
                ) {
                    Text(stringResource(id = android.R.string.ok))
                }
            },
            title = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        userDialogTitle,
                        style = typography.headlineSmall,
                        color = userDialogColor,
                    )
                }
            },
            text = {
                Column {
                    Text("Package Name: ${userDbEntry?.packageName ?: packageName}")
                    if (userDbEntry != null) {
                        Text("\nStored hashes:")
                        Text(
                            text = userDbEntry.hashes.joinToString("\n"),
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                    if (userDbEntry == null) {
                        Text("\nThis app has no entry in the user database.")
                    } else if (userDbMatch) {
                        Text("\nThe current app hashes match the user database entry.")
                    } else {
                        Text("\nThe current app hashes do NOT match the user database entry.")
                    }
                }
            }
        )
    }

    if (showSharedSignerDialog) {
        AlertDialog(
            onDismissRequest = { showSharedSignerDialog = false },
            confirmButton = {
                TextButton(
                    { showSharedSignerDialog = false }
                ) {
                    Text(stringResource(id = android.R.string.ok))
                }
            },
            title = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "SHARED SIGNER",
                        style = typography.headlineSmall,
                        color = InfoTeal,
                    )
                }
            },
            text = {
                Column {
                    Text("These installed apps share at least one signing certificate with this app. A shared signer only identifies who signed the apps, not whether they are authentic.")
                    Text("\nOther apps with this signer:\n")
                    Text(
                        text = sharedSignerApps.joinToString("\n"),
                        style = typography.bodyMedium,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
        )
    }

    if (showMoreInfoAboutVerificationStatusDialog) {
        val dialogTitle = if (isSelfVerification) {
            "SKIPPED"
        } else if (sharedTextHashMatch != null) {
            if (sharedTextHashMatch) "MATCH" else "NO MATCH"
        } else {
            if (verificationStatus == VerificationStatus.UNKNOWN) "NONE" else verificationStatus.name.replace('_', ' ').replace("NOMATCH", "NO MATCH")
        }
        val dialogColor = if (isSelfVerification) {
            Color.Gray
        } else if (sharedTextHashMatch != null) {
            if (sharedTextHashMatch) WarningOrange else SimpleVerificationStatus.FAILURE.color
        } else {
            verificationStatus.simpleVerificationStatus.color
        }
        val dialogInfo = if (isSelfVerification) {
            "Self-verification skipped: you cannot verify this app using itself."
        } else if (sharedTextHashMatch != null) {
            if (sharedTextHashMatch) {
                "The app's hashes match the shared text's expected values."
            } else {
                "The app's hashes do NOT match the shared text's expected values."
            }
        } else {
            verificationStatus.info
        }
        AlertDialog(
            onDismissRequest = { showMoreInfoAboutVerificationStatusDialog = false },
            confirmButton = {
                TextButton(
                    { showMoreInfoAboutVerificationStatusDialog = false }
                ) {
                    Text(stringResource(id = android.R.string.ok))
                }
            },
            title = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        dialogTitle,
                        style = typography.headlineSmall,
                        color = dialogColor,
                    )
                }
            },
            text = {
                Column {
                    Text(dialogInfo)
                }
            }
        )
    }

    if (showMoreInfoAboutDebugDialog) {
        AlertDialog(
            onDismissRequest = { showMoreInfoAboutDebugDialog = false },
            confirmButton = {
                TextButton(
                    { showMoreInfoAboutDebugDialog = false }
                ) {
                    Text(stringResource(id = android.R.string.ok))
                }
            },
            title = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = WarningOrange,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "DEBUG",
                        style = typography.headlineSmall,
                        color = WarningOrange,
                    )
                }
            },
            text = {
                Text("This app is signed with a debug certificate, which is not secure. It may also indicate the app is not genuine.")
            },
        )
    }
}
