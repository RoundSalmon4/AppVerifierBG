package dev.soupslurpr.appverifier

import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.service.chooser.ChooserTarget
import android.service.chooser.ChooserTargetService

/** Whether the pinned APK share target should be offered, controlled by the setting. */
object ApkShareTargets {
    @Volatile
    var enabled: Boolean = false
}

/**
 * Offers AppVerifier BG as a pinned one-tap share target for APK files in the
 * system share sheet, so a shared APK can be opened here for verification
 * without hunting through the app list. Returns nothing while the setting is
 * off, so the app never appears as a share target by default.
 */
class VerifyApkChooserTargetService : ChooserTargetService() {

    override fun onGetChooserTargets(
        targetActivity: ComponentName,
        matchedFilter: IntentFilter,
    ): MutableList<ChooserTarget> {
        if (!ApkShareTargets.enabled) {
            return mutableListOf()
        }
        val shareIntent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_SEND
            type = "application/vnd.android.package-archive"
            addCategory(Intent.CATEGORY_DEFAULT)
        }
        val icon = Icon.createWithResource(this, R.mipmap.ic_launcher)
        val target = ChooserTarget(
            getString(R.string.verify_apk_share_target_label),
            icon,
            0.0f,
            targetActivity,
            shareIntent,
        )
        return mutableListOf(target)
    }
}
