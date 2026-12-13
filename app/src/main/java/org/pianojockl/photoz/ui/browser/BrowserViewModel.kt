package org.pianojockl.photoz.ui.browser

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.pianojockl.photoz.data.settings.SettingsRepository
import org.pianojockl.photoz.data.smb.SmbClientProvider
import org.pianojockl.photoz.data.smb.SmbConnection
import org.pianojockl.photoz.data.smb.SmbEntry
import org.pianojockl.photoz.data.smb.SmbPath
import org.pianojockl.photoz.data.smb.toSmbFailure

data class BrowserState(
    val path: SmbPath = SmbPath.Root,
    val stack: List<SmbPath> = listOf(SmbPath.Root),
    val rootLabel: String = "",
    val loading: Boolean = true,
    val needsSetup: Boolean = false,
    val folders: List<SmbEntry> = emptyList(),
    val photoCount: Int = 0,
    val error: String? = null,
) {
    val canGoUp: Boolean get() = stack.size > 1
}

@OptIn(ExperimentalCoroutinesApi::class)
class BrowserViewModel(
    private val settings: SettingsRepository,
    private val clients: SmbClientProvider,
) : ViewModel() {

    private val stack = MutableStateFlow(listOf(SmbPath.Root))
    private val refreshTick = MutableStateFlow(0)

    val state: StateFlow<BrowserState> = combine(
        settings.connection,
        stack,
        refreshTick,
    ) { connection, paths, _ ->
        connection to paths
    }.flatMapLatest { (connection, paths) ->
        flow { emit(load(connection, paths)) }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BrowserState(),
    )

    fun open(path: SmbPath) {
        if (path == stack.value.last()) return
        stack.update { it + path }
    }

    fun up() {
        stack.update { if (it.size > 1) it.dropLast(1) else it }
    }

    fun jumpTo(index: Int) {
        stack.update { it.take((index + 1).coerceIn(1, it.size)) }
    }

    fun refresh() {
        refreshTick.update { it + 1 }
    }

    private suspend fun load(connection: SmbConnection?, paths: List<SmbPath>): BrowserState {
        val path = paths.last()
        val rootLabel = connection?.share.orEmpty()
        if (connection == null) {
            return BrowserState(path = path, stack = paths, loading = false, needsSetup = true)
        }
        return try {
            withContext(Dispatchers.IO) {
                val entries = clients.session(connection).list(path)
                BrowserState(
                    path = path,
                    stack = paths,
                    rootLabel = rootLabel,
                    loading = false,
                    folders = entries
                        .filter { it.isDirectory }
                        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }),
                    photoCount = entries.count { it.isPhoto },
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            BrowserState(
                path = path,
                stack = paths,
                rootLabel = rootLabel,
                loading = false,
                error = e.toSmbFailure().message,
            )
        }
    }
}
