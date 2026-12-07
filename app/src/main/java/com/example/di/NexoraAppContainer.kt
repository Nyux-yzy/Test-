package com.example.di

import android.content.Context
import com.example.data.local.GameRepository
import com.example.data.local.PreferencesRepository
import com.example.data.local.NexoraDatabase
import com.example.engine.AudioEqualizerEngine
import com.example.engine.DeviceTelemetryEngine
import com.example.engine.InstalledAppsScanner
import com.example.engine.NetworkPingEngine

class NexoraAppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database = NexoraDatabase.getInstance(appContext)

    val gameRepository = GameRepository(database.gameProfileDao())
    val preferencesRepository = PreferencesRepository(appContext)
    val telemetryEngine = DeviceTelemetryEngine(appContext)
    val appsScanner = InstalledAppsScanner(appContext)
    val pingEngine = NetworkPingEngine()
    val audioEngine = AudioEqualizerEngine(appContext)
}
