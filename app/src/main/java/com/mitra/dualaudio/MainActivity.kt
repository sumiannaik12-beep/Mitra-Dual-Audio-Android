package com.mitra.dualaudio

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var audioManager: AudioManager
    private lateinit var status: TextView
    private lateinit var deviceList: TextView
    private var player: MediaPlayer? = null
    private var selectedName = "No song selected"
    private var selectedOutput: AudioDeviceInfo? = null
    private var bluetoothOutput: AudioDeviceInfo? = null
    private var usbOutput: AudioDeviceInfo? = null

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = refreshDevices()
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            if (selectedOutput != null && !selectedOutput!!.isConnectedNow()) selectedOutput = null
            refreshDevices()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        buildScreen()
        refreshDevices()
        if (Build.VERSION.SDK_INT >= 23) audioManager.registerAudioDeviceCallback(deviceCallback, null)
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 41)
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 36, 28, 24)
            setBackgroundColor(0xFF101827.toInt())
        }
        val title = TextView(this).apply {
            text = "Mitra Dual Audio"
            textSize = 27f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "Bluetooth + USB-C wired compatibility test"
            textSize = 14f
            setTextColor(0xFFB8C4D8.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 28)
        }
        status = TextView(this).apply {
            text = "Connect both earphones, then refresh."
            textSize = 16f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 12, 0, 16)
        }
        deviceList = TextView(this).apply {
            textSize = 15f
            setTextColor(0xFFE4EAF4.toInt())
            setPadding(0, 20, 0, 16)
        }
        root.addView(title)
        root.addView(subtitle)
        root.addView(status)
        root.addView(deviceList)
        root.addView(makeButton("Choose music file") { chooseAudio() })
        root.addView(makeButton("Test Bluetooth output") { selectOutput(bluetoothOutput, "Bluetooth") })
        root.addView(makeButton("Test USB-C wired output") { selectOutput(usbOutput, "USB-C") })
        root.addView(makeButton("Play selected output") { startPlayback() })
        root.addView(makeButton("Pause") { pausePlayback() })
        root.addView(makeButton("Refresh connected devices") { refreshDevices() })
        val note = TextView(this).apply {
            text = "These buttons test each output separately. Android/ColorOS controls routing; this app cannot force simultaneous Bluetooth + USB-C playback. If ColorOS blocks two routes, an ordinary app cannot override that system restriction."
            textSize = 13f
            setTextColor(0xFFFFD28A.toInt())
            setPadding(0, 22, 0, 0)
        }
        root.addView(note)
        setContentView(root)
    }

    private fun makeButton(label: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener { action() }
        }

    private fun chooseAudio() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "audio/*"
        }
        startActivityForResult(intent, 20)
    }

    @Deprecated("Deprecated by Android but retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 20 && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) { }
            releasePlayer()
            player = MediaPlayer().apply {
                setDataSource(this@MainActivity, uri)
                setOnPreparedListener {
                    selectedName = uri.lastPathSegment ?: "Selected audio"
                    applySelectedOutput()
                    status.text = "Ready: $selectedName"
                }
                setOnCompletionListener { status.text = "Playback finished" }
                setOnErrorListener { _, _, _ ->
                    status.text = "Could not play this file"
                    true
                }
                prepareAsync()
            }
            status.text = "Loading audio..."
        }
    }

    private fun selectOutput(device: AudioDeviceInfo?, label: String) {
        if (device == null || !device.isConnectedNow()) {
            Toast.makeText(this, "$label output not detected. Connect it and refresh.", Toast.LENGTH_SHORT).show()
            return
        }
        selectedOutput = device
        applySelectedOutput()
        status.text = "$label selected for individual test. Choose a song and tap Play."
    }

    private fun applySelectedOutput() {
        if (Build.VERSION.SDK_INT >= 23) {
            try {
                val device = selectedOutput
                if (device != null && device.isConnectedNow()) {
                    val accepted = player?.setPreferredDevice(device)
                    if (accepted == false) status.text = "Phone did not accept this output route."
                }
            } catch (_: Exception) {
                status.text = "This output route is not available on this phone."
            }
        }
    }

    private fun startPlayback() {
        val current = player
        if (current == null) {
            Toast.makeText(this, "First choose a music file", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            applySelectedOutput()
            if (!current.isPlaying) current.start()
            status.text = "Testing: $selectedName"
        } catch (_: Exception) {
            status.text = "Audio is still loading. Try again."
        }
    }

    private fun pausePlayback() {
        try {
            if (player?.isPlaying == true) player?.pause()
            status.text = "Paused"
        } catch (_: Exception) {
            status.text = "Nothing is playing"
        }
    }

    private fun AudioDeviceInfo.isConnectedNow(): Boolean =
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.id == this.id }

    private fun refreshDevices() {
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        bluetoothOutput = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        }
        usbOutput = devices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_DEVICE
        }
        val btName = bluetoothOutput?.productName?.toString() ?: "Not connected"
        val usbName = usbOutput?.productName?.toString() ?: "Not connected"
        deviceList.text = "BLUETOOTH: $btName\nUSB-C WIRED: $usbName\n\n" +
            if (bluetoothOutput != null && usbOutput != null) {
                "Both devices are detected. Test each output separately below."
            } else {
                "Connect both earphones to check whether the phone detects them."
            }
    }

    private fun releasePlayer() {
        try { player?.release() } catch (_: Exception) { }
        player = null
    }

    override fun onDestroy() {
        releasePlayer()
        if (Build.VERSION.SDK_INT >= 23) audioManager.unregisterAudioDeviceCallback(deviceCallback)
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41) refreshDevices()
    }
}
