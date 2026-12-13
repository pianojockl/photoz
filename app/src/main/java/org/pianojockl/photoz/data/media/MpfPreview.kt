package org.pianojockl.photoz.data.media

/** Byte range of an image embedded inside a JPEG. */
data class EmbeddedPreview(val offset: Long, val length: Int)

/**
 * Finds the preview image that Nikon (and some other cameras) store via the
 * Multi-Picture Format (MPF) APP2 segment.
 *
 * Layout, as observed in Z50II JPEGs:
 *  - `MPF\0` marker in the APP2 segment
 *  - TIFF header (endianness, magic 42, IFD0 offset) right after the marker
 *  - IFD0 holds tag 0xB002 whose value is a list of 16-byte image entries
 *  - each entry: attribute, length, offset relative to the TIFF header
 *  - the primary image is the entry with offset 0; previews follow it
 */
object MpfPreview {

    private const val TAG_MP_IMAGE_LIST = 0xB002
    private const val ENTRY_BYTES = 16
    private const val MIN_PREVIEW_BYTES = 16 * 1024
    private const val MAX_PREVIEW_BYTES = 4 * 1024 * 1024

    /**
     * @param head first N bytes of the file, containing the MPF segment
     * @param fileSize total file size, used to reject bogus offsets
     */
    fun find(head: ByteArray, fileSize: Long): EmbeddedPreview? {
        val marker = indexOfMpf(head) ?: return null
        val tiff = marker + 4
        if (tiff + 8 > head.size) return null

        val littleEndian = when {
            head[tiff] == 'I'.code.toByte() && head[tiff + 1] == 'I'.code.toByte() -> true
            head[tiff] == 'M'.code.toByte() && head[tiff + 1] == 'M'.code.toByte() -> false
            else -> return null
        }

        fun u16(at: Int): Int {
            if (at + 2 > head.size) return -1
            val b0 = head[at].toInt() and 0xFF
            val b1 = head[at + 1].toInt() and 0xFF
            return if (littleEndian) b0 or (b1 shl 8) else (b0 shl 8) or b1
        }

        fun u32(at: Int): Long {
            if (at + 4 > head.size) return -1L
            var value = 0L
            if (littleEndian) {
                for (i in 3 downTo 0) value = (value shl 8) or (head[at + i].toLong() and 0xFF)
            } else {
                for (i in 0..3) value = (value shl 8) or (head[at + i].toLong() and 0xFF)
            }
            return value
        }

        if (u16(tiff + 2) != 42) return null
        val ifd0Offset = u32(tiff + 4).toInt()
        if (ifd0Offset < 0 || tiff + ifd0Offset + 2 > head.size) return null
        val ifd0 = tiff + ifd0Offset
        val entryCount = u16(ifd0)
        if (entryCount < 0) return null

        var listOffset = -1
        var listBytes = 0
        for (index in 0 until entryCount) {
            val entry = ifd0 + 2 + index * 12
            if (entry + 12 > head.size) return null
            if (u16(entry) == TAG_MP_IMAGE_LIST) {
                listBytes = u32(entry + 4).toInt()
                val relative = u32(entry + 8).toInt()
                if (relative < 0) return null
                listOffset = tiff + relative
                break
            }
        }
        if (listOffset < 0 || listBytes < ENTRY_BYTES) return null

        var best: EmbeddedPreview? = null
        val count = listBytes / ENTRY_BYTES
        for (index in 0 until count) {
            val entry = listOffset + index * ENTRY_BYTES
            if (entry + 12 > head.size) break
            val length = u32(entry + 4).toInt()
            val start = u32(entry + 8)
            if (start == 0L || length < MIN_PREVIEW_BYTES || length > MAX_PREVIEW_BYTES) continue
            val absolute = tiff.toLong() + start
            if (absolute < 0 || absolute + length > fileSize) continue
            if (best == null || length < best.length) {
                best = EmbeddedPreview(absolute, length)
            }
        }
        return best
    }

    private fun indexOfMpf(bytes: ByteArray): Int? {
        val last = bytes.size - 4
        var i = 0
        while (i <= last) {
            if (bytes[i] == 'M'.code.toByte() &&
                bytes[i + 1] == 'P'.code.toByte() &&
                bytes[i + 2] == 'F'.code.toByte() &&
                bytes[i + 3] == 0.toByte()
            ) {
                return i
            }
            i++
        }
        return null
    }
}
