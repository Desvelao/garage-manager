package app.garage_manager.core.share

import app.garage_manager.core.share.IncomingShareRules.Kind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IncomingShareRulesTest {
    private val send = IncomingShareRules.ACTION_SEND
    private val many = IncomingShareRules.ACTION_SEND_MULTIPLE
    private val view = IncomingShareRules.ACTION_VIEW

    @Test
    fun classifiesFilesTextAndBackups() {
        assertEquals(Kind.FILES, IncomingShareRules.classify(send, "application/pdf"))
        assertEquals(Kind.FILES, IncomingShareRules.classify(send, "image/jpeg"))
        assertEquals(Kind.FILES, IncomingShareRules.classify(many, "image/*"))
        assertEquals(Kind.TEXT, IncomingShareRules.classify(send, "text/plain"))
        assertEquals(Kind.TEXT, IncomingShareRules.classify(send, "Text/Plain; charset=utf-8"))
        assertEquals(Kind.BACKUP, IncomingShareRules.classify(send, "application/zip"))
        assertEquals(Kind.BACKUP, IncomingShareRules.classify(view, "application/zip"))
    }

    @Test
    fun refusesWhatItDoesNotTake() {
        assertNull(IncomingShareRules.classify(send, null))
        assertNull(IncomingShareRules.classify(send, "video/mp4"))
        assertNull(IncomingShareRules.classify(many, "text/plain"))
        assertNull(IncomingShareRules.classify(many, "application/zip"))
        // Opening a PDF or an image is not a share: the app must not act as a viewer.
        assertNull(IncomingShareRules.classify(view, "application/pdf"))
        assertNull(IncomingShareRules.classify(view, "image/png"))
        assertNull(IncomingShareRules.classify("android.intent.action.MAIN", "text/plain"))
        assertNull(IncomingShareRules.classify(null, "text/plain"))
    }

    @Test
    fun onlyContentUrisAreAccepted() {
        assertTrue(IncomingShareRules.isAcceptedUriScheme("content"))
        assertTrue(IncomingShareRules.isAcceptedUriScheme("CONTENT"))
        assertFalse(IncomingShareRules.isAcceptedUriScheme("file"))
        assertFalse(IncomingShareRules.isAcceptedUriScheme("http"))
        assertFalse(IncomingShareRules.isAcceptedUriScheme(null))
    }

    @Test
    fun splitsTitleAndNotes() {
        val parts = IncomingShareRules.splitText("\n  Pay the tax  \n\nAt the town hall\nBefore Friday\n")
        assertEquals("Pay the tax", parts?.title)
        assertEquals("At the town hall\nBefore Friday", parts?.notes)
    }

    @Test
    fun singleLineHasNoNotes() {
        val parts = IncomingShareRules.splitText("Parking 3,50")
        assertEquals("Parking 3,50", parts?.title)
        assertEquals("", parts?.notes)
    }

    @Test
    fun blankTextGivesNothing() {
        assertNull(IncomingShareRules.splitText(null))
        assertNull(IncomingShareRules.splitText("  \n \n"))
    }

    @Test
    fun longTextIsCutAndNothingIsLost() {
        val long = "x".repeat(300)
        val parts = IncomingShareRules.splitText(long)!!
        assertEquals(IncomingShareRules.MAX_TITLE, parts.title.length)
        assertEquals(300 - IncomingShareRules.MAX_TITLE, parts.notes.length)
        val huge = IncomingShareRules.splitText("a\n" + "b".repeat(5000))!!
        assertTrue(huge.notes.length <= IncomingShareRules.MAX_TEXT)
    }
}
