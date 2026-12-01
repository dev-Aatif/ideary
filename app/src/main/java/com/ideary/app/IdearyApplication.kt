package com.ideary.app

import android.app.Application

/**
 * IdearyApplication is the primary application class for Ideary.
 * Acts as the application context root and application-level lifecycle host.
 */
class IdearyApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        // Application-level singletons or dependencies can be initialized here
    }
}
