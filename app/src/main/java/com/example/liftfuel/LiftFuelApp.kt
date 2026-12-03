package com.example.liftfuel

import android.app.Application

class LiftFuelApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // Creating the container also starts first-start seeding (see AppContainer.databaseReady).
        container = AppContainer(this)
    }
}
