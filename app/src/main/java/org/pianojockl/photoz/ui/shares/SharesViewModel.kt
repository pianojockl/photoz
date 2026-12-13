package org.pianojockl.photoz.ui.shares

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.pianojockl.photoz.data.settings.SettingsRepository
import org.pianojockl.photoz.data.settings.ShareProfile

class SharesViewModel(private val settings: SettingsRepository) : ViewModel() {

    val profiles: StateFlow<List<ShareProfile>> = settings.profiles.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    fun delete(id: String) {
        viewModelScope.launch {
            settings.deleteProfile(id)
        }
    }
}
