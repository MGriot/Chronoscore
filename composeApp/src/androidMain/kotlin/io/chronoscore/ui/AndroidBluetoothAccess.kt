package io.chronoscore.ui

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import io.chronoscore.party.BluetoothPartyHost
import io.chronoscore.ui.dialogs.BluetoothAccess

/**
 * What hosting over Bluetooth needs from the person: the Nearby devices permission (Android 12
 * and later), then Bluetooth on. Create it during Activity.onCreate, before the activity starts.
 */
class AndroidBluetoothAccess(private val activity: ComponentActivity) : BluetoothAccess {
    private var pending: ((Boolean) -> Unit)? = null

    private val permissions = activity.registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.isNotEmpty() && granted.values.all { it }) turnOn() else finish(false)
    }

    private val enabling = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        finish(isOn())
    }

    override fun ask(onResult: (Boolean) -> Unit) {
        pending = onResult
        val missing = BluetoothPartyHost.missingPermissions(activity)
        if (missing.isNotEmpty()) permissions.launch(missing.toTypedArray()) else turnOn()
    }

    @SuppressLint("MissingPermission") // asked for just before
    private fun turnOn() {
        if (isOn()) return finish(true)
        runCatching { enabling.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }.onFailure { finish(false) }
    }

    private fun isOn(): Boolean = activity.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled == true

    private fun finish(ok: Boolean) {
        val callback = pending ?: return
        pending = null
        callback(ok)
    }
}
