# Changelog

Dates are based on UTC (releases typically around 2am UTC).

## v0.9.5 (2026-12-30)

- Removed old signing fingerprints from internal database entries that are still listed in the Privacy Guides database, so apps signed with those legacy keys now show as not matching instead of matching an old entry. ([#236](https://github.com/RoundSalmon4/AppVerifierBG/pull/236))

## v0.9.4 (2026-12-22)

- Removed stale internal database entries that are no longer listed in the Privacy Guides database, so affected apps now show as not found instead of matching an old entry. ([#233](https://github.com/RoundSalmon4/AppVerifierBG/pull/233))

## v0.9.3 (2026-12-18)

- Shared signer results now come from the cached app list, so the SHARED SIGNER chip appears sooner after opening an app. ([#216](https://github.com/RoundSalmon4/AppVerifierBG/pull/216))
- The hash comparison control now looks like a button and uses an expand icon to show whether the comparison is open. ([#217](https://github.com/RoundSalmon4/AppVerifierBG/pull/217))
- Improved install source detection and source matching for additional store installers, browser started installs, and F-Droid variants. ([#224](https://github.com/RoundSalmon4/AppVerifierBG/pull/224))

## v0.9.2 (2026-12-12)

- Removed the warning icon from the DEBUG status chip and explanation dialog to match the other status indicators. ([#213](https://github.com/RoundSalmon4/AppVerifierBG/pull/213))
- Fixed hash matching for lowercase and hex input, and improved reliability of sharing, import, export, app list counts, and settings labels. ([#215](https://github.com/RoundSalmon4/AppVerifierBG/pull/215))
- Made the verification status chip full width and removed the remaining status chip icons for a consistent look. ([#215](https://github.com/RoundSalmon4/AppVerifierBG/pull/215))
- Fixed stale shared signer chips briefly appearing when switching between apps. ([#215](https://github.com/RoundSalmon4/AppVerifierBG/pull/215))

## v0.9.1 (2026-12-11)

- Fixed a crash when the system denies clipboard read access. ([#207](https://github.com/RoundSalmon4/AppVerifierBG/pull/207))
- Fixed shared signer group colors under the dynamic color scheme. ([#205](https://github.com/RoundSalmon4/AppVerifierBG/pull/205))
- Pull to refresh now returns the app list to the top, while going back from an app still restores the previous position. ([#209](https://github.com/RoundSalmon4/AppVerifierBG/pull/209))
- Actions that are already done are now disabled: adding an app already saved with the same hashes and clearing an empty user database. ([#203](https://github.com/RoundSalmon4/AppVerifierBG/pull/203))
- Grouped startup screen actions into Verification, User Database, and Other. ([#204](https://github.com/RoundSalmon4/AppVerifierBG/pull/204))
- Clarified verification labels, aligned status chips, and made status dialog titles consistent. ([#208](https://github.com/RoundSalmon4/AppVerifierBG/pull/208))
- Going back from an app opened through the Shared by chip now returns to the original app. ([#211](https://github.com/RoundSalmon4/AppVerifierBG/pull/211))

## 2026-12-09

- Fixed alternating row colors for shared signer groups when the app list is sorted by signer. ([#202](https://github.com/RoundSalmon4/AppVerifierBG/pull/202))

## v0.9.0 (2026-12-08)

- Verification details for a shared APK now show the sharing app's own database verdict, which you can tap to inspect that app. ([#194](https://github.com/RoundSalmon4/AppVerifierBG/pull/194))
- Added a "Show shared signers" setting. When enabled, installed apps that share a signing certificate can be grouped and sorted together, with a chip that lists the other apps sharing the signer. A shared signer only identifies the signer, not the app's authenticity. ([#192](https://github.com/RoundSalmon4/AppVerifierBG/pull/192), [#191](https://github.com/RoundSalmon4/AppVerifierBG/issues/191))
- The app list now supports pull to refresh. Loading moved into a ViewModel and hash computation runs off the main thread. ([#198](https://github.com/RoundSalmon4/AppVerifierBG/pull/198))
- Database sync now generates, tests, and commits in separate jobs, and verifies generated files by SHA256 before committing them. ([#197](https://github.com/RoundSalmon4/AppVerifierBG/pull/197))

## v0.8.3 (2026-12-07) 

- Shared APK files can now be verified on Android 9 devices. ([#187](https://github.com/RoundSalmon4/AppVerifierBG/pull/187))
- Debug-signed apps are now detected using the exact subjects used by the Android SDK and this project's debug keystore. ([#187](https://github.com/RoundSalmon4/AppVerifierBG/pull/187))
- Internal database updates now validate upstream data and reject unexpectedly large drops in coverage. ([#189](https://github.com/RoundSalmon4/AppVerifierBG/pull/189))
- Verification details now explain when the detected install source is not listed for a database entry, so a match or mismatch can be read in context.
- Verification details now show links to the upstream submission issues behind database entries, so you can read the evidence for a recorded fingerprint. ([#190](https://github.com/RoundSalmon4/AppVerifierBG/pull/190))
- Privacy policy updated to describe the upstream issue links. ([#190](https://github.com/RoundSalmon4/AppVerifierBG/pull/190))

## 2026-12-04

- Fixed the search bar on the app list being hidden behind the phone's status bar on edge-to-edge displays, so it is no longer blocked by the toolbar.
- Removed the out-of-date "last updated" date from the privacy policy button. ([#184](https://github.com/RoundSalmon4/AppVerifierBG/pull/184))

## v0.8.2 (2026-12-03)

- Installed apps are now flagged when their signing key history differs from the internal database: an app with keys the database doesn't record shows a mismatch with an orange hint that the key may have rotated or the entry may be out of date, and an app running an older key still matches but is shown in orange with a prompt to update. ([#178](https://github.com/RoundSalmon4/AppVerifierBG/pull/178))

## 2026-12-01

- Reconcile HTTPS and DNS verified domain sources from both upstream verified-apps data files, with method-aware domain status text.
- Show the detected install source only in the hash status dialog so it can be compared with the internal database sources, with a short explanation when Android reports no installer. ([#167](https://github.com/RoundSalmon4/AppVerifierBG/pull/167))
- Fixed v0.8.1 changelog and release note links to point to issues #156 and #155 instead of their PRs.

## v0.8.1 (2026-11-30)

- Show the detected install source and known internal database sources in the hash status dialog, so you can compare where the app was installed from with the sources that recorded the expected hash. ([#151](https://github.com/RoundSalmon4/AppVerifierBG/issues/151))
- Fixed F-Droid reproducible builds by keeping native library debug symbols, avoiding strip differences in `libdatastore_shared_counter.so`. ([#153](https://github.com/RoundSalmon4/AppVerifierBG/issues/153))
- Fixed duplicate status-bar padding that added an empty header and pushed content down. ([#156](https://github.com/RoundSalmon4/AppVerifierBG/issues/156))
- Added ReVanced Manager, Meta App Installer, and Files by Google as known install sources, with initiating-installer detection. ([#155](https://github.com/RoundSalmon4/AppVerifierBG/issues/155))

## v0.8.0 (2026-11-28)

- Show which source an app was installed from on the verification screen (Google Play, F-Droid, Aurora Store, Obtainium, Morphe, and others), with a setting to also show unrecognized install sources so they can be reported.

## 2026-09-11

- Rotated keys list now includes all signing certificates for each app, not just the rotated key, so imported entries verify completely against apps with multiple signatures.

## v0.7.2 (2026-09-04)

- App list now remembers your scroll position when returning from an app's details. ([#114](https://github.com/RoundSalmon4/AppVerifierBG/issues/114))

## v0.7.1 (2026-08-19)

- Added teal question-mark icon next to apps that have no entry in the internal database.

## 2026-07-18

- Domain verification now cross-checks signing certificate fingerprints against assetlinks.json.
- Domain verification dialog text clarified to distinguish package name association from signing key verification.

## v0.7.0 (2026-07-17)

- Theme customization: follow system, light, or dark mode.
- AMOLED black theme for OLED screens (dark mode only).
- Dynamic color scheme on Android 12+ (uses wallpaper colors).
- Primary and secondary color pickers with 12 preset swatches.
- MATCH info dialogs now follow the chosen secondary color instead of hardcoded gold.

## v0.6.3 (2026-07-16)

- .apks, .apkm, and .xapk split APK bundles are now supported when verifying APK files.
- Smart ZIP entry selection picks the base APK from split bundles automatically.

## v0.6.2 (2026-07-15)

- Confirmation dialog before clearing user database to prevent accidental data loss.
- Snackbar feedback after successful database export.
- App count shown below the search bar in the app list.
- Mismatches chip now shows the count of mismatched apps.
- Import dialog hides "Replace existing" when user database is empty.
- Import summary uses localized strings for consistent formatting.

## 2026-07-11

- Removed .apks file from release assets for the time being.
- Fixed Verify APK File description to accurately reflect supported formats.

## v0.6.1 (2026-06-30)

- No browser fallback when tapping "View source code" in Settings.
- Fixed crash when tapping "View source code" in Settings on a device with no browser installed.

## v0.6.0 (2026-06-27)

- Hash-only verification: paste or share a SHA-256 hash to find matching installed apps. ([#53](https://github.com/RoundSalmon4/AppVerifierBG/issues/53))
- HashPicker screen: pick the right app when multiple share the same signing hash.
- Text shares in newIntentFlow now handle hash-only verification.
- Error cards now have a Done button to return to the main screen.
- Fixed navigation race condition from HashPicker to app details.

## v0.5.6 (2026-06-23)

- Fixed Verify APK File navigation race condition. ([#48](https://github.com/RoundSalmon4/AppVerifierBG/issues/48))

## v0.5.5 (2026-06-22)

- All prior GitHub release assets lost due to user error. Previous stable
  versions remain available on F-Droid.

## v0.5.4 (2026-06-19)

- HTTPS domain verification backfilled to existing database entries.
- Code audit: cleaned up unused params, null checks, and visibility.
- Fixed sealed class compile error in import dialog state.

## v0.5.3 (2026-06-18)

- Domain verification now distinguishes between HTTPS (assetlinks.json) and DNS (TXT record) verification methods in the domain info dialog.
- Internal database generation updated for upstream source name changes.

## v0.5.2 (2026-06-17)

- Import user database moved from Settings to the main screen for easier access.
- Import now validates the file type before reading. Non-text selections show an error immediately.
- Import summary now shows total entries found, how many apps were verified (new, installed), and how many were updated (already in user DB).

## v0.5.1 (2026-06-13)

- No more "App not responding" pop-ups. Verification statuses load in the background. ([#26](https://github.com/RoundSalmon4/AppVerifierBG/issues/26))
- Back navigation from app details is instant. ([#26](https://github.com/RoundSalmon4/AppVerifierBG/issues/26))
- App list refreshes when returning to the app. Newly installed or uninstalled apps are picked up automatically.
- Settings are more reliable.
- APK verification no longer freezes the UI.
- App list sorting and search are faster and use less memory.
- Info dialogs are more reliable.

## v0.5.0 (2026-06-12)

- Status chips now show NO MATCH instead of FAILURE, and NONE instead of UNKNOWN.
- Filter chip renamed from "Failures only" to "Mismatches only".
- Selection mode in app list lets you batch-add or batch-remove user database entries.
- Debug-cert badge sits alongside user DB and clipboard badges instead of replacing them.
- Opening or sharing an APK while the app is already running now re-verifies correctly.
- Rapidly switching between APK verifications no longer risks showing stale results.
- Large APK files are handled more reliably without crashing.
- Internal database generation hardened against edge cases in source data.

## v0.4.0 (2026-06-11)

- Internal database status chip now shows separate Hash and Domain info with dedicated dialogs.

## v0.3.0 (2026-06-09)

- .apks split APK container support.
- Normalized text sizing across error cards, labels, and dialogs.
- DB dialog source names now use gold accent with readable body text.
- Dialog titles no longer show underscores (NOT_FOUND -> NOT FOUND).
- Renamed "Verification Status" to "Text Match" for clarity.

## 2026-06-08

- Privacy policy updated.

## v0.2.0 (2026-06-07)

- Blue/gold theme replaces dynamic color.
- Startup screen redesigned with card-based action items.
- Verification screen: chip-based status indicators, collapsible hash comparison toggle.
- Privacy policy no longer forces acceptance on first launch. Moved from a gated startup screen to an action item on the main screen.
- App list: async icon loading with LRU cache, O(1) internal database lookups.
- Long-press an app to remove its user database entry or clipboard checkmark individually.

## 2026-06-05

- Credits now include upstream AppVerifier, Lifecycle ViewModel Ktx, and Kotlin Coroutines Android.

## 2026-06-04

- Fixed Privacy Guides import parser to handle `|-` YAML block scalar fingerprints (inline and multi-line).
- System app filtering now uses `FLAG_SYSTEM` instead of `MATCH_SYSTEM_ONLY`.
- Added Privacy Guides database license (CC BY 4.0) to app credits. ([#16](https://github.com/RoundSalmon4/AppVerifierBG/pull/16))
- Internal database and paste verification now use exact hash matching instead of subset checks. ([#13](https://github.com/RoundSalmon4/AppVerifierBG/issues/13))
- Enabled immutable releases to prevent replaced attachments. ([#14](https://github.com/RoundSalmon4/AppVerifierBG/issues/14))

## 2026-06-02

- Removed upstream soupslurpr/AppVerifier database dependency. Existing APPVERIFIER entries in InternalVerificationInfoDatabase.kt remain as-is. No data is lost.
- Releases now use a proper semver version with its own release workflow instead of piggybacking on the nightly tag.
- Hash matching now allows the reference to have extra signatures.

## v0.1.0 (2026-06-01)

- Self-verification now shows a SKIPPED status instead of a misleading hash mismatch.
- Apps using signature rotation / key rotation no longer show false hash mismatches.

## 2026-05-31

- Nightly builds are now reproducible: the same tag always produces the same APK. The 5/30 build had timestamps pinned to the build time instead of the commit date, and R8's output ordering wasn't deterministic. Both issues are now fixed.
- Pasted hashes are validated as proper SHA-256 before comparing, with a clear error if the format is wrong.
- Failed verifications now label hashes as "Expected" and "Found" so you can tell which is which.
- App list can be sorted by name, database status, debug builds, clipboard verified, and shared text with a dropdown that hides unavailable options.
- Added a filter chip to show only failures in the app list.
- Default sort order is now configurable in settings.

## 2026-05-30

- Renamed repository to AppVerifierBG
- Debug signing certificates are now detected and shown as insecure

## 2026-05-29

- Removed pitch black background option
- Added version number to settings screen
- Updated references from "AppVerifier" to "AppVerifier BG" throughout the app
- Added CHANGELOG.md, and nightly release notes are sourced from this file
- Renamed to AppVerifier BG with its own signing key and nightly builds
- Privacy Guides database is now verified against GitHub attestations before each build ([#12](https://github.com/RoundSalmon4/AppVerifierBG/pull/12))

## 2026-05-28

- Added nightly community hashes from GrapheneOS forum
- Added multi-format export (JSON, YAML, text) for user database
- Updated privacy policy to cover fork features
- Fixed import counting when combining or replacing database entries
- Skip already-imported entries in shared list verified count
- Removed donation screen, trimmed credits

## 2026-05-27

- Added import result report with download for skipped lines
- Added clear database confirmation dialog
- Fixed import format detection and error messaging

## 2026-05-26

- Added user database with import and export (JSON, YAML, text)
- Added combined internal and user database status display
- Added Privacy Guides database sync, updated with each build

## 2026-05-25

- Added multi-app text sharing and filtered app lists
- Added share all verification info for every installed app
- Added clipboard verification with checkmark

## Earlier

- Version 13 release
- Initial upstream development by soupslurpr
