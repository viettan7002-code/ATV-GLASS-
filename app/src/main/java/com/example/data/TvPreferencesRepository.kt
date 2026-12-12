package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.tvPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "tv_remote_prefs")

class TvPreferencesRepository(private val context: Context) {

  private val json = Json { ignoreUnknownKeys = true }

  private object Keys {
    val SAVED_DEVICES = stringPreferencesKey("saved_tv_devices")
    val LAST_IP = stringPreferencesKey("last_tv_ip")
    val LAST_PORT = stringPreferencesKey("last_tv_port")
  }

  val savedDevicesFlow: Flow<List<SavedTvDevice>> =
    context.tvPrefsDataStore.data.map { prefs ->
      val raw = prefs[Keys.SAVED_DEVICES] ?: return@map emptyList()
      runCatching { json.decodeFromString<List<SavedTvDevice>>(raw) }.getOrDefault(emptyList())
    }

  val lastIpFlow: Flow<String> =
    context.tvPrefsDataStore.data.map { prefs -> prefs[Keys.LAST_IP].orEmpty() }

  val lastPortFlow: Flow<String> =
    context.tvPrefsDataStore.data.map { prefs -> prefs[Keys.LAST_PORT] ?: "5555" }

  suspend fun saveOrUpdateDevice(device: SavedTvDevice) {
    context.tvPrefsDataStore.edit { prefs ->
      val current =
        prefs[Keys.SAVED_DEVICES]?.let {
          runCatching { json.decodeFromString<List<SavedTvDevice>>(it) }.getOrNull()
        } ?: emptyList()
      val updated =
        (listOf(device) + current.filterNot { it.ip == device.ip && it.port == device.port })
          .take(10)
      prefs[Keys.SAVED_DEVICES] = json.encodeToString(updated)
      prefs[Keys.LAST_IP] = device.ip
      prefs[Keys.LAST_PORT] = device.port.toString()
    }
  }

  suspend fun removeDevice(ip: String, port: Int) {
    context.tvPrefsDataStore.edit { prefs ->
      val current =
        prefs[Keys.SAVED_DEVICES]?.let {
          runCatching { json.decodeFromString<List<SavedTvDevice>>(it) }.getOrNull()
        } ?: emptyList()
      val updated = current.filterNot { it.ip == ip && it.port == port }
      prefs[Keys.SAVED_DEVICES] = json.encodeToString(updated)
    }
  }
}
