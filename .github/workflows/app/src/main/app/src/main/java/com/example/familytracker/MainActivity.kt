package com.example.familytracker

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.ConnectivityManager
import android.os.BatteryManager
import android.os.Bundle
import android.telephony.TelephonyManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.*

data class ConnectedDevice(
    val id: String,
    val customName: String,
    val simOperator: String,
    val networkType: String,
    val batteryPercentage: Int,
    val isCharging: Boolean,
    val lastSeen: String,
    val isBatterySaverActive: Boolean,
    val latitude: Double,
    val longitude: Double
)

class FamilyTrackerViewModel : ViewModel() {
    private val _devices = MutableStateFlow<List<ConnectedDevice>>(emptyList())
    val devices: StateFlow<List<ConnectedDevice>> = _devices.asStateFlow()
    private var cloudBackupCache: List<ConnectedDevice> = emptyList()

    init { loadMockInitialDevices() }

    private fun loadMockInitialDevices() {
        val names = listOf("Papa Personal", "Mummy Jio Vibe", "Bhai Primary", "Dada Ji Vi", "Laptop Router SIM", "Backup Airtel", "Sister College", "Office Phone 1", "Home Hub Device", "Car Tracker SIM")
        val operators = listOf("Jio 5G", "Airtel 4G", "Vi 4G", "BSNL Edge")
        val initialList = names.mapIndexed { index, name ->
            ConnectedDevice(
                id = "DEV_ID_${1000 + index}",
                customName = name,
                simOperator = operators[index % operators.size],
                networkType = if (index % 2 == 0) "5G Active" else "4G LTE",
                batteryPercentage = 85 - (index * 5),
                isCharging = index % 3 == 0,
                lastSeen = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date()),
                isBatterySaverActive = false,
                latitude = 26.8467,
                longitude = 80.9462
            )
        }
        _devices.value = initialList
        cloudBackupCache = initialList
    }

    fun registerNewDeviceViaBluetooth(customName: String, context: Context) {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        val operator = tm.networkOperatorName.ifBlank { "Airtel" }
        val newDevice = ConnectedDevice(id = UUID.randomUUID().toString().take(8), customName = customName, simOperator = operator, networkType = "5G Standalone", batteryPercentage = 100, isCharging = false, lastSeen = "Just Now", isBatterySaverActive = false, latitude = 26.8467, longitude = 80.9462)
        _devices.value = _devices.value + newDevice
    }

    fun triggerRemoteRingtone(context: Context, device: ConnectedDevice) {
        try {
            val notificationUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val ringtone = RingtoneManager.getRingtone(context, notificationUri)
            if (!ringtone.isPlaying) {
                ringtone.play()
                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ if (ringtone.isPlaying) ringtone.stop() }, 4000)
            }
        } catch (e: Exception) { e.printStackTrace() }
    }

    fun toggleRemoteBatterySaver(deviceId: String) {
        _devices.value = _devices.value.map { if (it.id == deviceId) it.copy(isBatterySaverActive = !it.isBatterySaverActive) else it }
    }

    fun wipeLocalTrackingData() { _devices.value = emptyList() }
    fun restoreTrackingDataFromCloud() { if (cloudBackupCache.isNotEmpty()) _devices.value = cloudBackupCache }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val requestPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ -> }
        requestPermissionLauncher.launch(arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN))

        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFF00E676), secondary = Color(0xFF29B6F6), background = Color(0xFF0B0F19), surface = Color(0xFF151E2E), onBackground = Color.White, onSurface = Color.White)) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { MainAppNavigation() }
            }
        }
    }
}

@Composable
fun MainAppNavigation() {
    val viewModel: FamilyTrackerViewModel = viewModel()
    val deviceList by viewModel.devices.collectAsState()
    var showAddDeviceDialog by remember { mutableStateOf(false) }
    var newDeviceName by remember { mutableStateOf("") }
    val context = LocalContext.current

    Scaffold(
        topBar = {
            OptIn(ExperimentalMaterial3Api::class)
            TopAppBar(title = { Text("Hub Control Center", fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = Color.White) }, actions = {
                IconButton(onClick = { viewModel.restoreTrackingDataFromCloud() }) { Icon(Icons.Default.CloudDownload, "Restore", tint = Color(0xFF29B6F6)) }
                IconButton(onClick = { viewModel.wipeLocalTrackingData() }) { Icon(Icons.Default.DeleteSweep, "Wipe", tint = Color(0xFFFF5252)) }
            }, colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF151E2E)))
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { showAddDeviceDialog = true }, containerColor = Color(0xFF00E676), contentColor = Color.Black) { Icon(Icons.Default.BluetoothSearching, "Connect") }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(16.dp)) {
            Card(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))) {
                Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Hub, null, tint = Color(0xFF00E676), modifier = Modifier.size(36.dp))
                    Spacer(Modifier.width(16.dp))
                    Column {
                        Text("Active Direct Nodes", color = Color.Gray, fontSize = 12.sp)
                        Text("${deviceList.size} Connected Terminals", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                    }
                }
            }
            if (deviceList.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No Connected Hub Devices.", color = Color.Gray) }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(deviceList, key = { it.id }) { device ->
                        DeviceNodeCard(device = device, onPlaySound = { viewModel.triggerRemoteRingtone(context, device) }, onToggleSaver = { viewModel.toggleRemoteBatterySaver(device.id) })
                    }
                }
            }
        }
        if (showAddDeviceDialog) {
            AlertDialog(
                onDismissRequest = { showAddDeviceDialog = false },
                title = { Text("Instant Bluetooth Link") },
                text = { OutlinedTextField(value = newDeviceName, onValueChange = { newDeviceName = it }, label = { Text("Device Name") }) },
                confirmButton = { Button(onClick = { if (newDeviceName.isNotBlank()) { viewModel.registerNewDeviceViaBluetooth(newDeviceName, context); newDeviceName = ""; showAddDeviceDialog = false } }) { Text("Pair") } },
                containerColor = Color(0xFF151E2E)
            )
        }
    }
}

@Composable
fun DeviceNodeCard(device: ConnectedDevice, onPlaySound: () -> Unit, onToggleSaver: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Color(0xFF151E2E)), shape = RoundedCornerShape(16.dp)) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(44.dp).clip(CircleShape).background(if (device.isBatterySaverActive) Color(0xFFFFB300) else Color(0xFF29B6F6)), contentAlignment = Alignment.Center) { Icon(if (device.isBatterySaverActive) Icons.Default.BatterySaver else Icons.Default.CellTower, null, tint = Color.Black) }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = device.customName, fontWeight = FontWeight.Bold, color = Color.White)
                    Text(text = "${device.simOperator} • ${device.networkType}", color = Color(0xFF00E676), fontSize = 13.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (device.isCharging) Icons.Default.BatteryChargingFull else Icons.Default.BatteryStd, null, tint = Color.Green, modifier = Modifier.size(16.dp))
                        Text("${device.batteryPercentage}%", fontWeight = FontWeight.SemiBold)
                    }
                    Text(text = "Seen: ${device.lastSeen}", fontSize = 11.sp, color = Color.Gray)
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onPlaySound) { Text("Play Sound", fontSize = 12.sp) }
                TextButton(onClick = onToggleSaver) { Text(if (device.isBatterySaverActive) "Eco Saver On" else "Eco Mode", fontSize = 12.sp) }
            }
        }
    }
}

