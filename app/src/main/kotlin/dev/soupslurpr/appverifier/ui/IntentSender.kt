package dev.soupslurpr.appverifier.ui

import android.content.Intent
import android.net.Uri

data class ReceivedIntent(
    val intent: Intent,
    val senderPackage: String?,
)

/** Package recorded by the system as the sender of an intent, if any. */
internal fun senderPackageFrom(intent: Intent, referrer: Uri?): String? {
    // The system supplies the referrer, but an explicit extra can spoof it.
    intent.removeExtra(Intent.EXTRA_REFERRER)
    intent.removeExtra(Intent.EXTRA_REFERRER_NAME)
    return referrer?.takeIf { it.scheme == "android-app" }?.host
}
