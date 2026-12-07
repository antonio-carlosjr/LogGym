package com.loggym.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.loggym.domain.backup.PersistenceCoordinator
import com.loggym.domain.repository.DraftTimerRecord
import com.loggym.domain.repository.DraftTimerStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

private val Context.draftTimerDataStore: DataStore<Preferences> by preferencesDataStore(name = "draft_session_timer")

/**
 * Persistência local exclusiva do cronômetro da sessão em rascunho.
 * Isolada de `user_preferences`, sem migração do Room e fora do formato de Backup v2.
 */
class DataStoreDraftTimerStore(
    private val store: DataStore<Preferences>,
    private val coordinator: PersistenceCoordinator = PersistenceCoordinator(),
    private val fallbackScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : DraftTimerStore {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        coordinator: PersistenceCoordinator = PersistenceCoordinator(),
    ) : this(context.draftTimerDataStore, coordinator)

    private val sessionIdKey = longPreferencesKey("session_id")
    private val startedAtMillisKey = longPreferencesKey("started_at_millis")
    private val accumulatedMillisKey = longPreferencesKey("accumulated_millis")
    private val activeSinceMillisKey = longPreferencesKey("active_since_millis")

    override suspend fun read(): DraftTimerRecord? = store.data.first().toRecord()

    override suspend fun ensureActive(
        sessionId: Long,
        startedAtMillis: Long,
        nowMillis: Long,
    ): DraftTimerRecord = coordinator.write {
        var result: DraftTimerRecord? = null
        store.edit { prefs ->
            val existing = prefs.toRecord()
            val next = when {
                existing != null && existing.matches(sessionId, startedAtMillis) && existing.activeSinceMillis != null ->
                    existing
                existing != null && existing.matches(sessionId, startedAtMillis) ->
                    existing.copy(activeSinceMillis = nowMillis)
                else ->
                    DraftTimerRecord(
                        sessionId = sessionId,
                        startedAtMillis = startedAtMillis,
                        accumulatedMillis = 0L,
                        activeSinceMillis = nowMillis,
                    )
            }
            if (next != existing) {
                prefs[sessionIdKey] = next.sessionId
                prefs[startedAtMillisKey] = next.startedAtMillis
                prefs[accumulatedMillisKey] = next.accumulatedMillis
                val activeSince = next.activeSinceMillis
                if (activeSince != null) prefs[activeSinceMillisKey] = activeSince else prefs.remove(activeSinceMillisKey)
            }
            result = next
        }
        requireNotNull(result)
    }

    override suspend fun pause(
        sessionId: Long,
        startedAtMillis: Long,
        nowMillis: Long,
    ): DraftTimerRecord? = coordinator.write {
        var result: DraftTimerRecord? = null
        store.edit { prefs ->
            val existing = prefs.toRecord()
            if (existing == null) {
                result = null
                return@edit
            }
            if (!existing.matches(sessionId, startedAtMillis)) {
                result = existing
                return@edit
            }
            val activeSince = existing.activeSinceMillis
            if (activeSince == null) {
                result = existing
                return@edit
            }
            val delta = (nowMillis - activeSince).coerceAtLeast(0L)
            val paused = existing.copy(
                accumulatedMillis = existing.accumulatedMillis.coerceAtLeast(0L) + delta,
                activeSinceMillis = null,
            )
            prefs[sessionIdKey] = paused.sessionId
            prefs[startedAtMillisKey] = paused.startedAtMillis
            prefs[accumulatedMillisKey] = paused.accumulatedMillis
            prefs.remove(activeSinceMillisKey)
            result = paused
        }
        result
    }

    override fun pauseAsync(sessionId: Long, startedAtMillis: Long, nowMillis: Long) {
        fallbackScope.launch {
            runCatching { pause(sessionId, startedAtMillis, nowMillis) }
        }
    }

    override suspend fun clearForSession(sessionId: Long) = coordinator.write {
        store.edit { prefs ->
            if (prefs[sessionIdKey] == sessionId) {
                prefs.clear()
            }
        }
        Unit
    }

    override suspend fun clearAll() = coordinator.write {
        store.edit { it.clear() }
        Unit
    }

    private fun Preferences.toRecord(): DraftTimerRecord? {
        val sessionId = this[sessionIdKey] ?: return null
        val startedAtMillis = this[startedAtMillisKey] ?: return null
        val accumulatedMillis = this[accumulatedMillisKey]?.coerceAtLeast(0L) ?: return null
        val activeSinceMillis = this[activeSinceMillisKey]
        return DraftTimerRecord(
            sessionId = sessionId,
            startedAtMillis = startedAtMillis,
            accumulatedMillis = accumulatedMillis,
            activeSinceMillis = activeSinceMillis,
        )
    }
}
