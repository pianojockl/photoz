package org.pianojockl.photoz.ui.browser

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.pianojockl.photoz.data.settings.SettingsRepository
import org.pianojockl.photoz.data.settings.SortOrder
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
    val sortOrder: SortOrder = SortOrder.NAME_ASC,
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
        settings.sortOrder,
        stack,
        refreshTick,
    ) { connection, sortOrder, paths, _ ->
        Request(connection, sortOrder, paths)
    }.flatMapLatest { request ->
        flow { emit(load(request)) }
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

    fun setSortOrder(order: SortOrder) {
        viewModelScope.launch {
            settings.setSortOrder(order)
        }
    }

    private suspend fun load(request: Request): BrowserState {
        val paths = request.paths
        val path = paths.last()
        val rootLabel = request.connection?.share.orEmpty()
        if (request.connection == null) {
            return BrowserState(
                path = path,
                stack = paths,
                loading = false,
                needsSetup = true,
                sortOrder = request.sortOrder,
            )
        }
        return try {
            withContext(Dispatchers.IO) {
                val entries = clients.session(request.connection).list(path)
                BrowserState(
                    path = path,
                    stack = paths,
                    rootLabel = rootLabel,
                    loading = false,
                    folders = sortFolders(entries.filter { it.isDirectory }, request.sortOrder),
                    photoCount = entries.count { it.isPhoto },
                    sortOrder = request.sortOrder,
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
                sortOrder = request.sortOrder,
                error = e.toSmbFailure().message,
            )
        }
    }

    private fun sortFolders(folders: List<SmbEntry>, order: SortOrder): List<SmbEntry> {
        val byName = Comparator<SmbEntry> { a, b ->
            String.CASE_INSENSITIVE_ORDER.compare(a.name, b.name)
        }
        val comparator: Comparator<SmbEntry> = when (order) {
            SortOrder.NAME_ASC -> byName
            SortOrder.NAME_DESC -> byName.reversed()
            SortOrder.DATE_NEWEST -> compareByDescending<SmbEntry> { it.modifiedAt }.then(byName)
            SortOrder.DATE_OLDEST -> compareBy<SmbEntry> { it.modifiedAt }.then(byName)
        }
        return folders.sortedWith(comparator)
    }

    private data class Request(
        val connection: SmbConnection?,
        val sortOrder: SortOrder,
        val paths: List<SmbPath>,
    )
}
