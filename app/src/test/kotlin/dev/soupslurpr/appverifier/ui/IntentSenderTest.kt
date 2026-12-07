package dev.soupslurpr.appverifier.ui

import android.content.Intent
import android.net.Uri
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class IntentSenderTest {

    private fun referrer(scheme: String, host: String?): Uri = mockk<Uri>(relaxed = true).also {
        every { it.scheme } returns scheme
        every { it.host } returns host
    }

    @Test
    fun readsSystemRecordedSender() {
        val intent = mockk<Intent>(relaxed = true)
        assertEquals(
            "com.example.sender",
            senderPackageFrom(intent, referrer("android-app", "com.example.sender")),
        )
        verify { intent.removeExtra(Intent.EXTRA_REFERRER) }
        verify { intent.removeExtra(Intent.EXTRA_REFERRER_NAME) }
    }

    @Test
    fun ignoresNonAndroidAppReferrer() {
        val intent = mockk<Intent>(relaxed = true)
        assertNull(senderPackageFrom(intent, referrer("https", "example.com")))
        assertNull(senderPackageFrom(intent, null))
    }
}
