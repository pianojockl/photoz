package org.pianojockl.photoz.data.smb

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Caches one authenticated [SmbSession] per connection. Re-authenticating for
 * every directory listing would cost an SMB session setup each time.
 */
class SmbClientProvider {

    private val mutex = Mutex()
    private var cachedConnection: SmbConnection? = null
    private var cachedSession: SmbSession? = null

    suspend fun session(connection: SmbConnection): SmbSession = mutex.withLock {
        val existing = cachedSession
        if (existing != null && cachedConnection == connection) {
            existing
        } else {
            existing?.close()
            SmbSession(connection).also {
                cachedSession = it
                cachedConnection = connection
            }
        }
    }

    suspend fun close() {
        mutex.withLock {
            cachedSession?.close()
            cachedSession = null
            cachedConnection = null
        }
    }
}
