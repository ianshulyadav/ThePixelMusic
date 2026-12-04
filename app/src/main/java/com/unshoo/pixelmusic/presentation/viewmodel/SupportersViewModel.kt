package com.unshoo.pixelmusic.presentation.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unshoo.pixelmusic.data.supporters.SupportersRepository
import com.unshoo.pixelmusic.data.supporters.SupportersState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Backs the About screen ticker and the Supporters section; refreshes (throttled) when a screen opens. */
@HiltViewModel
class SupportersViewModel @Inject constructor(
    private val repository: SupportersRepository,
) : ViewModel() {

    val state: StateFlow<SupportersState> = repository.state

    init {
        viewModelScope.launch { repository.refreshIfStale() }
    }
}
