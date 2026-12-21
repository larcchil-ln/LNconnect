package com.lnconnect.app.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

enum class CallAudioRoute(val label: String) {
    EARPIECE("Ponsel"),
    SPEAKER("Speaker"),

    /** Speaker / headphone Bluetooth lewat A2DP: suara keluar di Bluetooth, mikrofon tetap mikrofon HP. */
    BT_SPEAKER("Speaker BT"),

    /** Headset Bluetooth lewat SCO/HFP (mikrofon ikut headset). */
    BLUETOOTH("Headset BT")
}

/** Dipakai CallAudioController untuk mengarahkan suara WebRTC (diimplementasi WebRtcCallClient). */
interface CallAudioSink {
    /** true bila AudioTrack WebRTC memakai USAGE_MEDIA (dibangun saat ada speaker A2DP). */
    val playoutIsMedia: Boolean

    /** Arahkan suara lawan bicara ke perangkat tertentu; null = rute bawaan Android. */
    fun setPlayoutDevice(device: AudioDeviceInfo?)

    /** Pilih mikrofon tertentu; null = rute bawaan Android. */
    fun setRecordDevice(device: AudioDeviceInfo?)
}

@Singleton
class CallAudioController @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var focusRequest: AudioFocusRequest? = null
    private var previousMode: Int = AudioManager.MODE_NORMAL
    private var previousSpeaker: Boolean = false

    private var ringtone: Ringtone? = null
    private var ringbackJob: Job? = null
    private var toneGenerator: ToneGenerator? = null

    private val _currentRoute = MutableStateFlow(CallAudioRoute.EARPIECE)
    val currentRoute: StateFlow<CallAudioRoute> = _currentRoute.asStateFlow()

    private val _hasBluetooth = MutableStateFlow(false)
    val hasBluetooth: StateFlow<Boolean> = _hasBluetooth.asStateFlow()

    private val _hasBtSpeaker = MutableStateFlow(false)
    val hasBtSpeaker: StateFlow<Boolean> = _hasBtSpeaker.asStateFlow()

    /** Diisi CallManager: jembatan ke AudioTrack / mikrofon WebRTC. */
    @Volatile
    var sink: CallAudioSink? = null

    // Speaker A2DP terlihat selama panggilan ini. Sengaja "lengket": di mode komunikasi Android bisa
    // menyembunyikan A2DP dari daftar perangkat walau speaker masih tersambung.
    @Volatile
    private var a2dpSeen = false
    private var a2dpMiss = 0
    private var callActive = false
    private var preferSpeakerAtStart = false
    private var reconcileJob: Job? = null
    private var devicesWatched = false

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            if (!callActive) return
            val a2dp = addedDevices?.any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP } == true
            if (a2dp && !a2dpSeen) {
                // Speaker Bluetooth baru tersambung di tengah panggilan.
                a2dpSeen = true
                _hasBtSpeaker.value = true
                if (_currentRoute.value == CallAudioRoute.EARPIECE) setAudioRoute(CallAudioRoute.BT_SPEAKER)
            }
            refreshBluetoothAvailability()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            // Speaker dicabut ditangani loop pemeriksa (reconcileJob) supaya tidak salah deteksi
            // saat daftar perangkat berubah karena pergantian mode audio.
            if (callActive) refreshBluetoothAvailability()
        }
    }

    /** Dipakai WebRtcCallClient untuk menentukan konfigurasi audio sebelum panggilan dibuat. */
    fun isBtSpeakerAvailable(): Boolean = a2dpSeen

    fun startCommunicationAudio(preferSpeaker: Boolean) {
        val am = audioManager ?: return
        runCatching {
            previousMode = am.mode
            previousSpeaker = am.isSpeakerphoneOn
            preferSpeakerAtStart = preferSpeaker
            callActive = true
            a2dpMiss = 0

            // Cek speaker A2DP SEBELUM mode komunikasi menyala.
            a2dpSeen = a2dpPresent(am)
            _hasBtSpeaker.value = a2dpSeen

            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()

            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener {}
                .build()
            focusRequest = req
            am.requestAudioFocus(req)

            refreshBluetoothAvailability()
            watchDevices(am)
            val initialRoute = when {
                a2dpSeen -> CallAudioRoute.BT_SPEAKER      // suara ke speaker BT, mic tetap HP
                _hasBluetooth.value -> CallAudioRoute.BLUETOOTH
                preferSpeaker -> CallAudioRoute.SPEAKER
                else -> CallAudioRoute.EARPIECE
            }
            setAudioRoute(initialRoute)
        }
    }

    fun setAudioRoute(route: CallAudioRoute) {
        val am = audioManager ?: return
        _currentRoute.value = route
        runCatching {
            if (route == CallAudioRoute.BT_SPEAKER) routeBtSpeaker(am) else routeCommunication(am, route)
        }
        applyDevices()
        if (route == CallAudioRoute.BT_SPEAKER) startReconcile() else stopReconcile()
    }

    /**
     * Speaker Bluetooth (A2DP): mode NORMAL + tanpa communication device, jadi Android TIDAK menarik
     * mikrofon ke Bluetooth SCO dan mikrofon tetap mikrofon HP. Suara lawan bicara diarahkan ke A2DP
     * lewat applyDevices().
     */
    @Suppress("DEPRECATION")
    private fun routeBtSpeaker(am: AudioManager) {
        a2dpMiss = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.clearCommunicationDevice()
        } else {
            am.stopBluetoothSco()
            am.isBluetoothScoOn = false
            am.isSpeakerphoneOn = false
        }
        am.mode = AudioManager.MODE_NORMAL
    }

    private fun routeCommunication(am: AudioManager, route: CallAudioRoute) {
        if (am.mode != AudioManager.MODE_IN_COMMUNICATION) am.mode = AudioManager.MODE_IN_COMMUNICATION
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val targetType = when (route) {
                CallAudioRoute.SPEAKER -> AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                CallAudioRoute.BLUETOOTH -> AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                else -> AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
            }
            val devices = am.availableCommunicationDevices
            val match = devices.firstOrNull { it.type == targetType }
                ?: if (route == CallAudioRoute.BLUETOOTH) {
                    devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLE_HEADSET }
                } else null
            if (match != null) {
                am.setCommunicationDevice(match)
            } else {
                am.clearCommunicationDevice()
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = route == CallAudioRoute.SPEAKER
            }
        } else {
            @Suppress("DEPRECATION")
            when (route) {
                CallAudioRoute.BLUETOOTH -> {
                    if (hasBluetoothPermission()) {
                        am.isSpeakerphoneOn = false
                        am.startBluetoothSco()
                        am.isBluetoothScoOn = true
                    }
                }
                CallAudioRoute.SPEAKER -> {
                    am.isBluetoothScoOn = false
                    am.stopBluetoothSco()
                    am.isSpeakerphoneOn = true
                }
                else -> {
                    am.isBluetoothScoOn = false
                    am.stopBluetoothSco()
                    am.isSpeakerphoneOn = false
                }
            }
        }
    }

    /**
     * Arahkan AudioTrack / mikrofon WebRTC secara eksplisit sesuai rute.
     * - Track USAGE_MEDIA (dibangun saat ada speaker A2DP) tidak ikut communication device, jadi semua
     *   rute harus disebut eksplisit supaya "Speaker" / "Ponsel" tidak malah keluar di Bluetooth.
     * - Track USAGE_VOICE_COMMUNICATION (panggilan tanpa A2DP) dibiarkan rute bawaan, kecuali saat
     *   speaker BT tersambung di tengah panggilan.
     * - Rute Speaker BT: mikrofon dikunci ke mikrofon bawaan HP.
     */
    private fun applyDevices() {
        val am = audioManager ?: return
        val s = sink ?: return
        runCatching {
            val route = _currentRoute.value
            val outs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val explicit = s.playoutIsMedia || route == CallAudioRoute.BT_SPEAKER
            val wantOut: AudioDeviceInfo? = if (!explicit) null else when (route) {
                CallAudioRoute.SPEAKER -> outs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                CallAudioRoute.EARPIECE -> outs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                CallAudioRoute.BT_SPEAKER -> outs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
                CallAudioRoute.BLUETOOTH -> outs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
                    ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        outs.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLE_HEADSET }
                    } else null
            }
            s.setPlayoutDevice(wantOut)

            val wantIn: AudioDeviceInfo? = if (route == CallAudioRoute.BT_SPEAKER) {
                am.getDevices(AudioManager.GET_DEVICES_INPUTS)
                    .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }
            } else null
            s.setRecordDevice(wantIn)
        }
    }

    /** Dipanggil WebRtcCallClient saat AudioTrack mulai memutar (track baru dibuat di sini). */
    fun onPlayoutStarted() {
        if (!callActive) return
        applyDevices()
        scope.launch {
            delay(400)
            if (callActive) applyDevices()
        }
    }

    /** Selama rute Speaker BT: jaga mode NORMAL, ulangi pengarahan, dan deteksi speaker dicabut. */
    private fun startReconcile() {
        reconcileJob?.cancel()
        reconcileJob = scope.launch {
            while (isActive) {
                delay(1_000)
                val am = audioManager ?: break
                try {
                    if (am.mode != AudioManager.MODE_NORMAL) am.mode = AudioManager.MODE_NORMAL
                    if (a2dpPresent(am)) {
                        a2dpMiss = 0
                    } else if (++a2dpMiss >= 3) {
                        onBtSpeakerLost()
                        break
                    }
                    applyDevices()
                } catch (e: Throwable) {
                    // abaikan; dicoba lagi pada putaran berikutnya
                }
            }
        }
    }

    private fun stopReconcile() {
        reconcileJob?.cancel()
        reconcileJob = null
    }

    private fun onBtSpeakerLost() {
        a2dpSeen = false
        _hasBtSpeaker.value = false
        setAudioRoute(if (preferSpeakerAtStart) CallAudioRoute.SPEAKER else CallAudioRoute.EARPIECE)
    }

    private fun a2dpPresent(am: AudioManager): Boolean = runCatching {
        am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
    }.getOrDefault(false)

    private fun watchDevices(am: AudioManager) {
        if (devicesWatched) return
        runCatching {
            am.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
            devicesWatched = true
        }
    }

    private fun unwatchDevices() {
        if (!devicesWatched) return
        runCatching { audioManager?.unregisterAudioDeviceCallback(deviceCallback) }
        devicesWatched = false
    }

    fun refreshBluetoothAvailability() {
        val am = audioManager ?: return
        val bt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.availableCommunicationDevices.any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
            }
        } else {
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
            }
        }
        _hasBluetooth.value = bt
    }

    fun startIncomingRingtone() {
        stopTones()
        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val rt = RingtoneManager.getRingtone(context, uri)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                rt?.isLooping = true
            }
            rt?.play()
            ringtone = rt
        }
        runCatching {
            val vibrator = getVibrator()
            val pattern = longArrayOf(0, 600, 700, 600, 900)
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        }
    }

    private var connectingJob: Job? = null
    private var savedCallVolume: Int? = null

    /** Nada berdering di penelepon; dibuat keras kalau memakai loudspeaker. */
    fun startOutgoingRingback() {
        stopTones()
        ringbackJob = scope.launch {
            while (isActive) {
                runCatching {
                    val route = _currentRoute.value
                    val loud = route == CallAudioRoute.SPEAKER || route == CallAudioRoute.BT_SPEAKER
                    boostCallVolume(route == CallAudioRoute.SPEAKER)
                    val stream = if (route == CallAudioRoute.BT_SPEAKER) AudioManager.STREAM_MUSIC
                        else AudioManager.STREAM_VOICE_CALL
                    // Dibuat ulang tiap putaran supaya ikut saat speaker dinyalakan/dimatikan.
                    toneGenerator?.release()
                    toneGenerator = ToneGenerator(stream, if (loud) ToneGenerator.MAX_VOLUME else 55)
                    toneGenerator?.startTone(ToneGenerator.TONE_SUP_RINGTONE, 1000)
                }
                delay(3200)
            }
        }
    }

    private fun boostCallVolume(speaker: Boolean) {
        val am = audioManager ?: return
        if (!speaker) {
            restoreCallVolume()
        } else if (savedCallVolume == null) {
            savedCallVolume = am.getStreamVolume(AudioManager.STREAM_VOICE_CALL)
            am.setStreamVolume(
                AudioManager.STREAM_VOICE_CALL,
                am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL),
                0
            )
        }
    }

    private fun restoreCallVolume() {
        val volume = savedCallVolume ?: return
        savedCallVolume = null
        runCatching { audioManager?.setStreamVolume(AudioManager.STREAM_VOICE_CALL, volume, 0) }
    }

    /** "Tut-tut" pendek selama menghubungkan. */
    fun startConnectingTone() {
        connectingJob?.cancel()
        connectingJob = scope.launch {
            var tg: ToneGenerator? = null
            try {
                tg = runCatching { ToneGenerator(AudioManager.STREAM_VOICE_CALL, 70) }.getOrNull()
                while (isActive) {
                    delay(400)
                    tg?.startTone(ToneGenerator.TONE_PROP_BEEP2, 250)
                    delay(1_100)
                }
            } finally {
                tg?.release()
            }
        }
    }

    fun stopConnectingTone() {
        connectingJob?.cancel()
        connectingJob = null
    }

    /** Nada terputus. Sengaja tidak ikut dihentikan release(). */
    fun playEndTone() {
        scope.launch {
            delay(250)
            val tg = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 80) }.getOrNull()
                ?: return@launch
            tg.startTone(ToneGenerator.TONE_CDMA_CALLDROP_LITE, 900)
            delay(1_100)
            tg.release()
        }
    }

    fun stopTones() {
        runCatching { ringtone?.stop() }
        ringtone = null
        ringbackJob?.cancel()
        ringbackJob = null
        runCatching {
            toneGenerator?.stopTone()
            toneGenerator?.release()
        }
        toneGenerator = null
        restoreCallVolume()
        runCatching { getVibrator()?.cancel() }
    }

    fun release() {
        callActive = false
        stopReconcile()
        unwatchDevices()
        runCatching {
            sink?.setPlayoutDevice(null)
            sink?.setRecordDevice(null)
        }
        a2dpSeen = false
        a2dpMiss = 0
        _hasBtSpeaker.value = false
        stopConnectingTone()
        stopTones()
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                am.stopBluetoothSco()
                @Suppress("DEPRECATION")
                am.isBluetoothScoOn = false
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = previousSpeaker
            }
            am.mode = previousMode
            focusRequest?.let { am.abandonAudioFocusRequest(it) }
            focusRequest = null
        }
        _currentRoute.value = CallAudioRoute.EARPIECE
    }

    private fun getVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun hasBluetoothPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else true
    }
}
