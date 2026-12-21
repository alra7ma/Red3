package com.example.vip

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.vipRunArchiveDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "vip_run_archive")

data class VipArchivedRun(
    val id: String,
    val timestampMs: Long,
    val sourceTitle: String,
    val sourceUrl: String,
    val rawOccurrencesCount: Int,
    val uniqueCount: Int,
    val acceptedCount: Int,
    val group1Count: Int,
    val group2Count: Int,
    val group3Count: Int,
    val acceptedNumbers: List<String>,
    val topGroup1Numbers: List<String>,
    val isAutoSnapshot: Boolean = false,
    val isFirstAfterIncrease: Boolean = false,
)

object VipRunArchiveSerializer {
    const val MAX_ARCHIVED_RUNS = 20

    fun decodeList(rawJson: String?): List<VipArchivedRun> {
        if (rawJson.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(rawJson)
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val id = obj.optString("id").ifBlank { continue }
                    val acceptedArr = obj.optJSONArray("acceptedNumbers")
                    val acceptedList = if (acceptedArr != null) {
                        List(acceptedArr.length()) { idx -> acceptedArr.optString(idx) }
                            .filter { it.length == 11 && it.startsWith("010") }
                    } else {
                        emptyList()
                    }
                    val g1Arr = obj.optJSONArray("topGroup1Numbers")
                    val g1List = if (g1Arr != null) {
                        List(g1Arr.length()) { idx -> g1Arr.optString(idx) }
                            .filter { it.length == 11 && it.startsWith("010") }
                    } else {
                        emptyList()
                    }
                    add(
                        VipArchivedRun(
                            id = id,
                            timestampMs = obj.optLong("timestampMs", 0L),
                            sourceTitle = obj.optString("sourceTitle", "جولة فرز"),
                            sourceUrl = obj.optString("sourceUrl", ""),
                            rawOccurrencesCount = obj.optInt("rawOccurrencesCount", 0),
                            uniqueCount = obj.optInt("uniqueCount", 0),
                            acceptedCount = obj.optInt("acceptedCount", acceptedList.size),
                            group1Count = obj.optInt("group1Count", 0),
                            group2Count = obj.optInt("group2Count", 0),
                            group3Count = obj.optInt("group3Count", 0),
                            acceptedNumbers = acceptedList,
                            topGroup1Numbers = g1List,
                            isAutoSnapshot = obj.optBoolean("isAutoSnapshot", false),
                            isFirstAfterIncrease = obj.optBoolean("isFirstAfterIncrease", false),
                        )
                    )
                }
            }.sortedByDescending { it.timestampMs }
        }.getOrElse { emptyList() }
    }

    fun encodeList(
        runs: List<VipArchivedRun>,
        maxCount: Int? = MAX_ARCHIVED_RUNS,
    ): String {
        val array = JSONArray()
        val list = if (maxCount != null) {
            runs.groupBy { normalizeVipSourceUrl(it.sourceUrl) }
                .values
                .flatMap { group -> group.sortedByDescending { it.timestampMs }.take(maxCount) }
                .sortedByDescending { it.timestampMs }
        } else {
            runs
        }
        for (run in list) {
            val obj = JSONObject()
                .put("id", run.id)
                .put("timestampMs", run.timestampMs)
                .put("sourceTitle", run.sourceTitle)
                .put("sourceUrl", run.sourceUrl)
                .put("rawOccurrencesCount", run.rawOccurrencesCount)
                .put("uniqueCount", run.uniqueCount)
                .put("acceptedCount", run.acceptedCount)
                .put("group1Count", run.group1Count)
                .put("group2Count", run.group2Count)
                .put("group3Count", run.group3Count)
                .put("isAutoSnapshot", run.isAutoSnapshot)
                .put("isFirstAfterIncrease", run.isFirstAfterIncrease)

            val acceptedJson = JSONArray()
            for (n in run.acceptedNumbers) acceptedJson.put(n)
            obj.put("acceptedNumbers", acceptedJson)

            val g1Json = JSONArray()
            for (n in run.topGroup1Numbers) g1Json.put(n)
            obj.put("topGroup1Numbers", g1Json)

            array.put(obj)
        }
        return array.toString()
    }

    fun buildRunFromResult(
        result: VipAnalysisResult,
        sourceTitle: String,
        sourceUrl: String,
        isAutoSnapshot: Boolean,
        isFirstAfterIncrease: Boolean = false,
    ): VipArchivedRun {
        val accepted = result.analyzedNumbers.filter { it.isAccepted }
        val g1 = accepted.filter { it.primaryGroup == ClassificationGroup.GROUP_1 }
        val g2 = accepted.count { it.primaryGroup == ClassificationGroup.GROUP_2 }
        val g3 = accepted.count { it.primaryGroup == ClassificationGroup.GROUP_3 }
        return VipArchivedRun(
            id = UUID.randomUUID().toString(),
            timestampMs = result.analyzedAtMs,
            sourceTitle = sourceTitle.ifBlank { "جولة فرز" },
            sourceUrl = sourceUrl,
            rawOccurrencesCount = result.extraction.rawOccurrences.size,
            uniqueCount = result.analyzedNumbers.size,
            acceptedCount = accepted.size,
            group1Count = g1.size,
            group2Count = g2,
            group3Count = g3,
            acceptedNumbers = accepted.map { it.number },
            topGroup1Numbers = g1.take(10).map { it.number },
            isAutoSnapshot = isAutoSnapshot,
            isFirstAfterIncrease = isFirstAfterIncrease,
        )
    }

    /**
     * #3: Computes newly arrived accepted numbers relative to a previous run.
     */
    fun computeNewDropSet(
        currentAccepted: Set<String>,
        previousAccepted: Set<String>,
    ): Set<String> {
        if (previousAccepted.isEmpty() || currentAccepted.isEmpty()) return emptySet()
        return currentAccepted.filterTo(LinkedHashSet()) { it !in previousAccepted }
    }

    fun findComparisonBaselineRun(
        runs: List<VipArchivedRun>,
        currentRunId: String?,
        sourceUrl: String? = null,
    ): VipArchivedRun? {
        val candidates = if (!sourceUrl.isNullOrBlank()) {
            val normalizedTarget = normalizeVipSourceUrl(sourceUrl)
            runs.filter {
                it.id != currentRunId &&
                    normalizeVipSourceUrl(it.sourceUrl) == normalizedTarget
            }
        } else {
            runs.filter { it.id != currentRunId }
        }
        return candidates.firstOrNull { it.acceptedNumbers.isNotEmpty() }
    }

    fun findFirstRunIdsAfterIncrease(
        runs: List<VipArchivedRun>,
        surgeTimestampsMs: List<Long>,
    ): Set<String> {
        if (runs.isEmpty()) return emptySet()
        val result = LinkedHashSet<String>()
        for (run in runs) {
            if (run.isFirstAfterIncrease) {
                result.add(run.id)
            }
        }
        if (surgeTimestampsMs.isEmpty()) return result
        val sortedSurges = surgeTimestampsMs.distinct().sorted()
        val sortedRunsAsc = runs.sortedBy { it.timestampMs }
        for (i in sortedSurges.indices) {
            val surgeTs = sortedSurges[i]
            val nextSurgeTs = if (i + 1 < sortedSurges.size) sortedSurges[i + 1] else Long.MAX_VALUE
            val runsInWindow = sortedRunsAsc.filter {
                it.timestampMs >= surgeTs && it.timestampMs < nextSurgeTs
            }
            if (runsInWindow.isEmpty()) continue
            if (runsInWindow.none { it.isFirstAfterIncrease }) {
                result.add(runsInWindow.first().id)
            }
        }
        return result
    }

    fun shouldMarkNewRunAsFirstAfterIncrease(
        existingRunsForSource: List<VipArchivedRun>,
        surgeTimestampsMs: List<Long>,
        newRunTimestampMs: Long,
    ): Boolean {
        val latestSurge = surgeTimestampsMs.filter { it <= newRunTimestampMs }.maxOrNull()
            ?: return false
        return existingRunsForSource.none {
            it.timestampMs >= latestSurge && it.timestampMs <= newRunTimestampMs
        }
    }
}

