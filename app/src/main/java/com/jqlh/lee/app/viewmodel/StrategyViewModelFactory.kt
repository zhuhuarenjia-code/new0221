package com.jqlh.lee.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.jqlh.lee.app.LeeApp

class StrategyViewModelFactory : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(StrategyViewModel::class.java)) {
            val app = LeeApp.instance
            @Suppress("UNCHECKED_CAST")
            return StrategyViewModel(
                historyRepository = app.historyRepository,
                journalRepository = app.journalRepository,
                userSettingsRepository = app.userSettingsRepository,
                initialState = app.restoredState
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
