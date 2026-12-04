package com.loggym.demo

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.loggym.data.backup.BackupEngine
import com.loggym.data.local.LogGymDatabase
import com.loggym.data.local.NativeExerciseSeedCallback
import com.loggym.data.preferences.DataStoreUserPreferencesRepository
import com.loggym.data.repository.PlanRepositoryImpl
import com.loggym.data.repository.SessionRepositoryImpl
import com.loggym.domain.backup.BackupMode
import com.loggym.domain.backup.PersistenceCoordinator
import com.loggym.domain.logic.SetValues
import com.loggym.domain.model.*
import com.loggym.domain.repository.PersistedPreferences
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.*
import java.util.UUID
import kotlin.random.Random

/**
 * Gera um backup de demonstração (formato público vigente) com histórico realista de Push/Pull/Legs,
 * usando os próprios repositórios e o motor de backup do app. Não roda na suíte normal.
 *
 * Uso: LOGGYM_DEMO_OUT=caminho/arquivo.loggym [LOGGYM_DEMO_END=2026-12-15] [LOGGYM_DEMO_WEEKS=8]
 *      ./gradlew testDebugUnitTest --tests com.loggym.demo.DemoBackupGenerator
 */
@RunWith(AndroidJUnit4::class)
class DemoBackupGenerator {
    private class MutableClock(var now: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneId.of("America/Sao_Paulo")
        override fun withZone(zone: ZoneId?): Clock = this
        override fun instant(): Instant = now
    }

    /** Carga inicial (kg) por exercício nativo do template e incremento a cada 2 semanas. */
    private fun base(name: String): Pair<Double, Double> = with(name.lowercase()) {
        when {
            contains("supino reto") -> 50.0 to 2.5
            contains("supino inclinado") -> 18.0 to 2.0
            contains("desenvolvimento") -> 16.0 to 2.0
            contains("elevação lateral") -> 8.0 to 1.0
            contains("tríceps") -> 25.0 to 2.5
            contains("puxada") -> 45.0 to 2.5
            contains("remada curvada") -> 40.0 to 2.5
            contains("remada baixa") -> 45.0 to 2.5
            contains("crucifixo inverso") -> 6.0 to 1.0
            contains("rosca") -> 20.0 to 2.0
            contains("agachamento") -> 60.0 to 5.0
            contains("leg press") -> 120.0 to 10.0
            contains("stiff") -> 50.0 to 5.0
            contains("flexora") -> 35.0 to 2.5
            contains("panturrilha") -> 50.0 to 5.0
            else -> 20.0 to 2.5
        }
    }

    @Test fun generate(): Unit = runBlocking {
        val out = System.getenv("LOGGYM_DEMO_OUT")
        assumeTrue("Defina LOGGYM_DEMO_OUT para gerar o arquivo.", !out.isNullOrBlank())
        val zone = ZoneId.of("America/Sao_Paulo")
        val end = System.getenv("LOGGYM_DEMO_END")?.let(LocalDate::parse) ?: LocalDate.now(zone).minusDays(1)
        val weeks = System.getenv("LOGGYM_DEMO_WEEKS")?.toInt() ?: 8
        val random = Random(42)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "demo-${UUID.randomUUID()}.db"
        val clock = MutableClock(end.minusWeeks(weeks.toLong()).atTime(7, 0).atZone(zone).toInstant())
        val coordinator = PersistenceCoordinator()
        val db = Room.databaseBuilder(context, LogGymDatabase::class.java, name).addCallback(NativeExerciseSeedCallback()).build()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val store = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(scope = scope) {
            File(context.filesDir, "$name.preferences_pb")
        }
        val preferences = DataStoreUserPreferencesRepository(store, coordinator)
        preferences.replace(PersistedPreferences(UserSettings(), true))
        val plans = PlanRepositoryImpl(db, db.planDao(), db.exerciseDao(), clock, coordinator)
        val sessions = SessionRepositoryImpl(db, db.sessionDao(), db.planDao(), clock, preferences, coordinator)
        val engine = BackupEngine(context, db, preferences, coordinator, clock)
        try {
            val planId = plans.createFromTemplate("ppl", activate = true)
            val workouts = plans.observePlan(planId).first()!!.workouts
            // Seg/Qua/Sex, alternando Push → Pull → Legs; algumas faltas para o histórico parecer real.
            val days = generateSequence(end.minusWeeks(weeks.toLong())) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }
                .filter { it.dayOfWeek in setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY) }
                .filter { random.nextInt(100) >= 8 }.toList()
            days.forEachIndexed { index, day ->
                val workout = workouts[index % workouts.size]
                val week = (day.toEpochDay() - days.first().toEpochDay()) / 7
                clock.now = day.atTime(18 + random.nextInt(3), random.nextInt(60)).atZone(zone).toInstant()
                sessions.startSession(workout.id)
                val draft = sessions.observeDraft().first()!!
                draft.exercises.forEach { exercise ->
                    val (start, step) = base(exercise.name)
                    val weight = start + step * (week / 2)
                    exercise.sets.forEachIndexed { setIndex, set ->
                        clock.now = clock.now.plusSeconds(60L + exercise.target.rest.seconds + random.nextInt(40))
                        if (exercise.trackingType == TrackingType.TIME) {
                            val goal = exercise.target.durationSeconds ?: 30
                            sessions.saveSetAndSetCompleted(set.id, SetValues(durationSeconds = goal + random.nextInt(-5, 16)), true)
                        } else {
                            val min = exercise.target.repMin ?: 8; val max = exercise.target.repMax ?: 12
                            // Repetições caem um pouco nas últimas séries; semana nova de carga começa no mínimo.
                            val reps = (max - setIndex - (if (week % 2 == 0L) 1 else 0) + random.nextInt(-1, 2)).coerceIn(min - 1, max)
                            sessions.saveSetAndSetCompleted(set.id, SetValues(weight, reps), true)
                        }
                    }
                }
                clock.now = clock.now.plusSeconds(120)
                check(sessions.finishSession(draft.id) == FinishSessionResult.Finished)
            }
            val token = UUID.randomUUID().toString()
            val file = engine.export(token, BackupMode.FULL)
            File(out).apply { parentFile?.mkdirs() }.also { file.copyTo(it, overwrite = true) }
            println("DEMO: ${days.size} treinos de ${days.first()} a ${days.last()} -> $out")
            file.delete()
        } finally {
            db.close(); context.deleteDatabase(name); scope.cancel()
            File(context.filesDir, "$name.preferences_pb").delete()
        }
    }
}
