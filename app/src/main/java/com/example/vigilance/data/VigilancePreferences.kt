package com.example.vigilance.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VigilanceSettingsState(
    val globalWatchEnabled: Boolean = true,
    val notifyCriticalRecalls: Boolean = true,
    val notifySafetyAlerts: Boolean = true,
    val notifySupplyShortages: Boolean = true,
    val notifyPrescrireAvoid: Boolean = true,
    val notifyScientificSignals: Boolean = false,
    val onlyMyMedications: Boolean = false,
    val checkIntervalHours: Int = 6,
    val wifiOnlySync: Boolean = false,
    val batterySaverRespect: Boolean = true,
    val quietHoursEnabled: Boolean = true,
    val quietHoursStart: String = "22:00",
    val quietHoursEnd: String = "07:30",
    val lockscreenPrivateNotifications: Boolean = true,
    val activeFamilyProfileFilter: String = "Tous",
    val lastLocalSyncAtMs: Long = 0L,
    val lastCloudSyncAtMs: Long = 0L,
    val lastSyncError: String = "",
    val bundledSnapshotVersion: String = "",
    val catalogEditionYear: Int = 2026,
    val catalogTotalEuCount: Int = 108,
    val catalogFranceCount: Int = 89,
    val catalogWithdrawnHistoryCount: Int = 2,
    val catalogSnapshotVerifiedIso: String = "2026-12-18T00:00:00Z",
    val catalogStatusNote: String = ""
)

class VigilancePreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<VigilanceSettingsState> = _state.asStateFlow()

    fun current(): VigilanceSettingsState = _state.value

    private fun load(): VigilanceSettingsState = VigilanceSettingsState(
        globalWatchEnabled = prefs.getBoolean(KEY_GLOBAL_WATCH, true),
        notifyCriticalRecalls = prefs.getBoolean(KEY_CRITICAL_RECALLS, true),
        notifySafetyAlerts = prefs.getBoolean(KEY_SAFETY_ALERTS, true),
        notifySupplyShortages = prefs.getBoolean(KEY_SUPPLY_SHORTAGES, true),
        notifyPrescrireAvoid = prefs.getBoolean(KEY_PRESCRIRE_AVOID, true),
        notifyScientificSignals = prefs.getBoolean(KEY_SCIENTIFIC_SIGNALS, false),
        onlyMyMedications = prefs.getBoolean(KEY_ONLY_MY_MEDS, false),
        checkIntervalHours = prefs.getInt(KEY_CHECK_INTERVAL_HOURS, 6).coerceIn(1, 24),
        wifiOnlySync = prefs.getBoolean(KEY_WIFI_ONLY, false),
        batterySaverRespect = prefs.getBoolean(KEY_BATTERY_RESPECT, true),
        quietHoursEnabled = prefs.getBoolean(KEY_QUIET_HOURS_ENABLED, true),
        quietHoursStart = prefs.getString(KEY_QUIET_START, "22:00") ?: "22:00",
        quietHoursEnd = prefs.getString(KEY_QUIET_END, "07:30") ?: "07:30",
        lockscreenPrivateNotifications = prefs.getBoolean(KEY_LOCKSCREEN_PRIVATE, true),
        activeFamilyProfileFilter = prefs.getString(KEY_FAMILY_PROFILE, "Tous") ?: "Tous",
        lastLocalSyncAtMs = prefs.getLong(KEY_LAST_LOCAL_SYNC, 0L),
        lastCloudSyncAtMs = prefs.getLong(KEY_LAST_CLOUD_SYNC, 0L),
        lastSyncError = prefs.getString(KEY_LAST_SYNC_ERROR, "") ?: "",
        bundledSnapshotVersion = prefs.getString(KEY_SNAPSHOT_VERSION, "") ?: "",
        catalogEditionYear = prefs.getInt(KEY_EDITION_YEAR, 2026),
        catalogTotalEuCount = prefs.getInt(KEY_TOTAL_EU_COUNT, 108),
        catalogFranceCount = prefs.getInt(KEY_FRANCE_COUNT, 89),
        catalogWithdrawnHistoryCount = prefs.getInt(KEY_WITHDRAWN_COUNT, 2),
        catalogSnapshotVerifiedIso = prefs.getString(KEY_VERIFIED_ISO, "2026-12-18T00:00:00Z") ?: "2026-12-18T00:00:00Z",
        catalogStatusNote = prefs.getString(KEY_CATALOG_STATUS_NOTE, "") ?: ""
    )

    fun update(transform: (VigilanceSettingsState) -> VigilanceSettingsState) {
        val next = transform(_state.value)
        prefs.edit()
            .putBoolean(KEY_GLOBAL_WATCH, next.globalWatchEnabled)
            .putBoolean(KEY_CRITICAL_RECALLS, next.notifyCriticalRecalls)
            .putBoolean(KEY_SAFETY_ALERTS, next.notifySafetyAlerts)
            .putBoolean(KEY_SUPPLY_SHORTAGES, next.notifySupplyShortages)
            .putBoolean(KEY_PRESCRIRE_AVOID, next.notifyPrescrireAvoid)
            .putBoolean(KEY_SCIENTIFIC_SIGNALS, next.notifyScientificSignals)
            .putBoolean(KEY_ONLY_MY_MEDS, next.onlyMyMedications)
            .putInt(KEY_CHECK_INTERVAL_HOURS, next.checkIntervalHours)
            .putBoolean(KEY_WIFI_ONLY, next.wifiOnlySync)
            .putBoolean(KEY_BATTERY_RESPECT, next.batterySaverRespect)
            .putBoolean(KEY_QUIET_HOURS_ENABLED, next.quietHoursEnabled)
            .putString(KEY_QUIET_START, next.quietHoursStart)
            .putString(KEY_QUIET_END, next.quietHoursEnd)
            .putBoolean(KEY_LOCKSCREEN_PRIVATE, next.lockscreenPrivateNotifications)
            .putString(KEY_FAMILY_PROFILE, next.activeFamilyProfileFilter)
            .putLong(KEY_LAST_LOCAL_SYNC, next.lastLocalSyncAtMs)
            .putLong(KEY_LAST_CLOUD_SYNC, next.lastCloudSyncAtMs)
            .putString(KEY_LAST_SYNC_ERROR, next.lastSyncError)
            .putString(KEY_SNAPSHOT_VERSION, next.bundledSnapshotVersion)
            .putInt(KEY_EDITION_YEAR, next.catalogEditionYear)
            .putInt(KEY_TOTAL_EU_COUNT, next.catalogTotalEuCount)
            .putInt(KEY_FRANCE_COUNT, next.catalogFranceCount)
            .putInt(KEY_WITHDRAWN_COUNT, next.catalogWithdrawnHistoryCount)
            .putString(KEY_VERIFIED_ISO, next.catalogSnapshotVerifiedIso)
            .putString(KEY_CATALOG_STATUS_NOTE, next.catalogStatusNote)
            .apply()
        _state.value = next
    }

    fun toBackupMap(): Map<String, Any> {
        val s = current()
        return mapOf(
            "globalWatchEnabled" to s.globalWatchEnabled,
            "notifyCriticalRecalls" to s.notifyCriticalRecalls,
            "notifySafetyAlerts" to s.notifySafetyAlerts,
            "notifySupplyShortages" to s.notifySupplyShortages,
            "notifyPrescrireAvoid" to s.notifyPrescrireAvoid,
            "notifyScientificSignals" to s.notifyScientificSignals,
            "onlyMyMedications" to s.onlyMyMedications,
            "checkIntervalHours" to s.checkIntervalHours,
            "wifiOnlySync" to s.wifiOnlySync,
            "batterySaverRespect" to s.batterySaverRespect,
            "quietHoursEnabled" to s.quietHoursEnabled,
            "lockscreenPrivateNotifications" to s.lockscreenPrivateNotifications,
            "activeFamilyProfileFilter" to s.activeFamilyProfileFilter
        )
    }

    companion object {
        private const val PREFS_NAME = "medisnap_vigilance_prefs"
        private const val KEY_GLOBAL_WATCH = "global_watch_enabled"
        private const val KEY_CRITICAL_RECALLS = "notify_critical_recalls"
        private const val KEY_SAFETY_ALERTS = "notify_safety_alerts"
        private const val KEY_SUPPLY_SHORTAGES = "notify_supply_shortages"
        private const val KEY_PRESCRIRE_AVOID = "notify_prescrire_avoid"
        private const val KEY_SCIENTIFIC_SIGNALS = "notify_scientific_signals"
        private const val KEY_ONLY_MY_MEDS = "only_my_meds"
        private const val KEY_CHECK_INTERVAL_HOURS = "check_interval_hours"
        private const val KEY_WIFI_ONLY = "wifi_only_sync"
        private const val KEY_BATTERY_RESPECT = "battery_saver_respect"
        private const val KEY_QUIET_HOURS_ENABLED = "quiet_hours_enabled"
        private const val KEY_QUIET_START = "quiet_hours_start"
        private const val KEY_QUIET_END = "quiet_hours_end"
        private const val KEY_LOCKSCREEN_PRIVATE = "lockscreen_private"
        private const val KEY_FAMILY_PROFILE = "family_profile_filter"
        private const val KEY_LAST_LOCAL_SYNC = "last_local_sync_ms"
        private const val KEY_LAST_CLOUD_SYNC = "last_cloud_sync_ms"
        private const val KEY_LAST_SYNC_ERROR = "last_sync_error"
        private const val KEY_SNAPSHOT_VERSION = "bundled_snapshot_version"
        private const val KEY_EDITION_YEAR = "catalog_edition_year"
        private const val KEY_TOTAL_EU_COUNT = "catalog_total_eu_count"
        private const val KEY_FRANCE_COUNT = "catalog_france_count"
        private const val KEY_WITHDRAWN_COUNT = "catalog_withdrawn_count"
        private const val KEY_VERIFIED_ISO = "catalog_verified_iso"
        private const val KEY_CATALOG_STATUS_NOTE = "catalog_status_note"
    }
}
