package com.loggym.domain.repository

/**
 * Estado local do cronômetro ativo de um rascunho em andamento.
 *
 * Mantido em DataStore dedicado (`draft_session_timer`), fora do Room e fora do Backup v2:
 * - `accumulatedMillis`: tempo total já acumulado em períodos anteriores na tela de execução.
 * - `activeSinceMillis`: instante em que a contabilização atual começou; `null` quando pausado
 *   por navegação para outra tela/aba do aplicativo.
 */
data class DraftTimerRecord(
    val sessionId: Long,
    val startedAtMillis: Long,
    val accumulatedMillis: Long,
    val activeSinceMillis: Long?,
) {
    fun matches(sessionId: Long, startedAtMillis: Long): Boolean =
        this.sessionId == sessionId && this.startedAtMillis == startedAtMillis

    fun elapsedMillis(nowMillis: Long): Long {
        val activeDelta = activeSinceMillis?.let { (nowMillis - it).coerceAtLeast(0L) } ?: 0L
        return (accumulatedMillis.coerceAtLeast(0L) + activeDelta).coerceAtLeast(0L)
    }

    fun elapsedSeconds(nowMillis: Long): Long = elapsedMillis(nowMillis) / 1_000L
}

interface DraftTimerStore {
    suspend fun read(): DraftTimerRecord?

    /**
     * Garante estado ativo para o rascunho `(sessionId, startedAtMillis)`:
     * - Se já existir registro correspondente e ativo (`activeSinceMillis != null`), preserva-o intacto
     *   (recriação de Activity, retorno de segundo plano ou morte do processo enquanto ativo).
     * - Se existir registro correspondente pausado (`activeSinceMillis == null`), retoma preservando
     *   `accumulatedMillis` e gravando `activeSinceMillis = nowMillis`.
     * - Se não existir registro ou pertencer a outra sessão, inicia com `accumulatedMillis = 0L`
     *   e `activeSinceMillis = nowMillis`.
     */
    suspend fun ensureActive(sessionId: Long, startedAtMillis: Long, nowMillis: Long): DraftTimerRecord

    /**
     * Pausa de forma idempotente o cronômetro do rascunho correspondente:
     * se estiver ativo, soma `(nowMillis - activeSinceMillis).coerceAtLeast(0L)` em
     * `accumulatedMillis` e limpa `activeSinceMillis = null`.
     */
    suspend fun pause(sessionId: Long, startedAtMillis: Long, nowMillis: Long): DraftTimerRecord?

    /**
     * Fallback assíncrono para encerramento de ViewModel (`onCleared`) caso a rota seja removida
     * da pilha sem passagem prévia por `back()`.
     */
    fun pauseAsync(sessionId: Long, startedAtMillis: Long, nowMillis: Long)

    /** Remove o registro local apenas se pertencer à sessão informada. */
    suspend fun clearForSession(sessionId: Long)

    /** Remove incondicionalmente o registro local (ex.: restauração de backup confirmada). */
    suspend fun clearAll()
}

object NoOpDraftTimerStore : DraftTimerStore {
    override suspend fun read(): DraftTimerRecord? = null
    override suspend fun ensureActive(sessionId: Long, startedAtMillis: Long, nowMillis: Long): DraftTimerRecord =
        DraftTimerRecord(sessionId, startedAtMillis, 0L, nowMillis)
    override suspend fun pause(sessionId: Long, startedAtMillis: Long, nowMillis: Long): DraftTimerRecord? = null
    override fun pauseAsync(sessionId: Long, startedAtMillis: Long, nowMillis: Long) = Unit
    override suspend fun clearForSession(sessionId: Long) = Unit
    override suspend fun clearAll() = Unit
}

open class InMemoryDraftTimerStore : DraftTimerStore {
    private val lock = Any()
    @Volatile
    private var current: DraftTimerRecord? = null

    fun currentRecord(): DraftTimerRecord? = synchronized(lock) { current }

    override suspend fun read(): DraftTimerRecord? = synchronized(lock) { current }

    override suspend fun ensureActive(sessionId: Long, startedAtMillis: Long, nowMillis: Long): DraftTimerRecord =
        synchronized(lock) {
            val existing = current
            val next = when {
                existing != null && existing.matches(sessionId, startedAtMillis) && existing.activeSinceMillis != null ->
                    existing
                existing != null && existing.matches(sessionId, startedAtMillis) ->
                    existing.copy(activeSinceMillis = nowMillis)
                else ->
                    DraftTimerRecord(sessionId, startedAtMillis, 0L, nowMillis)
            }
            current = next
            next
        }

    override suspend fun pause(sessionId: Long, startedAtMillis: Long, nowMillis: Long): DraftTimerRecord? =
        synchronized(lock) {
            pauseLocked(sessionId, startedAtMillis, nowMillis)
        }

    override fun pauseAsync(sessionId: Long, startedAtMillis: Long, nowMillis: Long) {
        synchronized(lock) {
            pauseLocked(sessionId, startedAtMillis, nowMillis)
        }
    }

    private fun pauseLocked(sessionId: Long, startedAtMillis: Long, nowMillis: Long): DraftTimerRecord? {
        val existing = current ?: return null
        if (!existing.matches(sessionId, startedAtMillis)) return existing
        val activeSince = existing.activeSinceMillis ?: return existing
        val delta = (nowMillis - activeSince).coerceAtLeast(0L)
        val paused = existing.copy(
            accumulatedMillis = existing.accumulatedMillis.coerceAtLeast(0L) + delta,
            activeSinceMillis = null,
        )
        current = paused
        return paused
    }

    override suspend fun clearForSession(sessionId: Long) {
        synchronized(lock) {
            if (current?.sessionId == sessionId) current = null
        }
    }

    override suspend fun clearAll() {
        synchronized(lock) { current = null }
    }
}
