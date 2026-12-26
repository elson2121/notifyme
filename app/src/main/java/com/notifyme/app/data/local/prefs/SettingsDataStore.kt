package com.notifyme.app.data.local.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore

/** Single Preferences DataStore instance for small settings and the local display name. */
val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "user_settings")
