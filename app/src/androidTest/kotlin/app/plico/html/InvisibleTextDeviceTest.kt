package app.plico.html

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * FR68 on the device: Android's regex engine is not the one of the JVM tests, so the character classes of
 * [withoutInvisible] and the domain search are checked here too.
 */
class InvisibleTextDeviceTest {
    @Test
    fun charactersThatDoNotShowAreRemoved() {
        // Soft hyphen, combining grapheme joiner, zero-width space and joiner, variation selector, a tag character.
        val hidden = "\u00AD\u034F\u200B\u200D\uFE0F\uDB40\uDC20"
        assertEquals("paypal.com", "pay${hidden}pal$hidden.com".withoutInvisible())
        val plain = "Gr\u00FC\u00DFe \u4F60\u597D \u0639\u0631\u0628\u064A"
        assertEquals(plain, plain.withoutInvisible())
    }

    @Test
    fun aHiddenCharacterDoesNotHideADomainOrAnExtension() {
        val psl = Psl.get(InstrumentationRegistry.getInstrumentation().targetContext)
        assertEquals(listOf("paypal.com"), psl.domainsIn("paypal\u00AD.com support"))
        assertEquals(listOf("paypal.com"), psl.domainsIn("www\uFF0Epaypal\u2024com"))
        val check = AttachmentSafety.check("invoice.apk\u200B", "application/octet-stream", ByteArray(0))
        assertTrue(AttachmentWarning.DANGEROUS_EXTENSION in check.warnings)
    }
}
