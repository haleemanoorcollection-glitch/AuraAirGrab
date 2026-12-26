package com.aura.airgrab

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.airgrab.service.GrabDetectionService
import com.aura.airgrab.ui.theme.*
import com.aura.airgrab.util.FirestoreRepo

// Fixed link shared by every sub-app. After you set up the build.yml workflow
// on GitHub, replace OWNER/REPO below with your repository, so this always
// points at the latest built receiver APK.
private const val RECEIVER_APK_LINK =
    "https://github.com/haleemanoorcollection-glitch/AuraAirGrab/releases/latest/download/receiver-app.apk"

class MainActivity : ComponentActivity() {

    private var serviceRunning by mutableStateOf(false)

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestRuntimePermissions()

        setContent {
            AuraTheme {
                var screen by remember { mutableStateOf(Screen.HOME) }
                Surface(color = AuraBackground, modifier = Modifier.fillMaxSize()) {
                    when (screen) {
                        Screen.HOME -> HomeScreen(
                            serviceRunning = serviceRunning,
                            onToggle = { toggleService() },
                            onAddSubApp = { screen = Screen.ADD_SUB_APP }
                        )
                        Screen.ADD_SUB_APP -> AddSubAppScreen(onBack = { screen = Screen.HOME })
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
        permissionLauncher.launch(perms.toTypedArray())
    }

    private fun toggleService() {
        serviceRunning = !serviceRunning
        val intent = Intent(this, GrabDetectionService::class.java)
        if (serviceRunning) startForegroundService(intent) else stopService(intent)
    }

    private fun openAccessibilitySettings() {
        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    private enum class Screen { HOME, ADD_SUB_APP }

    @Composable
    private fun HomeScreen(
        serviceRunning: Boolean,
        onToggle: () -> Unit,
        onAddSubApp: () -> Unit
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text("Aura", color = AuraTextPrimary, fontSize = 34.sp, fontWeight = FontWeight.Medium)
            Text(
                "Air grab, between devices",
                color = AuraTextSecondary,
                fontSize = 15.sp,
                modifier = Modifier.padding(top = 4.dp, bottom = 36.dp)
            )

            StatusCard(serviceRunning)

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = onToggle,
                colors = ButtonDefaults.buttonColors(containerColor = AuraBlue),
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text(if (serviceRunning) "Turn off air grab" else "Turn on air grab")
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedButton(
                onClick = { openAccessibilitySettings() },
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text("Enable screen reading access", color = AuraTextPrimary)
            }

            Spacer(modifier = Modifier.height(12.dp))

            TextButton(onClick = onAddSubApp, modifier = Modifier.fillMaxWidth()) {
                Text("Add a sub-app device", color = AuraBlue)
            }
        }
    }

    @Composable
    private fun StatusCard(running: Boolean) {
        Surface(
            color = AuraSurface,
            shape = MaterialTheme.shapes.large,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(if (running) AuraBlue else AuraTextSecondary, shape = androidx.compose.foundation.shape.CircleShape)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    if (running) "Listening for the grab gesture" else "Air grab is off",
                    color = AuraTextPrimary,
                    fontSize = 15.sp
                )
            }
        }
    }

    @Composable
    private fun AddSubAppScreen(onBack: () -> Unit) {
        var name by remember { mutableStateOf("") }
        var linkGenerated by remember { mutableStateOf(false) }

        Column(modifier = Modifier.fillMaxSize().padding(28.dp)) {
            TextButton(onClick = onBack) { Text("Back", color = AuraBlue) }
            Spacer(modifier = Modifier.height(12.dp))
            Text("Add a sub-app device", color = AuraTextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(24.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Device name") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(20.dp))

            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        FirestoreRepo.registerReceiver(name.trim(), deviceId = "pending-" + name.trim())
                        linkGenerated = true
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = AuraBlue),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text("Generate link")
            }

            if (linkGenerated) {
                Spacer(modifier = Modifier.height(24.dp))
                Surface(color = AuraSurface, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Text("Send this link to the other device", color = AuraTextSecondary, fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(RECEIVER_APK_LINK, color = AuraBlue, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}
