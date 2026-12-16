package com.lnconnect.app.call

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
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
    BLUETOOTH("Bluetooth")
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

    fun startCommunicationAudio(preferSpeaker: Boolean) {
        val am = audioManager ?: return
        runCatching {
            previousMode = am.mode
            previousSpeaker = am.isSpeakerphoneOn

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

            am.mode = AudioManager.MODE_IN_COMMUNICATION
            refreshBluetoothAvailability()
            val initialRoute = when {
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val targetType = when (route) {
                    CallAudioRoute.SPEAKER -> AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                    CallAudioRoute.BLUETOOTH -> AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                    CallAudioRoute.EARPIECE -> AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                }
                val devices = am.availableCommunicationDevices
                val match = devices.firstOrNull { it.type == targetType }
                    ?: if (route == CallAudioRoute.BLUETOOTH) {
                        devices.firstOrNull {
                            it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                        }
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
                    CallAudioRoute.EARPIECE -> {
                        am.isBluetoothScoOn = false
                        am.stopBluetoothSco()
                        am.isSpeakerphoneOn = false
                    }
                }
            }
        }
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

    fun startOutgoingRingback() {
        stopTones()
        ringbackJob = scope.launch {
            runCatching {
                val tg = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 55)
                toneGenerator = tg
                while (isActive) {
                    tg.startTone(ToneGenerator.TONE_SUP_RINGTONE, 1000)
                    delay(3200)
                }
            }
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
        runCatching { getVibrator()?.cancel() }
    }

    fun release() {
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