class VipRunArchiveStore(context: Context) {
    private object Keys {
        val RUNS_JSON = stringPreferencesKey("runs_json")
    }

    private val dataStore = context.applicationContext.vipRunArchiveDataStore

    val runsFlow: Flow<List<VipArchivedRun>> = dataStore.data.map { prefs ->
        val decrypted = com.example.util.SecurePrefsCrypto.decrypt(prefs[Keys.RUNS_JSON].orEmpty())
        VipRunArchiveSerializer.decodeList(decrypted)
    }

    suspend fun getAllOnce(): List<VipArchivedRun> = runsFlow.first()

    suspend fun replaceAll(runs: List<VipArchivedRun>) {
        dataStore.edit { prefs ->
            if (runs.isEmpty()) {
                prefs.remove(Keys.RUNS_JSON)
            } else {
                prefs[Keys.RUNS_JSON] =
                    com.example.util.SecurePrefsCrypto.encrypt(VipRunArchiveSerializer.encodeList(runs))
            }
        }
    }

    suspend fun saveRun(
        result: VipAnalysisResult,
        sourceTitle: String,
        sourceUrl: String,
        isAutoSnapshot: Boolean = false,
        isFirstAfterIncrease: Boolean = false,
    ): VipArchivedRun {
        val newRun = VipRunArchiveSerializer.buildRunFromResult(
            result = result,
            sourceTitle = sourceTitle,
            sourceUrl = sourceUrl,
            isAutoSnapshot = isAutoSnapshot,
            isFirstAfterIncrease = isFirstAfterIncrease,
        )
        dataStore.edit { prefs ->
            val decrypted = com.example.util.SecurePrefsCrypto.decrypt(prefs[Keys.RUNS_JSON].orEmpty())
            val current = VipRunArchiveSerializer.decodeList(decrypted)
            val updated = listOf(newRun) + current
            prefs[Keys.RUNS_JSON] =
                com.example.util.SecurePrefsCrypto.encrypt(VipRunArchiveSerializer.encodeList(updated))
        }
        return newRun
    }

