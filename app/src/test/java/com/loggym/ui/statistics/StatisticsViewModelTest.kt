package com.loggym.ui.statistics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.loggym.MainDispatcherRule
import com.loggym.StubSessionRepository
import com.loggym.awaitFirst
import com.loggym.domain.model.SessionSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset

class StatisticsViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val models = ViewModelStore()
    private val repository = FakeRepository()
    private val now = Instant.parse("2026-12-06T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)

    private fun <T : ViewModel> retain(model: T): T = ViewModelProvider(models, object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST") override fun <R : ViewModel> create(modelClass: Class<R>): R = model as R
    })[model.javaClass]

    @After fun close() { models.clear() }

    @Test fun overviewIsAbsentWithoutSessionsAndFollowsHistoryChanges() = runTest {
        val vm = retain(StatisticsViewModel(repository, clock))
        assertNull(vm.uiState.awaitFirst { !it.isLoading }.overview)
        val recent = SessionSummary(1, "Plano", "A", now.minusSeconds(3_600), now.minusSeconds(1_800))
        val old = SessionSummary(2, "Plano", "B", now.minus(Duration.ofDays(20)), null)
        repository.history.value = listOf(recent, old)
        val overview = vm.uiState.awaitFirst { it.overview != null }.overview!!
        assertEquals(2, overview.completedCount)
        assertEquals(1, overview.lastSevenDays)
        assertEquals(2, overview.lastThirtyDays)
        assertEquals(1_800L, overview.averageDurationSeconds)
        assertEquals(recent, overview.lastSession)
        repository.history.value = emptyList()
        assertNull(vm.uiState.awaitFirst { !it.isLoading && it.overview == null }.overview)
    }

    @Test fun retryRecoversFromLoadFailure() = runTest {
        repository.fail = true
        val vm = retain(StatisticsViewModel(repository, clock))
        val failed = vm.uiState.awaitFirst { it.failed }
        assertNull(failed.overview)
        repository.fail = false
        val session = SessionSummary(1, "Plano", "A", now.minusSeconds(1_200), now)
        repository.history.value = listOf(session)
        vm.retry()
        val recovered = vm.uiState.awaitFirst { !it.isLoading && !it.failed && it.overview != null }
        val overview = requireNotNull(recovered.overview)
        assertEquals(1, overview.completedCount)
        assertEquals(1_200L, overview.averageDurationSeconds)
    }

    private class FakeRepository : StubSessionRepository() {
        var fail = false
        val history = MutableStateFlow<List<SessionSummary>>(emptyList())
        override fun observeHistory() = flow { if (fail) throw IOException(); emitAll(history) }
    }
}
