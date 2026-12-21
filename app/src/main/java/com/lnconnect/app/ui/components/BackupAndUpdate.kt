package com.lnconnect.app.ui.components

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lnconnect.app.BuildConfig
import com.lnconnect.app.data.api.E2eeApi
import com.lnconnect.app.data.crypto.E2eeManager
import com.lnconnect.app.data.repo.ChatRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val e2ee: E2eeManager,
    private val chats: ChatRepository
) : ViewModel() {
    var exists by mutableStateOf<Boolean?>(null)
        private set
    var message by mutableStateOf("")
        private set
    var busy by mutableStateOf(false)
        private set

    fun load() = run("") { exists = e2ee.hasBackup() }

    /** Mengganti cadangan lama; pesan yang hanya ada di cadangan itu tidak bisa dipulihkan lagi. */
    fun startNew() { exists = false }

    fun save(pin: String) = run("Cadangan tersimpan.") {
        e2ee.saveBackup(pin)
        exists = true
    }

    fun restore(pin: String) = run("Berhasil dipulihkan.") {
        e2ee.restoreBackup(pin)
        chats.resyncAfterRestore()
    }

    private fun run(done: String, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = "Memproses..."
        viewModelScope.launch {
            message = runCatching { block() }.fold(
                { done },
                { if (it is javax.crypto.AEADBadTagException) "PIN salah." else "Gagal. Coba lagi." }
            )
            busy = false
        }
    }
}

@Composable
fun KeyBackupDialog(onDismiss: () -> Unit, vm: BackupViewModel = hiltViewModel()) {
    var pin by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.load() }
    val ready = pin.length >= 8 && !vm.busy && vm.exists != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cadangan kunci chat") },
        text = {
            Column {
                Text(
                    if (vm.exists == true) "Masukkan PIN untuk memulihkan pesan lama."
                    else "Buat PIN minimal 8 karakter. Kalau lupa, cadangan tidak bisa dibuka."
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation()
                )
                if (vm.exists == true) TextButton(onClick = vm::startNew) { Text("Lupa PIN? Buat cadangan baru") }
                Text(vm.message)
            }
        },
        confirmButton = {
            TextButton(enabled = ready, onClick = { if (vm.exists == true) vm.restore(pin) else vm.save(pin) }) {
                Text(if (vm.exists == true) "Pulihkan" else "Simpan")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Tutup") } }
    )
}

@HiltViewModel
class UpdateViewModel @Inject constructor(
    private val api: E2eeApi,
    @ApplicationContext private val context: Context
) : ViewModel() {
    var available by mutableStateOf(false)
        private set
    var status by mutableStateOf("Versi baru tersedia. Chat dan kunci tetap aman.")
        private set
    var busy by mutableStateOf(false)
        private set

    fun check() {
        viewModelScope.launch {
            val latest = runCatching { api.latestApp().body()?.versionCode }.getOrNull() ?: 0
            available = latest > BuildConfig.VERSION_CODE
        }
    }

    fun dismiss() { available = false }

    fun update() {
        busy = true
        status = "Mengunduh..."
        viewModelScope.launch {
            runCatching {
                val apk = File(context.cacheDir, "update.apk")
                withContext(Dispatchers.IO) {
                    val body = api.downloadApk().body() ?: error("kosong")
                    body.byteStream().use { input -> apk.outputStream().use { input.copyTo(it) } }
                }
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
                context.startActivity(
                    Intent(Intent.ACTION_VIEW)
                        .setDataAndType(uri, "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }.onSuccess { status = "Ketuk Perbarui lagi bila pemasang belum terbuka." }
                .onFailure { status = "Unduhan gagal. Coba lagi." }
            busy = false
        }
    }
}

/** Muncul saat aplikasi dibuka bila ada APK yang lebih baru. */
@Composable
fun UpdatePrompt(vm: UpdateViewModel = hiltViewModel()) {
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) vm.check()
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    if (!vm.available) return
    AlertDialog(
        onDismissRequest = vm::dismiss,
        title = { Text("Pembaruan LNConnect") },
        text = { Text(vm.status) },
        confirmButton = { TextButton(enabled = !vm.busy, onClick = vm::update) { Text("Perbarui") } },
        dismissButton = { TextButton(onClick = vm::dismiss) { Text("Nanti") } }
    )
}
