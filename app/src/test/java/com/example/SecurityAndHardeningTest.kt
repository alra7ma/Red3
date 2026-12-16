package com.example

import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteConstraintException
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.local.monitorDataStore
import com.example.model.ChangeDirection
import com.example.model.CheckoutAutofillProfile
import com.example.model.MonitorTarget
import com.example.util.InternalLaunchGuard
import com.example.util.InternalLaunchGuard.attachInternalToken
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityAndHardeningTest {

    @Test
    fun `internal launch guard blocks untrusted phishing URLs and non-https schemes`() {
        val spoofingIntent = Intent()

        assertNull(InternalLaunchGuard.sanitizeExternalNavigationUrl(spoofingIntent, "http://vodafone.com.eg"))
        assertNull(InternalLaunchGuard.sanitizeExternalNavigationUrl(spoofingIntent, "javascript:alert(1)"))
        assertNull(InternalLaunchGuard.sanitizeExternalNavigationUrl(spoofingIntent, "file:///etc/passwd"))
        assertNull(InternalLaunchGuard.sanitizeExternalNavigationUrl(spoofingIntent, "https://evil-vodafone.com/phish"))

        assertEquals(
            "https://eshop.vodafone.com.eg/shop/home",
            InternalLaunchGuard.sanitizeExternalNavigationUrl(
                spoofingIntent,
                "https://eshop.vodafone.com.eg/shop/home",
            ),
        )

        assertEquals(
            "https://stats.example.org/live",
            InternalLaunchGuard.sanitizeExternalNavigationUrl(
                spoofingIntent,
                "https://stats.example.org/live",
                knownCounterUrls = setOf("https://stats.example.org/live"),
            ),
        )

        val internalIntent = Intent().attachInternalToken()
        assertTrue(InternalLaunchGuard.hasValidInternalToken(internalIntent))
        assertNotNull(InternalLaunchGuard.sanitizeExternalNavigationUrl(internalIntent, "https://custom.domain/counter"))
        assertNull(InternalLaunchGuard.sanitizeExternalNavigationUrl(internalIntent, "javascript:alert(1)"))
    }

    @Test
    fun `settings data store refuses to overwrite profiles when decryption fails`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsDataStore(context)
        val corruptedPayload = "enc_gcm_v1:corrupted_ciphertext_payload"
        val profilesKey = stringPreferencesKey("checkout_profiles_json")

        assertFalse(settings.isCheckoutProfilesDecryptionFailed(preferencesOf()))
        assertFalse(settings.isCheckoutProfilesDecryptionFailed(preferencesOf(profilesKey to "[]")))
        assertTrue(settings.isCheckoutProfilesDecryptionFailed(preferencesOf(profilesKey to corruptedPayload)))

        context.monitorDataStore.edit { it[profilesKey] = corruptedPayload }

        val saveError = runCatching {
            settings.saveCheckoutProfileItem(
                CheckoutAutofillProfile(id = "p_new", fullName = "New User"),
            )
        }.exceptionOrNull()
        assertTrue(saveError is IllegalStateException)

        val deleteError = runCatching {
            settings.deleteCheckoutProfileItem("default")
        }.exceptionOrNull()
        assertTrue(deleteError is IllegalStateException)

        val storedAfter = context.monitorDataStore.data.first()[profilesKey]
        assertEquals(corruptedPayload, storedAfter)

        // Clean up DataStore key
        context.monitorDataStore.edit { it.remove(profilesKey) }
    }

    @Test
    fun `resetStats removes counter stat keys rather than writing zeroes`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsDataStore(context)
        val counterKey = MonitorTarget.KEY_RED

        settings.recordCheckSuccess(
            counterKey = counterKey,
            newCount = 42L,
            previousCount = 40L,
            delta = 2L,
            direction = ChangeDirection.INCREASED,
            rawText = "42",
            source = "DOM",
            timestampMs = 1_700_000_000_000L,
        )
        settings.resetStats(counterKey)

        val raw = context.monitorDataStore.data.first()
        assertNull(raw[longPreferencesKey("${counterKey}_last_known_count_l")])
        assertNull(raw[longPreferencesKey("${counterKey}_last_delta_l")])
        assertNull(raw[stringPreferencesKey("${counterKey}_last_direction")])

        val stats = settings.readCounterStats(raw, counterKey)
        assertNull(stats.lastKnownCount)
        assertEquals(0, stats.totalChecksCount)
    }

    @Test
    fun `room migration 5 to 6 deduplicates custom counters and enforces unique index`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_5_6_test.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(5) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS monitor_snapshots (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                monitorPreset TEXT NOT NULL,
                                counterKey TEXT NOT NULL,
                                timestampMs INTEGER NOT NULL,
                                previousCount INTEGER,
                                currentCount INTEGER,
                                delta INTEGER NOT NULL,
                                direction TEXT NOT NULL,
                                rawCounterText TEXT NOT NULL,
                                extractionSource TEXT NOT NULL,
                                errorMessage TEXT
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            "CREATE INDEX IF NOT EXISTS index_monitor_snapshots_counterKey_timestampMs ON monitor_snapshots(counterKey, timestampMs)"
                        )
                        db.execSQL(
                            "CREATE INDEX IF NOT EXISTS index_monitor_snapshots_timestampMs ON monitor_snapshots(timestampMs)"
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS custom_counters (
                                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                counterKey TEXT NOT NULL,
                                name TEXT NOT NULL,
                                url TEXT NOT NULL,
                                cssSelector TEXT NOT NULL,
                                includeInParallel INTEGER NOT NULL,
                                createdAtMs INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            "CREATE INDEX IF NOT EXISTS index_custom_counters_counterKey ON custom_counters(counterKey)"
                        )
                        db.execSQL(
                            "INSERT INTO custom_counters (id, counterKey, name, url, cssSelector, includeInParallel, createdAtMs) VALUES (1, 'CUSTOM_A', 'Original', 'https://a.example', '#a', 1, 1000)"
                        )
                        db.execSQL(
                            "INSERT INTO custom_counters (id, counterKey, name, url, cssSelector, includeInParallel, createdAtMs) VALUES (2, 'CUSTOM_A', 'Duplicate', 'https://dup.example', '#b', 1, 2000)"
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        val roomDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(AppDatabase.MIGRATION_5_6)
            .allowMainThreadQueries()
            .build()
        val all = roomDb.customCounterDao().getAllOnce()
        assertEquals(1, all.size)
        assertEquals(1L, all.first().id)
        assertEquals("Original", all.first().name)

        val duplicateInsertError = runCatching {
            roomDb.openHelper.writableDatabase.execSQL(
                "INSERT INTO custom_counters (counterKey, name, url, cssSelector, includeInParallel, createdAtMs) VALUES ('CUSTOM_A', 'Third', 'https://c.example', '#c', 1, 3000)"
            )
        }.exceptionOrNull()
        assertTrue(duplicateInsertError is SQLiteConstraintException)

        roomDb.close()
        context.deleteDatabase(dbName)
    }
}
