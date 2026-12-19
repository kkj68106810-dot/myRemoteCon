package com.myremotecon

import android.app.Application

class MyRemoteConApplication : Application() {
    lateinit var session: com.myremotecon.session.RemoteSessionHolder
        private set

    override fun onCreate() {
        super.onCreate()
        session = com.myremotecon.session.RemoteSessionHolder(this)
    }
}
