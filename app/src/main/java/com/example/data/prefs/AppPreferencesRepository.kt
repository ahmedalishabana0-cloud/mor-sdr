package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "moresdr_settings")

enum class SubscriptionTier {
    FREE,
    TRIAL,
    PRO_MONTHLY
}

data class AppSettings(
    val language: String = "en",
    val darkTheme: Boolean = false,
    val coordinateSystem: String = "UTM",
    val distanceUnit: String = "Meters",
    val elevationUnit: String = "Meters",
    val angleUnit: String = "DMS",
    val decimalPrecision: Int = 3,
    val defaultPrismHeight: Double = 1.55,
    val defaultScaleFactor: Double = 1.0,
    val activeProjectId: Long = 1L,
    val soundEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val welcomePlayed: Boolean = false,
    val subscriptionTier: SubscriptionTier = SubscriptionTier.FREE,
    val trialStartedAt: Long = 0L,
    val subscriptionExpiresAt: Long = 0L,
    val devAreaEnabled: Boolean = false,
    val sketchUpUnlocked: Boolean = false
) {
    val isProActive: Boolean
        get() {
            val now = System.currentTimeMillis()
            return when (subscriptionTier) {
                SubscriptionTier.PRO_MONTHLY -> subscriptionExpiresAt > now
                SubscriptionTier.TRIAL -> trialStartedAt > 0L && (now - trialStartedAt) < THREE_DAYS_MS
                SubscriptionTier.FREE -> false
            }
        }

    val trialRemainingDays: Int
        get() {
            if (subscriptionTier != SubscriptionTier.TRIAL || trialStartedAt <= 0L) return 0
            val rem = THREE_DAYS_MS - (System.currentTimeMillis() - trialStartedAt)
            return if (rem <= 0L) 0 else ((rem + ONE_DAY_MS - 1) / ONE_DAY_MS).toInt()
        }

    companion object {
        const val ONE_DAY_MS = 24L * 60L * 60L * 1000L
        const val THREE_DAYS_MS = 3L * ONE_DAY_MS
    }
}

class AppPreferencesRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("language")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val COORD_SYS = stringPreferencesKey("coordinate_system")
        val DIST_UNIT = stringPreferencesKey("distance_unit")
        val ELEV_UNIT = stringPreferencesKey("elevation_unit")
        val ANGLE_UNIT = stringPreferencesKey("angle_unit")
        val PRECISION = intPreferencesKey("decimal_precision")
        val PRISM_HEIGHT = doublePreferencesKey("default_prism_height")
        val SCALE_FACTOR = doublePreferencesKey("default_scale_factor")
        val ACTIVE_PROJECT_ID = longPreferencesKey("active_project_id")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val WELCOME_PLAYED = booleanPreferencesKey("welcome_played")
        val SUB_TIER = stringPreferencesKey("subscription_tier")
        val TRIAL_START = longPreferencesKey("trial_started_at")
        val SUB_EXPIRY = longPreferencesKey("subscription_expires_at")
        val DEV_AREA = booleanPreferencesKey("dev_area_enabled")
        val SKETCHUP_HASH_TOKEN = stringPreferencesKey("sketchup_activation_token")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { p ->
        val tierName = p[Keys.SUB_TIER] ?: SubscriptionTier.FREE.name
        val tier = runCatching { SubscriptionTier.valueOf(tierName) }.getOrDefault(SubscriptionTier.FREE)
        val storedToken = p[Keys.SKETCHUP_HASH_TOKEN] ?: ""
        AppSettings(
            language = p[Keys.LANGUAGE] ?: "en",
            darkTheme = p[Keys.DARK_THEME] ?: false,
            coordinateSystem = p[Keys.COORD_SYS] ?: "UTM",
            distanceUnit = p[Keys.DIST_UNIT] ?: "Meters",
            elevationUnit = p[Keys.ELEV_UNIT] ?: "Meters",
            angleUnit = p[Keys.ANGLE_UNIT] ?: "DMS",
            decimalPrecision = p[Keys.PRECISION] ?: 3,
            defaultPrismHeight = p[Keys.PRISM_HEIGHT] ?: 1.55,
            defaultScaleFactor = p[Keys.SCALE_FACTOR] ?: 1.0,
            activeProjectId = p[Keys.ACTIVE_PROJECT_ID] ?: 1L,
            soundEnabled = p[Keys.SOUND_ENABLED] ?: true,
            notificationsEnabled = p[Keys.NOTIFICATIONS_ENABLED] ?: true,
            welcomePlayed = p[Keys.WELCOME_PLAYED] ?: false,
            subscriptionTier = tier,
            trialStartedAt = p[Keys.TRIAL_START] ?: 0L,
            subscriptionExpiresAt = p[Keys.SUB_EXPIRY] ?: 0L,
            devAreaEnabled = p[Keys.DEV_AREA] ?: false,
            sketchUpUnlocked = storedToken == EXPECTED_SKETCHUP_SHA256
        )
    }

    suspend fun setLanguage(lang: String) = context.dataStore.edit { it[Keys.LANGUAGE] = lang }
    suspend fun setDarkTheme(dark: Boolean) = context.dataStore.edit { it[Keys.DARK_THEME] = dark }
    suspend fun setCoordinateSystem(sys: String) = context.dataStore.edit { it[Keys.COORD_SYS] = sys }
    suspend fun setDistanceUnit(unit: String) = context.dataStore.edit { it[Keys.DIST_UNIT] = unit }
    suspend fun setElevationUnit(unit: String) = context.dataStore.edit { it[Keys.ELEV_UNIT] = unit }
    suspend fun setAngleUnit(unit: String) = context.dataStore.edit { it[Keys.ANGLE_UNIT] = unit }
    suspend fun setPrecision(precision: Int) = context.dataStore.edit { it[Keys.PRECISION] = precision.coerceIn(1, 6) }
    suspend fun setDefaultPrismHeight(h: Double) = context.dataStore.edit { it[Keys.PRISM_HEIGHT] = h }
    suspend fun setDefaultScaleFactor(sf: Double) = context.dataStore.edit { it[Keys.SCALE_FACTOR] = sf }
    suspend fun setActiveProjectId(id: Long) = context.dataStore.edit { it[Keys.ACTIVE_PROJECT_ID] = id }
    suspend fun setSoundEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.SOUND_ENABLED] = enabled }
    suspend fun setNotificationsEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    suspend fun markWelcomePlayed() = context.dataStore.edit { it[Keys.WELCOME_PLAYED] = true }
    suspend fun setDevAreaEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.DEV_AREA] = enabled }

    suspend fun startThreeDayTrial(): Boolean {
        var started = false
        context.dataStore.edit { prefs ->
            val alreadyUsed = (prefs[Keys.TRIAL_START] ?: 0L) > 0L
            if (!alreadyUsed) {
                prefs[Keys.TRIAL_START] = System.currentTimeMillis()
                prefs[Keys.SUB_TIER] = SubscriptionTier.TRIAL.name
                started = true
            }
        }
        return started
    }

    suspend fun applyVerifiedPlayPurchase(expiryTimestampMillis: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SUB_TIER] = SubscriptionTier.PRO_MONTHLY.name
            prefs[Keys.SUB_EXPIRY] = expiryTimestampMillis
        }
    }

    suspend fun revokeToFree() {
        context.dataStore.edit { prefs ->
            prefs[Keys.SUB_TIER] = SubscriptionTier.FREE.name
            prefs[Keys.SUB_EXPIRY] = 0L
        }
    }

    suspend fun verifyAndActivateSketchUp(rawDeveloperCode: String): Boolean {
        val hash = sha256(rawDeveloperCode.trim())
        return if (hash == EXPECTED_SKETCHUP_SHA256) {
            context.dataStore.edit { prefs ->
                prefs[Keys.SKETCHUP_HASH_TOKEN] = hash
                prefs[Keys.DEV_AREA] = true
            }
            true
        } else {
            false
        }
    }

    suspend fun lockSketchUp() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.SKETCHUP_HASH_TOKEN)
        }
    }

    companion object {
        // SHA-256 of developer activation code "SHABANA-3D-2026"
        private const val EXPECTED_SKETCHUP_SHA256 =
            "9f39bc2d42ef1e42a4b8b8cd95239c1b9769d334f679fc35877b76eb2d44e1d1"

        fun sha256(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
