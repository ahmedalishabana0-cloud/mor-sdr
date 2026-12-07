package com.example

import android.app.Application
import com.example.data.db.MoreSdrDatabase
import com.example.data.prefs.AppPreferencesRepository
import com.example.data.repo.SurveyRepository

class MoreSdrApplication : Application() {
    val database: MoreSdrDatabase by lazy { MoreSdrDatabase.getInstance(this) }
    val repository: SurveyRepository by lazy { SurveyRepository(database) }
    val preferences: AppPreferencesRepository by lazy { AppPreferencesRepository(this) }
}
