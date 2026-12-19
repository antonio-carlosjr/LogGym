package com.loggym.data.backup

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.loggym.domain.backup.BackupMode
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
class BackupFormatTest {
    private fun header(mode: BackupMode = BackupMode.FULL) = BackupHeader(mode = mode, createdAt = 1000,
        catalog = BackupFormat.catalog, floors = BackupFormat.tables.associateWith { 100L }, preferences = BackupPreferences("dark", false))
    private fun encode(mode: BackupMode = BackupMode.FULL, rows: Sequence<BackupRow> = emptySequence()) = ByteArrayOutputStream().also { BackupFormat.write(it, header(mode), rows) }.toByteArray()
    private fun read(bytes: ByteArray) = BackupFormat.read(bytes.inputStream(), header = {}, row = {})
    @Test fun roundTripPreservesMetadataAndZeroNullAndUnicode() {
        val row = BackupRow("session_sets", buildJsonObject { put("weight_kg", 0.0); put("reps", 0); put("duration_seconds", JsonNull); put("name", "Execução 🏋") })
        var restored: BackupRow? = null
        val metadata = BackupFormat.read(encode(rows = sequenceOf(row)).inputStream(), header = {}, row = { restored = it })
        assertEquals(header(), metadata); assertEquals(row, restored)
    }
    @Test fun bothModalitiesRoundTrip() { BackupMode.entries.forEach { assertEquals(it, read(encode(it)).mode) } }
    @Test fun publicV1IsRejectedAndOnlyPrivateUndoCanUseLegacyPreferences() {
        val legacy = rewriteBackupHeader(encode(), ::s5Header)
        assertTrue(runCatching { read(legacy) }.exceptionOrNull() is IncompatibleBackupVersion)
        val undo = rewriteBackupHeader(legacy) { JsonObject(it + ("magic" to JsonPrimitive("LOGGYM_UNDO")) + ("previousOnboarding" to JsonPrimitive(true))) }
        val restored = BackupFormat.read(undo.inputStream(), internal = true, header = {}, row = {})
        assertFalse(restored.preferences.autoCompleteEnabled)
        assertTrue(runCatching { read(undo) }.isFailure)
    }
    @Test fun v2PersistsBothAutomaticPreferenceValuesAndRequiresTheField() {
        for (enabled in listOf(false, true)) {
            val bytes = rewriteBackupHeader(encode()) { h -> JsonObject(h + ("preferences" to
                JsonObject(h.getValue("preferences").jsonObject + ("autoCompleteEnabled" to JsonPrimitive(enabled))))) }
            assertEquals(BackupFormat.VERSION, read(bytes).version)
            assertEquals(enabled, read(bytes).preferences.autoCompleteEnabled)
        }
        val missing = rewriteBackupHeader(encode()) { h -> JsonObject(h + ("preferences" to
            JsonObject(h.getValue("preferences").jsonObject - "autoCompleteEnabled"))) }
        assertTrue(runCatching { read(missing) }.isFailure)
    }
    @Test fun rejectsUnknownVersionAndCatalog() {
        val bytes = encode().toString(Charsets.UTF_8)
        for (bad in listOf(bytes.replace("\"version\":${BackupFormat.VERSION}", "\"version\":${BackupFormat.VERSION + 1}"), bytes.replace(BackupFormat.catalog, "unknown")))
            assertTrue(runCatching { read(bad.toByteArray()) }.isFailure)
    }
    /** S16: o hash do catálogo original (v1) é imutável, e arquivos com ele continuam aceitos. */
    @Test fun catalogIsVersionedAndLegacyHashStaysStable() {
        assertEquals("adf8dd2672b6058798d707591396832b9de88ee5e81869620f49797921bc694a", BackupFormat.catalogHash(1))
        assertEquals(1, BackupFormat.catalogVersionOf(BackupFormat.catalogHash(1)))
        assertEquals(com.loggym.data.seed.NativeExercises.CATALOG_VERSION, BackupFormat.catalogVersionOf(BackupFormat.catalog))
        val legacy = encode().toString(Charsets.UTF_8).replace(BackupFormat.catalog, BackupFormat.catalogHash(1))
        assertEquals(BackupFormat.catalogHash(1), read(rewriteBackupHeader(legacy.toByteArray()) { it }).catalog)
    }
    /** S15: arquivos v2 continuam importáveis; as linhas carregam a versão de origem para receber defaults. */
    @Test fun v2RemainsReadableAndRowsCarryTheirSourceVersion() {
        val row = BackupRow("plans", buildJsonObject { put("id", 1) })
        val v2 = rewriteBackupHeader(encode(rows = sequenceOf(row))) { JsonObject(it + ("version" to JsonPrimitive(2))) }
        var restored: BackupRow? = null
        assertEquals(2, BackupFormat.read(v2.inputStream(), header = {}, row = { restored = it }).version)
        assertEquals(2, restored!!.version)
        assertEquals(BackupFormat.VERSION, header().version)
    }
    @Test fun requiresFooterAndChecksumAndNoTrailingData() {
        val bytes = encode()
        assertTrue(runCatching { read(bytes.copyOf(bytes.size - 2)) }.isFailure)
        assertTrue(runCatching { read(bytes.toString(Charsets.UTF_8).substringBeforeLast("{\"recordType\":\"end\"").toByteArray()) }.isFailure)
        assertTrue(runCatching { read(bytes + "{}\n".toByteArray()) }.isFailure)
        assertTrue(runCatching { read(bytes.toString(Charsets.UTF_8).replace("\"createdAt\":1000", "\"createdAt\":2000").toByteArray()) }.isFailure)
    }
    @Test fun rejectsDuplicateKeysMissingFieldsAndWrongTypes() {
        val text = encode().toString(Charsets.UTF_8)
        listOf(text.replace("\"version\":${BackupFormat.VERSION}", "\"version\":${BackupFormat.VERSION},\"version\":${BackupFormat.VERSION}"),
            text.replace("\"magic\":\"LOGGYM_BACKUP\",", ""),
            text.replace("\"prefillEnabled\":false", "\"prefillEnabled\":\"false\""),
            text.replace(",\"autoCompleteEnabled\":false", ""),
            text.replace("\"autoCompleteEnabled\":false", "\"autoCompleteEnabled\":\"false\""),
            text.replace("\"theme\":\"dark\"", "\"theme\":\"pink\""),
            text.replace("\"floors\":{", "\"unknown\":1,\"floors\":{")).forEach {
            assertTrue(runCatching { read(it.toByteArray()) }.isFailure)
        }
    }
    @Test fun rejectsOversizedRecordAndMalformedUtf8() {
        assertTrue(runCatching { encode(rows = sequenceOf(BackupRow("exercises", buildJsonObject { put("description", "x".repeat(BackupFormat.MAX_LINE)) }))) }.isFailure)
        assertTrue(runCatching { read(byteArrayOf(0xc3.toByte(), 0x28, 10)) }.isFailure)
    }
    @Test fun rejectsSessionsInWithoutHistoryAndUnorderedTables() {
        assertTrue(runCatching { encode(BackupMode.WITHOUT_HISTORY, sequenceOf(BackupRow("sessions", buildJsonObject {}))) }.isFailure)
        assertTrue(runCatching { encode(rows = sequenceOf(BackupRow("plans", buildJsonObject {}), BackupRow("exercises", buildJsonObject {}))) }.isFailure)
    }
}
