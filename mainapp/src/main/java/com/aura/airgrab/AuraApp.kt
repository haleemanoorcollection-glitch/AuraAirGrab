package com.aura.airgrab

import android.app.Application
import com.google.firebase.FirebaseApp

class AuraApp : Application() {
    override fun onCreate() {
        super.onCreate()
        FirebaseApp.initializeApp(this)
    }
}
