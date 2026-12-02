package com.splashcontroll.v2.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed class InstallSessionEvent {
    data class PendingUserAction(val confirmIntent: Intent) : InstallSessionEvent()
    data object Success : InstallSessionEvent()
    data object Aborted : InstallSessionEvent()
    data class Failure(val message: String) : InstallSessionEvent()
}

object InstallEventBus {
    private val _events = MutableSharedFlow<InstallSessionEvent>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    fun emit(event: InstallSessionEvent) {
        _events.tryEmit(event)
    }
}

class AppUpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_RESULT) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val statusMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    InstallEventBus.emit(InstallSessionEvent.PendingUserAction(confirmIntent))
                } else {
                    InstallEventBus.emit(InstallSessionEvent.Failure("Não foi possível abrir a confirmação de instalação."))
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                InstallEventBus.emit(InstallSessionEvent.Success)
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                InstallEventBus.emit(InstallSessionEvent.Aborted)
            }
            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                InstallEventBus.emit(
                    InstallSessionEvent.Failure("Conflito de assinatura com a versão instalada. Desinstala primeiro e volta a instalar.")
                )
            }
            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                InstallEventBus.emit(
                    InstallSessionEvent.Failure("Sem espaço suficiente no telemóvel para instalar a atualização.")
                )
            }
            else -> {
                val detail = statusMessage.ifBlank { "Erro ao instalar a atualização (código $status)." }
                InstallEventBus.emit(InstallSessionEvent.Failure(detail))
            }
        }
    }

    companion object {
        const val ACTION_INSTALL_RESULT = "com.splashcontroll.v2.ACTION_INSTALL_RESULT"
    }
}
