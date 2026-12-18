package com.thelukez.unsalted.ui.licenses

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.thelukez.unsalted.di.IoDispatcher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

/** [notice] and [license] are paragraphs, ready to show. */
sealed interface LicensesUiState {
    data object Loading : LicensesUiState
    data class Loaded(val notice: List<String>, val license: List<String>) : LicensesUiState
    data object Failed : LicensesUiState
}

@HiltViewModel
class LicensesViewModel @Inject constructor(
    private val texts: LicenseTexts,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ViewModel() {
    private val _state = MutableStateFlow<LicensesUiState>(LicensesUiState.Loading)
    val state: StateFlow<LicensesUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            _state.value = withContext(io) {
                try {
                    LicensesUiState.Loaded(
                        notice = licenseParagraphs(texts.notice()),
                        license = licenseParagraphs(texts.lgpl()),
                    )
                } catch (_: IOException) {
                    LicensesUiState.Failed
                }
            }
        }
    }
}
