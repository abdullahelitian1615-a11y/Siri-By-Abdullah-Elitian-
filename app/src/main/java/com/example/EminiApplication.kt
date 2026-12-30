package com.example

import android.app.Application
import com.example.data.apinex.ApinexRepository
import com.example.data.apinex.SmartModelRouter
import com.example.data.db.EminiDatabase
import com.example.data.hf.HuggingFaceRepository
import com.example.data.prefs.EminiPreferences
import com.example.engine.ActionQueueEngine

class AppContainer(application: Application) {
    val database: EminiDatabase = EminiDatabase.getInstance(application)
    val preferences: EminiPreferences = EminiPreferences(application)
    val router: SmartModelRouter = SmartModelRouter()
    val apinexRepository: ApinexRepository = ApinexRepository(router)
    val huggingFaceRepository: HuggingFaceRepository = HuggingFaceRepository(application)
    val actionQueueEngine: ActionQueueEngine = ActionQueueEngine(application, database.actionLogDao())
}

class EminiApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
