package org.pianojockl.photoz.data.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.pianojockl.photoz.data.smb.SmbConnection

private val Context.settingsDataStore by preferencesDataStore(name = "photoz.settings")

class SettingsRepository(context: Context) {

    private val store = context.applicationContext.settingsDataStore

    val connection: Flow<SmbConnection?> = store.data.map(::readConnection)

    val sortOrder: Flow<SortOrder> = store.data.map { prefs ->
        SortOrder.fromStorage(prefs[KEY_SORT_ORDER])
    }

    suspend fun save(connection: SmbConnection) {
        val password = if (connection.guest || connection.password.isEmpty()) {
            null
        } else {
            CredentialCipher.encrypt(connection.password)
        }
        store.edit { prefs ->
            prefs[KEY_HOST] = SmbConnection.normalizeHost(connection.host)
            prefs[KEY_SHARE] = SmbConnection.normalizeShare(connection.share)
            prefs[KEY_USERNAME] = connection.username.trim()
            prefs[KEY_DOMAIN] = connection.domain.trim()
            prefs[KEY_GUEST] = connection.guest
            if (password == null) {
                prefs.remove(KEY_PASSWORD)
            } else {
                prefs[KEY_PASSWORD] = password
            }
        }
    }

    suspend fun setSortOrder(order: SortOrder) {
        store.edit { prefs ->
            prefs[KEY_SORT_ORDER] = order.name
        }
    }

    suspend fun clear() {
        store.edit { it.clear() }
    }

    private fun readConnection(prefs: Preferences): SmbConnection? {
        val host = prefs[KEY_HOST]?.takeIf { it.isNotBlank() } ?: return null
        val share = prefs[KEY_SHARE]?.takeIf { it.isNotBlank() } ?: return null
        val password = prefs[KEY_PASSWORD]
            ?.let { blob -> runCatching { CredentialCipher.decrypt(blob) }.getOrNull() }
            .orEmpty()
        return SmbConnection(
            host = host,
            share = share,
            username = prefs[KEY_USERNAME].orEmpty(),
            password = password,
            domain = prefs[KEY_DOMAIN].orEmpty(),
            guest = prefs[KEY_GUEST] ?: false,
        )
    }

    private companion object {
        val KEY_HOST = stringPreferencesKey("host")
        val KEY_SHARE = stringPreferencesKey("share")
        val KEY_USERNAME = stringPreferencesKey("username")
        val KEY_DOMAIN = stringPreferencesKey("domain")
        val KEY_PASSWORD = stringPreferencesKey("password")
        val KEY_GUEST = booleanPreferencesKey("guest")
        val KEY_SORT_ORDER = stringPreferencesKey("sortOrder")
    }
}
