package com.loggym.data.repository

import com.loggym.domain.backup.PersistenceCoordinator
import androidx.room.withTransaction
import com.loggym.data.local.LogGymDatabase
import com.loggym.data.local.dao.PlanDao
import com.loggym.data.local.dao.SessionDao
import com.loggym.data.local.entity.PlanEntity
import com.loggym.data.local.entity.SessionEntity
import com.loggym.data.local.entity.SessionExerciseEntity
import com.loggym.data.local.entity.SessionSetEntity
import com.loggym.data.local.relation.WorkoutWithExercises
import com.loggym.data.mapper.toDomain
import com.loggym.data.mapper.toSummary
import com.loggym.domain.logic.RestTimer
import com.loggym.domain.logic.SetPrefill
import com.loggym.domain.logic.SetValues
import com.loggym.domain.model.FinishSessionResult
import com.loggym.domain.model.Session
import com.loggym.domain.model.SessionStatus
import com.loggym.domain.model.SessionSummary
import com.loggym.domain.model.StartSessionResult
import com.loggym.domain.repository.DraftTimerStore
import com.loggym.domain.repository.NoOpDraftTimerStore
import com.loggym.domain.repository.SessionRepository
import com.loggym.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.time.Duration
import javax.inject.Inject

class SessionRepositoryImpl @Inject constructor(
    private val database: LogGymDatabase,
    private val sessionDao: SessionDao,
    private val planDao: PlanDao,
    private val clock: Clock,
    private val preferences: UserPreferencesRepository,
    private val coordinator: PersistenceCoordinator = PersistenceCoordinator(),
    private val draftTimerStore: DraftTimerStore = NoOpDraftTimerStore,
) : SessionRepository {

    override fun observeDraft(): Flow<Session?> = sessionDao.observeDraft().map { it?.toDomain() }

    override fun observeHistory(): Flow<List<SessionSummary>> =
        sessionDao.observeCompletedSessions().map { sessions -> sessions.map { it.toSummary() } }

    override fun observeSession(sessionId: Long): Flow<Session?> =
        sessionDao.observeSession(sessionId).map { it?.toDomain() }

    override suspend fun getExerciseHistoryPage(exerciseId: Long, trackingType: com.loggym.domain.model.TrackingType,
        cursor: com.loggym.domain.model.ExerciseHistoryCursor?): com.loggym.domain.model.ExerciseHistoryPage = database.withTransaction {
        require(exerciseId > 0)
        val found = sessionDao.getExerciseHistorySessions(exerciseId, trackingType, cursor?.startedAt, cursor?.sessionId)
        val page = found.take(25)
        val occurrences = if (page.isEmpty()) emptyMap() else sessionDao.getExerciseHistoryOccurrences(page.map { it.id }, exerciseId, trackingType)
            .groupBy { it.exercise.sessionId }
        com.loggym.domain.model.ExerciseHistoryPage(page.map { row ->
            com.loggym.domain.model.ExerciseHistoryEntry(row.toSummary(), occurrences[row.id].orEmpty().map { it.toDomain() })
        }, if (found.size > 25) page.last().let { com.loggym.domain.model.ExerciseHistoryCursor(it.startedAt, it.id) } else null)
    }

    override suspend fun getExerciseHistoryStats(exerciseId: Long, trackingType: com.loggym.domain.model.TrackingType):
        com.loggym.domain.model.ExerciseHistoryStats {
        require(exerciseId > 0)
        val row = sessionDao.getExerciseHistoryStats(exerciseId, trackingType)
        return com.loggym.domain.model.ExerciseHistoryStats(row.sessionCount, row.lastStartedAt.takeIf { row.sessionCount > 0 })
    }

    override suspend fun startSession(workoutId: Long): StartSessionResult = coordinator.write {
        sessionDao.getDraftId()?.let { return@write StartSessionResult.DraftAlreadyExists(it) }
        // Uma única leitura, fora da transação, para todo o novo rascunho.
        val prefillEnabled = preferences.settings.first().prefillEnabled
        return@write database.withTransaction {
            val draftId = sessionDao.getDraftId()
            val activePlan = planDao.getActivePlan()
            val workout = planDao.getWorkoutWithExercises(workoutId)
            when {
                draftId != null -> StartSessionResult.DraftAlreadyExists(draftId)
                activePlan == null -> StartSessionResult.NoActivePlan
                workout == null || workout.workout.planId != activePlan.id -> StartSessionResult.WorkoutNotInActivePlan
                else -> StartSessionResult.Started(createDraft(activePlan, workout, prefillEnabled))
            }
        }
    }

    /** RF-59 a RF-61 e RF-65 a RF-72. Deve ser chamada dentro de uma transação. */
    private suspend fun createDraft(plan: PlanEntity, workout: WorkoutWithExercises, prefillEnabled: Boolean): Long {
        val sessionId = sessionDao.insertSession(
            SessionEntity(
                status = SessionStatus.DRAFT,
                sourcePlanId = plan.id,
                planName = plan.name,
                sourceWorkoutId = workout.workout.id,
                workoutName = workout.workout.name,
                startedAt = clock.instant(),
            ),
        )
        workout.exercises
            .sortedBy { it.workoutExercise.position }
            .forEachIndexed { position, item ->
                val prescription = item.workoutExercise
                val sessionExerciseId = sessionDao.insertSessionExercise(
                    SessionExerciseEntity(
                        sessionId = sessionId,
                        exerciseId = item.exercise.id,
                        exerciseName = item.exercise.name,
                        muscleGroups = item.exercise.muscleGroups,
                        position = position,
                        targetSets = prescription.targetSets,
                        repMin = prescription.repMin,
                        repMax = prescription.repMax,
                        restSeconds = prescription.restSeconds,
                        targetDurationSeconds = prescription.targetDurationSeconds,
                        trackingType = item.exercise.trackingType,
                    ),
                )
                val previous = if (prefillEnabled) sessionDao.getLastCompletedSets(item.exercise.id, item.exercise.trackingType)
                    .map { SetValues(weightKg = it.weightKg, reps = it.reps, durationSeconds = it.durationSeconds) } else emptyList()
                val sets = SetPrefill.build(prescription.targetSets, previous).mapIndexed { setPosition, values ->
                    SessionSetEntity(
                        sessionExerciseId = sessionExerciseId,
                        position = setPosition,
                        weightKg = values.weightKg,
                        reps = values.reps,
                        durationSeconds = values.durationSeconds,
                        isCompleted = false,
                    )
                }
                sessionDao.insertSets(sets)
            }
        return sessionId
    }

    override suspend fun updateSetValues(setId: Long, values: SetValues) = coordinator.write { database.withTransaction {
        val exercise = sessionDao.getExerciseOfSet(setId) ?: return@withTransaction
        check(sessionDao.countDraftExercise(exercise.id) > 0) { "O treino não está em andamento." }
        check(sessionDao.getSet(setId)?.isCompleted == false) { "Desmarque a série para editar." }
        values.validate(exercise.trackingType)
        sessionDao.updateSetValues(setId, values.weightKg, values.reps, values.durationSeconds)
        Unit
    }
    }

    override suspend fun saveSetAndSetCompleted(setId: Long, values: SetValues, completed: Boolean) = coordinator.write { database.withTransaction {
        val exercise = requireNotNull(sessionDao.getExerciseOfSet(setId))
        check(sessionDao.countDraftExercise(exercise.id) > 0) { "O treino não está em andamento." }
        val before = requireNotNull(sessionDao.getSet(setId))
        values.validate(exercise.trackingType)
        if (before.isCompleted == completed) return@withTransaction
        sessionDao.updateSetValues(setId, values.weightKg, values.reps, values.durationSeconds)
        check(sessionDao.updateSetCompleted(setId, completed) > 0)
        if (completed) {
            val timer = RestTimer.start(clock.instant(), Duration.ofSeconds(exercise.restSeconds.toLong()))
            sessionDao.updateRest(exercise.sessionId, timer?.startedAt, timer?.endsAt)
        }
    }
    }

    override suspend fun addSet(sessionExerciseId: Long) = coordinator.write { database.withTransaction {
        if (sessionDao.countDraftExercise(sessionExerciseId) == 0) return@withTransaction
        val lastSet = sessionDao.getLastSet(sessionExerciseId)
        sessionDao.insertSet(
            SessionSetEntity(
                sessionExerciseId = sessionExerciseId,
                position = (lastSet?.position ?: -1) + 1,
                weightKg = lastSet?.weightKg,
                reps = lastSet?.reps,
                durationSeconds = lastSet?.durationSeconds,
                isCompleted = false,
            ),
        )
        Unit
    }
    }

    override suspend fun removeSet(setId: Long): Boolean = coordinator.write { sessionDao.deleteUncompletedSet(setId) > 0
    }

    override suspend fun clearExerciseSets(sessionExerciseId: Long): Boolean = coordinator.write { database.withTransaction {
        if (sessionDao.countDraftExercise(sessionExerciseId) == 0) return@withTransaction false
        sessionDao.clearExerciseSets(sessionExerciseId)
        true
    }
    }

    override suspend fun reorderExercises(sessionId: Long, orderedSessionExerciseIds: List<Long>): Boolean = coordinator.write {
        database.withTransaction {
            if (sessionDao.countDraft(sessionId) == 0) return@withTransaction false
            val currentIds = sessionDao.getSessionExerciseIds(sessionId)
            if (orderedSessionExerciseIds.size != currentIds.size ||
                orderedSessionExerciseIds.toSet() != currentIds.toSet()
            ) return@withTransaction false
            orderedSessionExerciseIds.forEachIndexed { position, sessionExerciseId ->
                sessionDao.updateSessionExercisePosition(sessionId, sessionExerciseId, position)
            }
            true
        }
    }

    override suspend fun skipRest(sessionId: Long) = coordinator.write { sessionDao.updateRest(sessionId, startedAt = null, endsAt = null)
    }

    override suspend fun finishSession(sessionId: Long): FinishSessionResult {
        val result = coordinator.write {
            database.withTransaction {
                when {
                    sessionDao.countDraft(sessionId) == 0 -> FinishSessionResult.NotADraft
                    sessionDao.countCompletedSets(sessionId) == 0 -> FinishSessionResult.NoCompletedSets
                    else -> {
                        sessionDao.deleteUncompletedSets(sessionId)
                        sessionDao.deleteExercisesWithoutSets(sessionId)
                        sessionDao.markCompleted(sessionId, clock.instant())
                        FinishSessionResult.Finished
                    }
                }
            }
        }
        if (result == FinishSessionResult.Finished) {
            runCatching { draftTimerStore.clearForSession(sessionId) }
                .onFailure { if (it is CancellationException) throw it }
        }
        return result
    }

    override suspend fun discardSession(sessionId: Long): Boolean {
        val deleted = coordinator.write { sessionDao.deleteDraft(sessionId) > 0 }
        if (deleted) {
            runCatching { draftTimerStore.clearForSession(sessionId) }
                .onFailure { if (it is CancellationException) throw it }
        }
        return deleted
    }

}
