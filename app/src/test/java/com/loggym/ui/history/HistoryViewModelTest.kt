package com.loggym.ui.history

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.loggym.MainDispatcherRule
import com.loggym.awaitFirst
import com.loggym.domain.logic.SetValues
import com.loggym.domain.model.*
import com.loggym.domain.repository.SessionRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.runTest
import org.junit.*
import org.junit.Assert.*
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class HistoryViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val models = ViewModelStore()
    private val repository = FakeRepository()
    private val now = Instant.parse("2026-12-04T12:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private fun <T : ViewModel> retain(model: T): T = ViewModelProvider(models, object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST") override fun <R : ViewModel> create(modelClass: Class<R>): R = model as R
    })[model.javaClass]
    @After fun close() { models.clear() }

    @Test fun emptyHistoryAndRetryAfterLoadFailure() = runTest {
        repository.fail = true
        val vm = retain(HistoryViewModel(repository, clock))
        assertTrue(vm.uiState.awaitFirst { it.failed }.sessions.isEmpty())
        repository.fail = false
        vm.retry()
        val state = vm.uiState.awaitFirst { !it.isLoading && !it.failed }
        assertTrue(state.sessions.isEmpty())
        repository.history.value = listOf(SessionSummary(1, "Plano", "A", Instant.EPOCH, Instant.EPOCH.plusSeconds(60)))
        assertEquals(1, vm.uiState.awaitFirst { it.sessions.isNotEmpty() }.sessions.single().id)
    }

    @Test fun overviewIsAbsentWithoutSessionsAndFollowsHistoryChanges() = runTest {
        val vm = retain(HistoryViewModel(repository, clock))
        assertNull(vm.uiState.awaitFirst { !it.isLoading }.overview)
        val recent = SessionSummary(1, "Plano", "A", now.minusSeconds(3_600), now.minusSeconds(1_800))
        val old = SessionSummary(2, "Plano", "B", now.minus(java.time.Duration.ofDays(20)), null)
        repository.history.value = listOf(recent, old)
        val overview = vm.uiState.awaitFirst { it.overview != null }.overview!!
        assertEquals(2, overview.completedCount); assertEquals(1, overview.lastSevenDays); assertEquals(2, overview.lastThirtyDays)
        assertEquals(1_800L, overview.averageDurationSeconds); assertEquals(recent, overview.lastSession)
        repository.history.value = emptyList()
        assertNull(vm.uiState.awaitFirst { it.sessions.isEmpty() && !it.isLoading }.overview)
    }

    @Test fun detailHidesMissingAndDraftSessionsAndExposesCompletedSnapshot() = runTest {
        val vm = retain(HistoryDetailViewModel(SavedStateHandle(mapOf("sessionId" to 7L)), repository))
        assertNull(vm.uiState.awaitFirst { !it.isLoading }.session)
        val draft = Session(7, SessionStatus.DRAFT, "Plano antigo", "A antiga", Instant.EPOCH, null, null, emptyList())
        repository.session.value = draft
        assertNull(vm.uiState.awaitFirst { !it.isLoading }.session)
        val completed = draft.copy(status = SessionStatus.COMPLETED, finishedAt = Instant.EPOCH.plusSeconds(90))
        repository.session.value = completed
        assertEquals(completed, vm.uiState.awaitFirst { it.session != null }.session)
        repository.session.value = null
        assertNull(vm.uiState.awaitFirst { !it.isLoading && it.session == null }.session)
    }

    @Test fun detailCanRetryWithoutExposingAnErrorAsMissingData() = runTest {
        repository.fail = true
        val vm = retain(HistoryDetailViewModel(SavedStateHandle(mapOf("sessionId" to 7L)), repository))
        assertTrue(vm.uiState.awaitFirst { it.failed }.failed)
        repository.fail = false
        vm.retry()
        assertFalse(vm.uiState.awaitFirst { !it.isLoading && !it.failed }.failed)
    }

    private class FakeRepository : SessionRepository {
        override suspend fun getExerciseHistoryPage(exerciseId: Long, trackingType: com.loggym.domain.model.TrackingType,
            cursor: com.loggym.domain.model.ExerciseHistoryCursor?) = com.loggym.domain.model.ExerciseHistoryPage(emptyList(), null)
        override suspend fun getExerciseHistoryStats(exerciseId: Long, trackingType: com.loggym.domain.model.TrackingType) =
            ExerciseHistoryStats(0, null)
        var fail = false
        val history = MutableStateFlow<List<SessionSummary>>(emptyList())
        val session = MutableStateFlow<Session?>(null)
        override fun observeHistory() = flow { if (fail) throw IOException(); emitAll(history) }
        override fun observeSession(sessionId: Long) = flow { if (fail) throw IOException(); emitAll(session) }
        override fun observeDraft(): Flow<Session?> = session
        override suspend fun startSession(workoutId: Long): StartSessionResult = error("Não utilizado")
        override suspend fun updateSetValues(setId: Long, values: SetValues) = Unit
        override suspend fun saveSetAndSetCompleted(setId: Long, values: SetValues, completed: Boolean) = Unit
        override suspend fun addSet(sessionExerciseId: Long) = Unit
        override suspend fun clearExerciseSets(sessionExerciseId: Long) = false
        override suspend fun reorderExercises(sessionId: Long, orderedSessionExerciseIds: List<Long>) = false
        override suspend fun removeSet(setId: Long) = false
        override suspend fun skipRest(sessionId: Long) = Unit
        override suspend fun finishSession(sessionId: Long): FinishSessionResult = error("Não utilizado")
        override suspend fun discardSession(sessionId: Long) = false
    }
}
