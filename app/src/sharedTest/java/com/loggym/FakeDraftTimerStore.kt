package com.loggym

import com.loggym.domain.repository.DraftTimerRecord
import com.loggym.domain.repository.InMemoryDraftTimerStore

class FakeDraftTimerStore : InMemoryDraftTimerStore() {
    var ensureActiveCalls: Int = 0
        private set
    var pauseCalls: Int = 0
        private set
    var pauseAsyncCalls: Int = 0
        private set
    var clearForSessionCalls: MutableList<Long> = mutableListOf()
        private set
    var clearAllCalls: Int = 0
        private set

    override suspend fun ensureActive(sessionId: Long, startedAtMillis: Long, nowMillis: Long): DraftTimerRecord {
        ensureActiveCalls++
        return super.ensureActive(sessionId, startedAtMillis, nowMillis)
    }

    override suspend fun pause(sessionId: Long, startedAtMillis: Long, nowMillis: Long): DraftTimerRecord? {
        pauseCalls++
        return super.pause(sessionId, startedAtMillis, nowMillis)
    }

    override fun pauseAsync(sessionId: Long, startedAtMillis: Long, nowMillis: Long) {
        pauseAsyncCalls++
        super.pauseAsync(sessionId, startedAtMillis, nowMillis)
    }

    override suspend fun clearForSession(sessionId: Long) {
        clearForSessionCalls.add(sessionId)
        super.clearForSession(sessionId)
    }

    override suspend fun clearAll() {
        clearAllCalls++
        super.clearAll()
    }
}
