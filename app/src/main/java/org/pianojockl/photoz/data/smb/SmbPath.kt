package org.pianojockl.photoz.data.smb

/**
 * A path inside an SMB share, independent of host, share and credentials.
 *
 * Paths are always normalised: they start with `/`, have no trailing slash and
 * contain no empty or `.` segments. `..` is resolved, clamped at the root, so a
 * path can never escape the share.
 */
data class SmbPath(val segments: List<String>) {

    init {
        require(segments.none { it.isEmpty() || it == "." || it == ".." || it.contains('/') }) {
            "Invalid SMB path segment list: $segments"
        }
    }

    val isRoot: Boolean get() = segments.isEmpty()

    /** Last segment, or an empty string for the root. */
    val name: String get() = segments.lastOrNull().orEmpty()

    /** Canonical path, e.g. `/` or `/new/250731 Italien`. */
    val value: String
        get() = if (segments.isEmpty()) "/" else segments.joinToString(separator = "/", prefix = "/")

    fun child(name: String): SmbPath = parse("$value/$name")

    fun parent(): SmbPath? = if (isRoot) null else SmbPath(segments.dropLast(1))

    /** This path followed by its ancestors, up to and including the root. */
    fun walk(): Sequence<SmbPath> = sequence {
        var current: SmbPath? = this@SmbPath
        while (current != null) {
            yield(current)
            current = current.parent()
        }
    }

    override fun toString(): String = value

    companion object {
        val Root = SmbPath(emptyList())

        fun parse(raw: String): SmbPath {
            val result = ArrayList<String>()
            for (segment in raw.split('/')) {
                when (segment) {
                    "", "." -> Unit
                    ".." -> if (result.isNotEmpty()) result.removeAt(result.lastIndex)
                    else -> result += segment
                }
            }
            return SmbPath(result)
        }
    }
}
