package com.amdroid.qure

import android.app.Activity
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val authManager = GoogleAuthManager(this)
        val auditLog = InternalAuditLog(this)
        DeviceInfoLogger.recordDeviceInfo(applicationContext)
        setContent {
            var status by remember { mutableStateOf("Connect an existing Google account to Qure.") }
            var busy by remember { mutableStateOf(false) }
            var signedIn by remember { mutableStateOf(authManager.isSignedIn()) }
            var auditEntries by remember { mutableStateOf(auditLog.readOnlyEntries()) }
            var blockedCidrs by remember { mutableStateOf("") }
            var vpnStatus by remember {
                mutableStateOf(if (NetworkFilterVpnService.isRunning) "Filtering active" else "VPN filter stopped")
            }
            var pendingCidrs by remember { mutableStateOf(arrayListOf<String>()) }

            fun launchVpn(cidrs: ArrayList<String>) {
                val serviceIntent = Intent(this@MainActivity, NetworkFilterVpnService::class.java).apply {
                    action = NetworkFilterVpnService.ACTION_START
                    putStringArrayListExtra(NetworkFilterVpnService.EXTRA_CIDRS, cidrs)
                }
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent)
                    else startService(serviceIntent)
                    vpnStatus = "Start requested — check the persistent Qure notification."
                } catch (e: Exception) {
                    vpnStatus = e.message ?: "Could not start VPN filtering."
                }
            }

            val vpnConsentLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                if (result.resultCode == Activity.RESULT_OK) {
                    launchVpn(pendingCidrs)
                } else {
                    auditLog.append("vpn_consent_denied", "User declined Android VPN permission")
                    vpnStatus = "Not enabled — Android VPN permission was declined."
                    auditEntries = auditLog.readOnlyEntries()
                }
            }

            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("QURE", style = MaterialTheme.typography.headlineLarge)
                        Text("Android security and authorized cloud access.")
                        Text(status, style = MaterialTheme.typography.bodyMedium)
                        Button(
                            enabled = !busy && !signedIn,
                            onClick = {
                                lifecycleScope.launch {
                                    busy = true
                                    status = "Waiting for Google account authorization…"
                                    try {
                                        authManager.signIn(this@MainActivity)
                                        signedIn = true
                                        auditLog.append("google_sign_in", "Firebase authentication established")
                                        status = "Google sign-in complete. Firebase authentication is active."
                                    } catch (e: Exception) {
                                        status = e.message ?: "Sign-in was cancelled or could not be completed."
                                    } finally {
                                        busy = false
                                        auditEntries = auditLog.readOnlyEntries()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (busy) "Connecting…" else if (signedIn) "Google account connected" else "Continue with Google") }
                        if (signedIn) {
                            OutlinedButton(
                                onClick = {
                                    auditLog.append("sign_out", "User signed out of Qure")
                                    authManager.signOut()
                                    signedIn = false
                                    status = "Signed out. Cloud access is disconnected."
                                    auditEntries = auditLog.readOnlyEntries()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Sign out") }
                        }

                        HorizontalDivider()
                        Text("DO NOT DISTURB", style = MaterialTheme.typography.titleLarge)
                        val notificationManager = getSystemService(NotificationManager::class.java)
                        val dndGranted = notificationManager?.isNotificationPolicyAccessGranted == true
                        Text(
                            if (dndGranted) "Notification Policy Access is granted."
                            else "Grant Notification Policy Access in Android settings to control DND.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(
                            onClick = {
                                if (notificationManager?.isNotificationPolicyAccessGranted == true) {
                                    notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_NONE)
                                    auditLog.append("dnd_enabled", "User enabled Do Not Disturb from Qure")
                                    status = "Do Not Disturb enabled."
                                    auditEntries = auditLog.readOnlyEntries()
                                } else {
                                    startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Enable DND / grant access") }
                        OutlinedButton(
                            onClick = {
                                if (notificationManager?.isNotificationPolicyAccessGranted == true) {
                                    notificationManager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
                                    auditLog.append("dnd_disabled", "User restored normal interruption filtering")
                                    status = "Normal notification policy restored."
                                    auditEntries = auditLog.readOnlyEntries()
                                } else {
                                    startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Restore normal notification policy") }

                        HorizontalDivider()
                        Text("AUTHORIZED DEVICE ADMINISTRATION", style = MaterialTheme.typography.titleLarge)
                        val adminComponent = ComponentName(this@MainActivity, QureAdminReceiver::class.java)
                        val policyManager = getSystemService(DevicePolicyManager::class.java)
                        val adminActive = policyManager?.isAdminActive(adminComponent) == true
                        Text(
                            if (adminActive) "Qure's optional screen-lock permission is active."
                            else "Device administrator access is optional and requires approval in Android settings.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Button(
                            enabled = !adminActive,
                            onClick = {
                                val request = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                                    putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                                    putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                        "Enable Qure only if you want it to lock this device when you explicitly request it.")
                                }
                                startActivity(request)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (adminActive) "Device administrator enabled" else "Request device administrator access") }
                        OutlinedButton(
                            enabled = adminActive,
                            onClick = { policyManager?.lockNow() },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Lock this device now") }
                        Text(
                            "Qure requests only the force-lock policy. Activation and revocation remain under your control in Android settings.",
                            style = MaterialTheme.typography.bodySmall
                        )

                        HorizontalDivider()
                        Text("NETWORK FILTER", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Qure can block selected IPv4 destination ranges using Android's local VPN interface. Traffic outside the selected ranges stays on Android's normal network path. Do not add ranges used by Google sign-in or your cloud administration endpoint, or those destinations will also be blocked.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedTextField(
                            value = blockedCidrs,
                            onValueChange = { blockedCidrs = it },
                            label = { Text("IPv4 CIDR ranges to block") },
                            placeholder = { Text("198.51.100.0/24, 203.0.113.10/32") },
                            supportingText = { Text("Comma-separated. Prefix /8 to /32. No ranges are blocked until you enter them and approve VPN access.") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 2
                        )
                        Button(
                            onClick = {
                                val cidrs = blockedCidrs.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                                if (cidrs.isEmpty()) {
                                    vpnStatus = "Enter at least one IPv4 CIDR range first."
                                } else {
                                    pendingCidrs = ArrayList(cidrs)
                                    val consent = VpnService.prepare(this@MainActivity)
                                    if (consent == null) launchVpn(pendingCidrs)
                                    else vpnConsentLauncher.launch(consent)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Review and enable VPN filtering") }
                        OutlinedButton(
                            onClick = {
                                val stopIntent = Intent(this@MainActivity, NetworkFilterVpnService::class.java).apply {
                                    action = NetworkFilterVpnService.ACTION_STOP
                                }
                                startService(stopIntent)
                                vpnStatus = "Stop requested."
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Stop VPN filtering") }
                        OutlinedButton(
                            onClick = {
                                vpnStatus = if (NetworkFilterVpnService.isRunning) "Filtering active" else "VPN filter stopped"
                                auditEntries = auditLog.readOnlyEntries()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Refresh VPN status and audit history") }
                        Text(vpnStatus, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "This version filters destination IP ranges, not individual TCP/UDP ports. It does not forward traffic through a remote VPN. Android may show its VPN key icon and persistent notification while active. You can revoke VPN access in Android settings.",
                            style = MaterialTheme.typography.bodySmall
                        )

                        HorizontalDivider()
                        Text("IN-APP AUDIT HISTORY", style = MaterialTheme.typography.titleMedium)
                        Text("Encrypted app-private records. This screen is read-only; records are not exported.", style = MaterialTheme.typography.bodySmall)
                        auditEntries.forEach { entry ->
                            Text(entry, style = MaterialTheme.typography.bodySmall, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp))
                        }
                        Text(
                            "Qure never asks for your Google password. Google handles account selection and consent. VPN filtering requires separate approval from Android.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}
