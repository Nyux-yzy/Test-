package com.example.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import kotlin.math.roundToInt

data class ShizukuStatus(
    val isShizukuInstalled: Boolean = false,
    val isBinderAlive: Boolean = false,
    val hasPermission: Boolean = false,
    val isServiceBound: Boolean = false,
    val uidLabel: String = "Não conectado",
    val reducedGraphicsScale: Float = 1.0f,
    val highDpiBoostEnabled: Boolean = false,
    val lastCommandResult: String? = null
) {
    val isReady: Boolean
        get() = isBinderAlive && hasPermission
}

object ShizukuBridge {
    private const val REQUEST_CODE_SHIZUKU = 2026
    private const val SHIZUKU_MANAGER_PKG = "moe.shizuku.manager"

    private val _status = MutableStateFlow(ShizukuStatus())
    val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    private var privilegedService: IZayonPrivilegedService? = null
    private var listenersRegistered = false
    private var appContext: Context? = null

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(BuildConfig.APPLICATION_ID, ZayonPrivilegedService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("zayon_shizuku")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
            .tag("zayon_priv_service")
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder != null && binder.isBinderAlive) {
                privilegedService = IZayonPrivilegedService.Stub.asInterface(binder)
                _status.update {
                    it.copy(
                        isServiceBound = true,
                        lastCommandResult = "Serviço Shizuku conectado (${it.uidLabel})"
                    )
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            privilegedService = null
            _status.update { it.copy(isServiceBound = false) }
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatus()
        bindIfAuthorized()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        privilegedService = null
        _status.update {
            it.copy(
                isBinderAlive = false,
                isServiceBound = false,
                uidLabel = "Shizuku parado"
            )
        }
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_SHIZUKU) {
                val granted = grantResult == PackageManager.PERMISSION_GRANTED
                refreshStatus()
                if (granted) {
                    bindIfAuthorized()
                }
            }
        }

    fun init(context: Context) {
        appContext = context.applicationContext
        if (!listenersRegistered) {
            listenersRegistered = true
            runCatching {
                Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
                Shizuku.addBinderDeadListener(binderDeadListener)
                Shizuku.addRequestPermissionResultListener(permissionResultListener)
            }
        }
        refreshStatus()
        bindIfAuthorized()
    }

    fun refreshStatus() {
        val ctx = appContext
        val installed = if (ctx != null) {
            runCatching {
                ctx.packageManager.getPackageInfo(SHIZUKU_MANAGER_PKG, 0)
                true
            }.getOrDefault(false)
        } else {
            false
        }

        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val granted = if (alive) {
            runCatching {
                !Shizuku.isPreV11() &&
                    Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        } else {
            false
        }
        val uidLabel = if (alive) {
            val uid = runCatching { Shizuku.getUid() }.getOrDefault(-1)
            when (uid) {
                0 -> "Root (UID 0)"
                2000 -> "ADB Shell (UID 2000)"
                else -> if (uid >= 0) "UID $uid" else "Ativo"
            }
        } else {
            "Shizuku inativo"
        }

        _status.update {
            it.copy(
                isShizukuInstalled = installed,
                isBinderAlive = alive,
                hasPermission = granted,
                uidLabel = uidLabel
            )
        }
    }

    fun requestPermission() {
        refreshStatus()
        val alive = _status.value.isBinderAlive
        if (!alive) {
            _status.update {
                it.copy(lastCommandResult = "Abra o app Shizuku e inicie o serviço primeiro.")
            }
            return
        }
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            bindIfAuthorized()
            return
        }
        runCatching {
            Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
        }.onFailure { err ->
            _status.update {
                it.copy(lastCommandResult = "Falha ao pedir permissão Shizuku: ${err.message}")
            }
        }
    }

    fun openShizukuApp(context: Context): Boolean {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_MANAGER_PKG)
            ?: return false
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(launchIntent)
            true
        }.getOrDefault(false)
    }

    fun bindIfAuthorized() {
        val alive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val granted = alive && runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

        if (alive && granted && privilegedService == null) {
            runCatching {
                Shizuku.bindUserService(userServiceArgs, serviceConnection)
            }
        }
    }

    suspend fun applyHighSensitivity(
        sensiX: Float,
        sensiY: Float,
        highDpiBoost: Boolean
    ): String = withContext(Dispatchers.IO) {
        bindIfAuthorized()
        val service = privilegedService
        if (service == null) {
            val msg = "Autorize e conecte o Shizuku primeiro."
            _status.update { it.copy(lastCommandResult = msg) }
            return@withContext msg
        }

        val avgSensi = ((sensiX + sensiY) / 2f).coerceIn(0.5f, 5.0f)
        // Map 0.50x..5.00x into Android pointer_speed 0..7
        val pointerSpeed = (((avgSensi - 0.5f) / 4.5f) * 7f).roundToInt().coerceIn(0, 7)

        val currentDensity = appContext?.resources?.displayMetrics?.densityDpi ?: 420
        val targetDpi = if (highDpiBoost) {
            // Lowering logical density increases virtual DPI (smaller width = higher swipe sensitivity)
            (currentDensity * 0.78f).roundToInt().coerceIn(240, 480)
        } else {
            -1
        }

        val result = runCatching {
            service.applyTouchAndDpi(pointerSpeed, targetDpi)
        }.getOrElse { "Erro Shizuku: ${it.message}" }

        _status.update {
            it.copy(
                highDpiBoostEnabled = highDpiBoost,
                lastCommandResult = result
            )
        }
        result
    }

    suspend fun resetSensitivity(): String = withContext(Dispatchers.IO) {
        bindIfAuthorized()
        val service = privilegedService ?: return@withContext "Shizuku não conectado."
        val result = runCatching { service.resetTouchAndDpi() }
            .getOrElse { "Erro Shizuku: ${it.message}" }
        _status.update {
            it.copy(highDpiBoostEnabled = false, lastCommandResult = result)
        }
        result
    }

    suspend fun applyReducedGraphics(
        packageName: String,
        scaleFactor: Float,
        performanceMode: Boolean = true
    ): String = withContext(Dispatchers.IO) {
        bindIfAuthorized()
        val service = privilegedService
        if (service == null) {
            val msg = "Autorize e conecte o Shizuku primeiro."
            _status.update { it.copy(lastCommandResult = msg) }
            return@withContext msg
        }

        val result = runCatching {
            service.applyReducedGraphics(packageName, scaleFactor, performanceMode)
        }.getOrElse { "Erro Shizuku: ${it.message}" }

        _status.update {
            it.copy(
                reducedGraphicsScale = scaleFactor,
                lastCommandResult = result
            )
        }
        result
    }

    suspend fun resetReducedGraphics(packageName: String): String = withContext(Dispatchers.IO) {
        bindIfAuthorized()
        val service = privilegedService ?: return@withContext "Shizuku não conectado."
        val result = runCatching { service.resetReducedGraphics(packageName) }
            .getOrElse { "Erro Shizuku: ${it.message}" }
        _status.update {
            it.copy(reducedGraphicsScale = 1.0f, lastCommandResult = result)
        }
        result
    }
}
