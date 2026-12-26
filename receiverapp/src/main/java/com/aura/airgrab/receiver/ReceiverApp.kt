package com.aura.airgrab.receiver

import android.app.Application
import com.google.firebase.FirebaseApp

class ReceiverApp : Application() {
    override fun onCreate() {
        super.onCreate()
        FirebaseApp.initializeApp(this)
    }
}
