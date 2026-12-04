package com.example.liftfuel

import android.app.Application
import kotlinx.coroutines.launch

class LiftFuelApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // Creating the container also starts first-start seeding (see AppContainer.databaseReady).
        container = AppContainer(this)
        // Plan the next run of every enabled reminder (also after an app update or a cleared WorkManager queue).
        container.applicationScope.launch {
            container.databaseReady.await()
            container.reminderRepository.syncAll()
        }
    }
}
