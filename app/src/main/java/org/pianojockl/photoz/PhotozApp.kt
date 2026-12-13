package org.pianojockl.photoz

import android.app.Application

class PhotozApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