    suspend fun deleteRun(runId: String) {
        dataStore.edit { prefs ->
            val decrypted = com.example.util.SecurePrefsCrypto.decrypt(prefs[Keys.RUNS_JSON].orEmpty())
            val current = VipRunArchiveSerializer.decodeList(decrypted)
            prefs[Keys.RUNS_JSON] = com.example.util.SecurePrefsCrypto.encrypt(
                VipRunArchiveSerializer.encodeList(
                    current.filterNot { it.id == runId }
                )
            )
        }
    }

    suspend fun clearAllForSource(sourceUrl: String) {
        val normalizedTarget = normalizeVipSourceUrl(sourceUrl)
        dataStore.edit { prefs ->
            val decrypted = com.example.util.SecurePrefsCrypto.decrypt(prefs[Keys.RUNS_JSON].orEmpty())
            val remaining = VipRunArchiveSerializer.decodeList(decrypted)
                .filterNot { normalizeVipSourceUrl(it.sourceUrl) == normalizedTarget }
            if (remaining.isEmpty()) {
                prefs.remove(Keys.RUNS_JSON)
            } else {
                prefs[Keys.RUNS_JSON] =
                    com.example.util.SecurePrefsCrypto.encrypt(VipRunArchiveSerializer.encodeList(remaining))
            }
        }
    }

    suspend fun clearAll() {
        dataStore.edit { prefs ->
            prefs.remove(Keys.RUNS_JSON)
        }
    }

    suspend fun loadArchivedResult(run: VipArchivedRun): VipAnalysisResult {
        // Reconstruct full spec-accurate result offline from archived accepted numbers
        val html = buildString {
            for (n in run.acceptedNumbers) {
                append("<p>").append(n).append("</p>\n")
            }
        }
        return SpecAnalyzer.analyzeHtmlFast(html).copy(analyzedAtMs = run.timestampMs)
    }
}
