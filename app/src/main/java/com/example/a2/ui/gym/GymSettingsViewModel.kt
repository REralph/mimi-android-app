package com.example.a2.ui.gym

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.a2.data.GymSettings
import com.example.a2.data.GymSettingsRepository
import kotlinx.coroutines.flow.StateFlow

class GymSettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = GymSettingsRepository.getInstance(application)

    val settings: StateFlow<GymSettings> = repository.settings

    fun updateSettings(transform: (GymSettings) -> GymSettings) = repository.update(transform)
}
