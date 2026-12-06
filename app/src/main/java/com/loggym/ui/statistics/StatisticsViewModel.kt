package com.loggym.ui.statistics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.loggym.domain.logic.HistoryStatistics
import com.loggym.domain.model.HistoryOverview
import com.loggym.domain.repository.SessionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.time.Clock
import javax.inject.Inject

/** RF-169: resumo geral somente leitura na aba Estatísticas; nulo sem sessões finalizadas. */
data class StatisticsUiState(
    val isLoading: Boolean = true,
    val overview: HistoryOverview? = null,
    val failed: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StatisticsViewModel @Inject constructor(
    private val repository: SessionRepository,
    private val clock: Clock,
) : ViewModel() {
    private val refresh = MutableStateFlow(0)

    val uiState: StateFlow<StatisticsUiState> = refresh.flatMapLatest {
        repository.observeHistory().map { sessions ->
            StatisticsUiState(
                isLoading = false,
                overview = sessions.takeIf { it.isNotEmpty() }?.let { HistoryStatistics.overview(it, clock.instant()) },
            )
        }
            .onStart { emit(StatisticsUiState()) }
            .catch { emit(StatisticsUiState(isLoading = false, failed = true)) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatisticsUiState())

    fun retry() {
        refresh.update { it + 1 }
    }
}
