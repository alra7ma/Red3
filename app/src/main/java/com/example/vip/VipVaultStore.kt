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

private val Context.vipVaultDataStore: DataStore<Preferences> by
    preferencesDataStore(name = "vip_vault_store")

data class VipVaultEntry(
    val number: String,
    val note: String = "",
    val groupCode: String = "",
    val ruleCode: String = "",
    val savedAtMs: Long = System.currentTimeMillis(),
)

object VipVaultSerializer {

    fun serialize(entries: List<VipVaultEntry>): String {
        val arr = JSONArray()
        entries.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("number", entry.number)
                    put("note", entry.note)
                    put("groupCode", entry.groupCode)
                    put("ruleCode", entry.ruleCode)
                    put("savedAtMs", entry.savedAtMs)
                }
            )
        }
        return arr.toString()
    }

    fun parse(jsonText: String): List<VipVaultEntry> {
        if (jsonText.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(jsonText)
            val seen = HashSet<String>()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val number = obj.optString("number").filter { it.isDigit() }
                    if (number.length != 11 || !number.startsWith("010")) continue
                    if (!seen.add(number)) continue
                    add(
                        VipVaultEntry(
                            number = number,
                            note = obj.optString("note").trim(),
                            groupCode = obj.optString("groupCode").trim(),
                            ruleCode = obj.optString("ruleCode").trim(),
                            savedAtMs = obj.optLong("savedAtMs", System.currentTimeMillis()),
                        )
                    )
                }
            }.sortedByDescending { it.savedAtMs }
        }.getOrDefault(emptyList())
    }
}

class VipVaultStore(context: Context) {

    private object Keys {
        val VAULT_ENTRIES_JSON = stringPreferencesKey("vault_entries_json")
    }

    private val dataStore = context.applicationContext.vipVaultDataStore

    val entriesFlow: Flow<List<VipVaultEntry>> = dataStore.data.map { prefs ->
        val decrypted = com.example.util.SecurePrefsCrypto.decrypt(prefs[Keys.VAULT_ENTRIES_JSON].orEmpty())
        VipVaultSerializer.parse(decrypted)
    }

    suspend fun getAllOnce(): List<VipVaultEntry> = entriesFlow.first()

    suspend fun replaceAll(entries: List<VipVaultEntry>) {
        dataStore.edit { prefs ->
            if (entries.isEmpty()) {
                prefs.remove(Keys.VAULT_ENTRIES_JSON)
            } else {
                prefs[Keys.VAULT_ENTRIES_JSON] =
                    com.example.util.SecurePrefsCrypto.encrypt(VipVaultSerializer.serialize(entries))
            }
        }
    }

    suspend fun toggleNumber(
        number: String,
        groupCode: String = "",
        ruleCode: String = "",
    ): Boolean {
        val clean = number.filter { it.isDigit() }
        if (clean.length != 11 || !clean.startsWith("010")) return false
        var added = false
        dataStore.edit { prefs ->
            val decrypted = com.example.util.SecurePrefsCrypto.decrypt(prefs[Keys.VAULT_ENTRIES_JSON].orEmpty())
            val current = VipVaultSerializer.parse(decrypted)
                .toMutableList()
            val idx = current.indexOfFirst { it.number == clean }
            if (idx >= 0) {
                current.removeAt(idx)
                added = false
            } else {
                current.add(
                    0,
                    VipVaultEntry(
                        number = clean,
                        groupCode = groupCode,
                        ruleCode = ruleCode,
                        savedAtMs = System.currentTimeMillis(),
                    ),
                )
                added = true
            }
            prefs[Keys.VAULT_ENTRIES_JSON] =
                com.example.util.SecurePrefsCrypto.encrypt(VipVaultSerializer.serialize(current))
        }
        return added
    }

    suspend fun updateNote(number: String, note: String) {
        val clean = number.filter { it.isDigit() }
        dataStore.edit { prefs ->
            val decrypted = com.example.util.SecurePrefsCrypto.decrypt(prefs[Keys.VAULT_ENTRIES_JSON].orEmpty())
            val current = VipVaultSerializer.parse(decrypted)
                .toMutableList()
            val idx = current.indexOfFirst { it.number == clean }
            if (idx >= 0) {
                current[idx] = current[idx].copy(note = note.trim())
                prefs[Keys.VAULT_ENTRIES_JSON] =
                    com.example.util.SecurePrefsCrypto.encrypt(VipVaultSerializer.serialize(current))
            }
        }
    }

    suspend fun removeNumber(number: String) {
        val clean = number.filter { it.isDigit() }
        dataStore.edit { prefs ->
            val decrypted = com.example.util.SecurePrefsCrypto.decrypt(prefs[Keys.VAULT_ENTRIES_JSON].orEmpty())
            val next = VipVaultSerializer.parse(decrypted)
                .filterNot { it.number == clean }
            prefs[Keys.VAULT_ENTRIES_JSON] =
                com.example.util.SecurePrefsCrypto.encrypt(VipVaultSerializer.serialize(next))
        }
    }
}
