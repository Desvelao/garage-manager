package app.garage_manager.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.garage_manager.core.model.DocumentFileType
import app.garage_manager.data.files.DocumentStore
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DocumentStoreTest {
    private val counter = AtomicInteger()
    private val store = DocumentStore(ApplicationProvider.getApplicationContext<Context>()) { "doc-${counter.incrementAndGet()}" }

    private val pdf = "%PDF-1.7\nhello".toByteArray()

    @Test
    fun storesBySniffedTypeWithHashAndSize() = runTest {
        val result = store.store(pdf.inputStream()) as DocumentStore.ImportResult.Stored
        assertEquals(DocumentFileType.PDF, result.file.fileType)
        assertEquals("doc-1.pdf", result.file.fileName)
        assertEquals(pdf.size.toLong(), result.file.sizeBytes)
        val expected = MessageDigest.getInstance("SHA-256").digest(pdf).joinToString("") { "%02x".format(it) }
        assertEquals(expected, result.file.sha256)
        assertTrue(store.exists("doc-1.pdf"))
    }

    @Test
    fun recognisesImagesAndRefusesOtherTypes() = runTest {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3)
        assertEquals(DocumentFileType.JPEG, (store.store(jpeg.inputStream()) as DocumentStore.ImportResult.Stored).file.fileType)
        val heic = byteArrayOf(0, 0, 0, 24) + "ftypheic".toByteArray() + ByteArray(8)
        assertEquals(DocumentFileType.HEIC, (store.store(heic.inputStream()) as DocumentStore.ImportResult.Stored).file.fileType)
        assertEquals(DocumentStore.ImportResult.Unsupported, store.store("GIF89a......".toByteArray().inputStream()))
        assertEquals(DocumentStore.ImportResult.Unsupported, store.store(ByteArray(0).inputStream()))
    }

    @Test
    fun onlySafeNamesAreRestoredOrDeleted() = runTest {
        assertFalse(store.restore("../evil.pdf", pdf.inputStream()))
        assertFalse(store.restore("x.exe", pdf.inputStream()))
        assertTrue(store.restore("abc-1.pdf", pdf.inputStream()))
        assertTrue(store.exists("abc-1.pdf"))
        store.deleteOrphans(setOf("other.pdf"))
        assertFalse(store.exists("abc-1.pdf"))
    }
}
