package org.pianojockl.photoz.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MpfPreviewTest {

    private class Writer(val bytes: ByteArray) {
        fun u16(at: Int, value: Int) {
            bytes[at] = (value and 0xFF).toByte()
            bytes[at + 1] = ((value shr 8) and 0xFF).toByte()
        }

        fun u32(at: Int, value: Int) {
            bytes[at] = (value and 0xFF).toByte()
            bytes[at + 1] = ((value shr 8) and 0xFF).toByte()
            bytes[at + 2] = ((value shr 16) and 0xFF).toByte()
            bytes[at + 3] = ((value shr 24) and 0xFF).toByte()
        }
    }

    /** Builds a minimal little-endian MPF block at the end of a 100 KB "file". */
    private fun sample(previewStart: Int = 5000, previewSize: Int = 20000): ByteArray {
        val bytes = ByteArray(64 * 1024)
        val marker = 100
        bytes[marker] = 'M'.code.toByte()
        bytes[marker + 1] = 'P'.code.toByte()
        bytes[marker + 2] = 'F'.code.toByte()
        bytes[marker + 3] = 0

        val tiff = marker + 4
        val writer = Writer(bytes)
        bytes[tiff] = 'I'.code.toByte()
        bytes[tiff + 1] = 'I'.code.toByte()
        writer.u16(tiff + 2, 42)
        writer.u32(tiff + 4, 8)

        // IFD0 with a single MPImageList entry.
        val ifd0 = tiff + 8
        writer.u16(ifd0, 1)
        writer.u16(ifd0 + 2, 0xB002)
        writer.u16(ifd0 + 4, 7) // UNDEFINED
        writer.u32(ifd0 + 6, 32) // two entries
        writer.u32(ifd0 + 10, 32) // value offset relative to the TIFF header
        writer.u32(ifd0 + 14, 0) // next IFD

        val list = tiff + 32
        // Primary image: offset 0, ignored.
        writer.u32(list + 8, 0)
        writer.u32(list + 12, 1000)
        // Preview image.
        writer.u32(list + 16, 0x010001)
        writer.u32(list + 20, previewSize)
        writer.u32(list + 24, previewStart)
        return bytes
    }

    @Test
    fun `finds the smallest non-primary image`() {
        val head = sample()
        val preview = MpfPreview.find(head, fileSize = 100_000)
        requireNotNull(preview)
        assertEquals(104L + 5000L, preview.offset)
        assertEquals(20_000, preview.length)
    }

    @Test
    fun `rejects offsets beyond the end of the file`() {
        val head = sample(previewStart = 900_000)
        assertNull(MpfPreview.find(head, fileSize = 100_000))
    }

    @Test
    fun `returns null without an MPF marker`() {
        assertNull(MpfPreview.find(ByteArray(4096), fileSize = 1_000_000))
    }

    @Test
    fun `returns null for a broken header`() {
        val head = sample()
        head[104] = 'X'.code.toByte()
        assertNull(MpfPreview.find(head, fileSize = 100_000))
    }
}
