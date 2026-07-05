package com.yangleduo.trafficmonitoring.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first

private val Context.syncStore by preferencesDataStore(name = "traffic_sync")

class SyncPreferencesRepository(private val context: Context) {

    private val lastSyncKey = longPreferencesKey("last_sync_at")

    suspend fun getLastSyncAt(): Long? {
        val preferences = context.syncStore.data.first()
        return preferences[lastSyncKey]
    }

    suspend fun updateLastSyncAt(timestamp: Long) {
        context.syncStore.edit { it[lastSyncKey] = timestamp }
    }
}
