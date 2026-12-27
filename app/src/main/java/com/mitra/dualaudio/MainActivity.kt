package com.mitra.dualaudio

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        buildScreen()
        refreshDevices()
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 41)
        }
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
            text = "USB-C + Bluetooth audio device checker"
            textSize = 14f
            setTextColor(0xFFB8C4D8.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 28)
        }
        status = TextView(this).apply {
            text = "Ready"
            textSize = 16f
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(0, 12, 0, 16)
        }
        val choose = makeButton("Choose music file") { chooseAudio() }
        val play = makeButton("Play") { startPlayback() }
        val pause = makeButton("Pause") { pausePlayback() }
        val refresh = makeButton("Refresh audio devices") { refreshDevices() }
        deviceList = TextView(this).apply {
            textSize = 15f
            setTextColor(0xFFE4EAF4.toInt())
            setPadding(0, 20, 0, 16)
        }
        val note = TextView(this).apply {
            text = "Important: Android/ColorOS controls audio routing. This app can detect connected outputs and play music, but it cannot force the same sound to USB-C and Bluetooth at the same time. Simultaneous playback depends on phone support."
            textSize = 13f
            setTextColor(0xFFFFD28A.toInt())
            setPadding(0, 22, 0, 0)
        }
        root.addView(title)
        root.addView(subtitle)
        root.addView(status)
        root.addView(choose)
        root.addView(play)
        root.addView(pause)
        root.addView(refresh)
        root.addView(deviceList)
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
                    status.text = "Ready to play: $selectedName"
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

    private fun startPlayback() {
        val current = player
        if (current == null) {
            Toast.makeText(this, "First choose a music file", Toast.LENGTH_SHORT).show()
            return
        }
        try {
            if (!current.isPlaying) current.start()
            status.text = "Playing: $selectedName"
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

    private fun refreshDevices() {
        val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
        val lines = devices.map { device ->
            val kind = when (device.type) {
                AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE -> "USB audio"
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Wired audio"
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth audio"
                else -> "Other output"
            }
            val name = if (Build.VERSION.SDK_INT >= 31 &&
                checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED &&
                kind == "Bluetooth audio"
            ) "Bluetooth device" else device.productName?.toString() ?: "Audio device"
            "• $kind — $name"
        }
        deviceList.text = if (lines.isEmpty()) {
            "No external audio output detected. Connect your earphones and refresh."
        } else {
            "Detected audio outputs:\n" + lines.joinToString("\n")
        }
    }

    private fun releasePlayer() {
        try { player?.release() } catch (_: Exception) { }
        player = null
    }

    override fun onDestroy() {
        releasePlayer()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41) refreshDevices()
    }
}
