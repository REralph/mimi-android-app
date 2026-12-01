package com.example.a2.ui.link

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.a2.link.QrPairing
import com.example.a2.ui.theme.DevId
import com.example.a2.ui.theme.GlassCard
import com.example.a2.ui.theme.GlassPageHeader
import com.example.a2.ui.theme.refId
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")

private fun clock(millis: Long): String = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(timeFmt)

/**
 * "Desktop link" (page 0.22) — shares a copy of this phone's data with the Mimi desktop app over the home Wi-Fi, and takes its changes
 * back. Pairing is one step: open the pairing QR code on the PC (Phone link page) and press "Scan PC code" here. The link stays
 * available in the background (DesktopLinkService) while the switch is on, so the PC can sync any time without this page being open;
 * with the switch off it is live only while this page is open. See LinkCrypto for how the pairing key protects the data on the network.
 * The address and key are still here, folded away, for pairing by hand.
 */
@Composable
fun DesktopLinkScreen(onBack: () -> Unit, viewModel: DesktopLinkViewModel = viewModel()) {
    val state by viewModel.state.collectAsState()
    val key by viewModel.pairingKey.collectAsState()
    val alwaysOn by viewModel.alwaysOn.collectAsState()
    val checkIn by viewModel.checkIn.collectAsState()
    val pcName by viewModel.pairedPcName.collectAsState()
    val context = LocalContext.current
    // Whether Android may pause the app in the background (battery optimisation); re-read every time
    // the page comes back from the system's "allow" dialog.
    var batteryChecks by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { batteryChecks++ }
    val unrestrictedInBackground = remember(batteryChecks) {
        (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isIgnoringBatteryOptimizations(context.packageName) ?: true
    }
    val view = LocalView.current
    var confirmNewKey by remember { mutableStateOf(false) }
    var showManual by remember { mutableStateOf(false) }
    var scanMessage by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        viewModel.startServer()
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            viewModel.stopServer()
        }
    }

    fun scan() {
        scanMessage = null
        val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).enableAutoZoom().build()
        GmsBarcodeScanning.getClient(context, options).startScan()
            .addOnSuccessListener { barcode ->
                val pairing = barcode.rawValue?.let(QrPairing::parse)
                scanMessage = if (pairing != null && viewModel.adoptKey(pairing)) {
                    "Paired with ${pairing.pcName ?: "your PC"}. It will connect by itself."
                } else {
                    "That isn't a Mimi pairing code."
                }
            }
            .addOnFailureListener { scanMessage = "Couldn't open the scanner. Check Google Play services is up to date." }
    }

    Scaffold(topBar = { GlassPageHeader(title = "Desktop link", onBack = onBack) }) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            DevId("0.22", "Desktop Link")

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                val sync = state.lastSync
                Text(
                    when {
                        !state.running -> state.error ?: "Off"
                        sync != null -> "Synced at ${clock(sync.atMillis)}"
                        else -> "Ready — waiting for your PC"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (!state.running && state.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                )
                pcName?.let {
                    Text("Paired with $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                }
                if (state.running && state.addresses.isEmpty()) {
                    Text("Not on Wi-Fi.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 4.dp))
                }
                state.lastHelloAtMillis?.let {
                    Text("Told your PC it's here at ${clock(it)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
                }
                Button(onClick = ::scan, modifier = Modifier.padding(top = 12.dp)) { Text("Scan PC code") }
                scanMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp)) }
                if (state.rejectedCount > 0) {
                    Text(
                        "${state.rejectedCount} request(s) refused (wrong key).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Keep it on", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("So your PC can sync any time.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = alwaysOn, onCheckedChange = viewModel::setAlwaysOn)
                }
                // Check in by itself (2026-11-27): no notification, no always-on service — Android wakes the app every ~15 minutes on Wi-Fi (and when it joins one)
                // and it tells the PC it is here. See LinkCheckIn.
                Row(modifier = Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Check in by itself", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("Every 15 minutes on Wi-Fi, and when it joins one, it tells your PC it's here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = checkIn, onCheckedChange = viewModel::setCheckIn, modifier = Modifier.refId("0.22.1"))
                }
                if ((alwaysOn || checkIn) && !unrestrictedInBackground) {
                    Text(
                        "Android may pause Mimi when the screen is off, and then your PC can't reach it until you wake the phone. Allow it to keep working in the background.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")),
                                )
                            }
                        },
                        modifier = Modifier.padding(top = 8.dp).refId("0.22.2"),
                    ) { Text("Allow in background") }
                }
            }

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Pair by hand", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    TextButton(onClick = { showManual = !showManual }) { Text(if (showManual) "Hide" else "Show") }
                }
                if (showManual) {
                    SelectionContainer {
                        Column {
                            if (state.addresses.isNotEmpty()) {
                                state.addresses.forEach {
                                    Text("$it:${state.port}", fontFamily = FontFamily.Monospace, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Text(key, fontFamily = FontFamily.Monospace, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
                        }
                    }
                    OutlinedButton(onClick = { confirmNewKey = true }, modifier = Modifier.padding(top = 10.dp)) { Text("Create new key") }
                }
            }
        }
    }

    if (confirmNewKey) {
        AlertDialog(
            onDismissRequest = { confirmNewKey = false },
            title = { Text("Create a new key?") },
            text = { Text("Your PC will need to be paired again.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.createNewKey()
                    confirmNewKey = false
                }) { Text("Create new key") }
            },
            dismissButton = { TextButton(onClick = { confirmNewKey = false }) { Text("Cancel") } },
        )
    }
}
