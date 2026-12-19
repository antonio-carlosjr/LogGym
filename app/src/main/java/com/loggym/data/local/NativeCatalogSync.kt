package com.loggym.data.local

import androidx.sqlite.db.SupportSQLiteDatabase
import com.loggym.data.seed.NativeExercises
import com.loggym.domain.logic.ExerciseNames

/**
 * S16: mantém os exercícios nativos alinhados ao catálogo vigente em bancos que já existiam (o seed antigo só rodava
 * no `onCreate`). Idempotente; não toca em personalizados nem em observações do usuário:
 * - insere nativos que faltam (inclusive após restaurar backup de catálogo anterior), exceto quando o nome já é usado
 *   por um exercício personalizado — o nome do usuário prevalece e o nativo novo fica de fora;
 * - alinha "unilateral" dos nativos ao catálogo. O tipo de registro de um nativo existente nunca muda;
 * - 0.6.1: treinos já feitos acompanham o "unilateral" do exercício de origem (volume e histórico).
 */
object NativeCatalogSync {
    fun sync(db: SupportSQLiteDatabase) {
        val takenNames = HashSet<String>()
        val presentKeys = HashSet<String>()
        db.query("SELECT name, native_key FROM exercises").use { c ->
            while (c.moveToNext()) {
                takenNames += ExerciseNames.comparisonKey(c.getString(0))
                if (!c.isNull(1)) presentKeys += c.getString(1)
            }
        }
        NativeExercises.all.forEach { native ->
            if (native.key !in presentKeys && ExerciseNames.comparisonKey(native.name) !in takenNames) {
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO exercises (name, muscle_groups, description, is_custom, native_key, tracking_type, is_unilateral)
                    VALUES (?, ?, ?, 0, ?, ?, ?)
                    """.trimIndent(),
                    arrayOf<Any?>(native.name, Converters.encodeMuscleGroups(native.muscleGroups), native.description,
                        native.key, native.trackingType.key, if (native.isUnilateral) 1 else 0),
                )
            }
            db.execSQL(
                "UPDATE exercises SET is_unilateral = ? WHERE native_key = ? AND is_custom = 0 AND is_unilateral <> ?",
                arrayOf<Any?>(if (native.isUnilateral) 1 else 0, native.key, if (native.isUnilateral) 1 else 0),
            )
        }
        db.execSQL(
            """
            UPDATE session_exercises SET is_unilateral =
                (SELECT e.is_unilateral FROM exercises e WHERE e.id = session_exercises.exercise_id)
            WHERE is_unilateral <> (SELECT e.is_unilateral FROM exercises e WHERE e.id = session_exercises.exercise_id)
            """.trimIndent(),
        )
    }
}
