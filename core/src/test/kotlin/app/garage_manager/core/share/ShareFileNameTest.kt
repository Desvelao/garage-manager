package app.garage_manager.core.share

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class ShareFileNameTest {
    @Test
    fun usesTheDocumentName() {
        assertEquals("Registration certificate.pdf", ShareFileName.of("Registration certificate", "pdf"))
    }

    @Test
    fun keepsAccentedLetters() {
        assertEquals("Permiso de circulación.png", ShareFileName.of("Permiso de circulación", ".png"))
    }

    @Test
    fun numbersLaterFiles() {
        assertEquals("Policy (2).jpg", ShareFileName.of("Policy", "jpg", position = 1))
        assertEquals("Policy.jpg", ShareFileName.of("Policy", "jpg", position = 0))
    }

    @Test
    fun neverHoldsAPathSeparator() {
        val name = ShareFileName.of("../../etc/passwd", "pdf")
        assertFalse('/' in name || '\\' in name)
        assertEquals("etc_passwd.pdf", name)
    }

    @Test
    fun blankFallsBack() {
        assertEquals("document.pdf", ShareFileName.of(null, "pdf"))
        assertEquals("document.pdf", ShareFileName.of("  ///  ", "pdf"))
    }

    @Test
    fun longNamesAreCut() {
        val name = ShareFileName.of("a".repeat(300), "pdf")
        assertEquals(80 + ".pdf".length, name.length)
    }
}
