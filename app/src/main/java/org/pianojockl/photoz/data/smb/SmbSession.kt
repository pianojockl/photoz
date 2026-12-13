package org.pianojockl.photoz.data.smb

import jcifs.CIFSContext
import jcifs.config.PropertyConfiguration
import jcifs.context.BaseContext
import jcifs.smb.NtlmPasswordAuthenticator
import jcifs.smb.SmbAuthException
import jcifs.smb.SmbException
import jcifs.smb.SmbFile
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.Properties

/**
 * A live SMB session against one [SmbConnection]. All methods block; callers
 * must run them on an IO dispatcher.
 *
 * Instances are cheap to construct but expensive to authenticate, so they are
 * cached by [SmbClientProvider] and reused across requests.
 */
class SmbSession(connection: SmbConnection) : Closeable {

    private val context: CIFSContext = createContext(connection)

    // jcifs-ng resolves child names relative to the *parent directory*, so every
    // directory URL must end in a slash. Sharing the URL without one makes the
    // last segment disappear ("share/folder" -> "share/").
    private val shareRoot: SmbFile = run {
        val hostRoot = SmbFile("smb://${connection.host.trim().trimEnd('/')}/", context)
        SmbFile(hostRoot, "${SmbConnection.normalizeShare(connection.share)}/")
    }

    fun list(path: SmbPath): List<SmbEntry> = try {
        val children = directoryAt(path).listFiles() ?: emptyArray()
        buildList {
            for (child in children) {
                val name = child.name.trimEnd('/')
                if (name.isEmpty() || name == "." || name == "..") continue
                val isDirectory = runCatching { child.isDirectory }.getOrNull() ?: continue
                add(
                    SmbEntry(
                        path = path.child(name),
                        name = name,
                        isDirectory = isDirectory,
                        sizeBytes = if (isDirectory) 0L else runCatching { child.length() }.getOrDefault(0L),
                        modifiedAt = runCatching { child.lastModified() }.getOrDefault(0L),
                    ),
                )
            }
        }
    } catch (e: IOException) {
        throw e.toSmbFailure()
    }

    fun openStream(path: SmbPath): InputStream = try {
        fileAt(path).openInputStream()
    } catch (e: IOException) {
        throw e.toSmbFailure()
    }

    override fun close() {
        runCatching { context.close() }
    }

    private fun directoryAt(path: SmbPath): SmbFile {
        var file = shareRoot
        for (segment in path.segments) {
            file = SmbFile(file, "$segment/")
        }
        return file
    }

    private fun fileAt(path: SmbPath): SmbFile {
        val parent = path.parent() ?: SmbPath.Root
        return SmbFile(directoryAt(parent), path.name)
    }

    private companion object {
        fun createContext(connection: SmbConnection): CIFSContext {
            val properties = Properties().apply {
                setProperty("jcifs.smb.client.enableSMB2", "true")
                setProperty("jcifs.smb.client.disableSMB1", "true")
                setProperty("jcifs.smb.client.responseTimeout", "15000")
                setProperty("jcifs.smb.client.soTimeout", "20000")
                setProperty("jcifs.netbios.cachePolicy", "1200")
            }
            val base = BaseContext(PropertyConfiguration(properties))
            return if (connection.guest) {
                base.withGuestCrendentials()
            } else {
                base.withCredentials(
                    NtlmPasswordAuthenticator(connection.domain, connection.username, connection.password),
                )
            }
        }
    }
}

/** An SMB failure with a message suitable for showing to the user. */
class SmbFailure(message: String, cause: Throwable? = null) : IOException(message, cause)

internal fun Throwable.toSmbFailure(): SmbFailure {
    if (this is SmbFailure) return this
    val message = when (this) {
        is SmbAuthException -> "Authentication failed. Check username, password and domain."
        is UnknownHostException -> "Host not found. Check the server address."
        is NoRouteToHostException -> "Host unreachable. Are you on the home network?"
        is SocketTimeoutException -> "Connection timed out."
        is ConnectException -> "Connection refused."
        is SmbException -> message ?: "SMB error."
        is IOException -> message ?: "Network error."
        else -> message ?: "Unexpected error."
    }
    return SmbFailure(message, this)
}
