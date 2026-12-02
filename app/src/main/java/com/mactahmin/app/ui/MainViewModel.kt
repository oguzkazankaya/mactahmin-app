package com.mactahmin.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.ISTANBUL
import com.mactahmin.app.data.DataRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

sealed interface UiState {
    data object Loading : UiState
    data class Error(val message: String) : UiState
    class Ready(val engine: Engine) : UiState
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = DataRepository(app)

    var state by mutableStateOf<UiState>(UiState.Loading)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    init {
        load(force = false)
    }

    fun consumeMessage() {
        message = null
    }

    fun load(force: Boolean) {
        if (refreshing) return
        refreshing = true
        viewModelScope.launch {
            try {
                val data = repo.load(force)
                val engine = withContext(Dispatchers.Default) { Engine(data, LocalDate.now(ISTANBUL)) }
                state = UiState.Ready(engine)
                if (force) {
                    message = if (data.offline) "İnternete ulaşılamadı, kayıtlı veriler gösteriliyor" else "Veriler güncellendi"
                }
            } catch (e: Exception) {
                if (state is UiState.Ready) {
                    message = e.message ?: "Güncelleme başarısız"
                } else {
                    state = UiState.Error(e.message ?: "Bilinmeyen hata")
                }
            } finally {
                refreshing = false
            }
        }
    }
}
