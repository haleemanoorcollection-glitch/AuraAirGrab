package com.aura.airgrab.receiver

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.aura.airgrab.receiver.service.ReceiverForegroundService
import com.aura.airgrab.receiver.ui.theme.*
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    private val prefs by lazy { getSharedPreferences("aura_receiver", MODE_PRIVATE) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestRuntimePermissions()

        val savedName = prefs.getString("device_name", "") ?: ""
        if (savedName.isNotBlank()) {
            // Already registered on a previous launch: just make sure the
            // listener service is running and skip straight past the form.
            startReceiverService()
        }

        setContent {
            AuraReceiverTheme {
                var name by remember { mutableStateOf(savedName) }
                var registered by remember { mutableStateOf(savedName.isNotBlank()) }

                Surface(color = AuraBackground, modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(28.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("Aura receiver", color = AuraTextPrimary, fontSize = 30.sp, fontWeight = FontWeight.Medium)
                        Text(
                            "This phone can now receive an air grab",
                            color = AuraTextSecondary,
                            fontSize = 15.sp,
                            modifier = Modifier.padding(top = 4.dp, bottom = 36.dp)
                        )

                        if (!registered) {
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                label = { Text("Name this device") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = {
                                    if (name.isNotBlank()) {
                                        registerDevice(name.trim())
                                        prefs.edit().putString("device_name", name.trim()).apply()
                                        registered = true
                                        startReceiverService()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AuraBlue),
                                modifier = Modifier.fillMaxWidth().height(52.dp)
                            ) {
                                Text("Register this device")
                            }
                        } else {
                            Text("This device is registered and listening.", color = AuraTextPrimary)
                        }

                        Spacer(modifier = Modifier.height(24.dp))

                        OutlinedButton(
                            onClick = { requestOverlayPermission() },
                            modifier = Modifier.fillMaxWidth().height(52.dp)
                        ) {
                            Text("Allow display over other apps", color = AuraTextPrimary)
                        }
                    }
                }
            }
        }
    }

    private fun requestRuntimePermissions() {
        val perms = mutableListOf(Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            perms.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
        permissionLauncher.launch(perms.toTypedArray())
    }

    private fun requestOverlayPermission() {
        if (Settings.canDrawOverlays(this)) {
            android.widget.Toast.makeText(this, "Already allowed", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        } catch (e: Exception) {
            android.widget.Toast.makeText(
                this,
                "Couldn't open that screen. Go to Settings > Apps > Aura Receiver > Advanced > Display over other apps, and turn it on there.",
                android.widget.Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun registerDevice(name: String) {
        val deviceId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: name
        val data = mapOf(
            "deviceName" to name,
            "deviceId" to deviceId,
            "registeredAt" to System.currentTimeMillis()
        )
        FirebaseFirestore.getInstance().collection("receivers")
            .document(deviceId).set(data, SetOptions.merge())
    }

    private fun startReceiverService() {
        val intent = Intent(this, ReceiverForegroundService::class.java)
        ContextCompat.startForegroundService(this, intent)
    }
}
