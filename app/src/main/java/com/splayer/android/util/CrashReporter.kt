package com.splayer.android.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.splayer.android.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

/**
 * 全局异常捕获。
 *
 * - 所有线程的未捕获异常都会写入本地文件并暴露给 UI（首页可查看）。
 * - 子线程异常只记录，不结束进程。
 * - 主线程异常记录后安排重启到首页再退出，避免系统「应用已停止」弹窗，
 *   电视等不便调试的设备上可以直接在首页看到崩溃原因。
 */
object CrashReporter {
    private const val TAG = "CrashReporter"
    private const val MAX_RECORDS = 60
    private val gson = Gson()
    private val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

    private val _records = MutableStateFlow<List<CrashRecord>>(emptyList())
    val records: StateFlow<List<CrashRecord>> = _records.asStateFlow()

    private var crashFile: File? = null
    private var appContext: Context? = null
    private var installed = false
    private var restartOnMainCrash = true

    fun install(context: Context) {
        if (installed) return
        installed = true
        val ctx = context.applicationContext
        appContext = ctx
        val dir = File(ctx.filesDir, "crash-reports")
        runCatching { if (!dir.exists()) dir.mkdirs() }
        crashFile = File(dir, "records.json")
        load()

        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val record = CrashRecord(
                time = timeFormat.format(Date()),
                thread = thread.name,
                name = throwable.javaClass.name,
                message = throwable.message ?: "(无错误信息)",
                stack = throwable.stackTraceToString()
            )
            record(record)
            Log.e(TAG, "未捕获异常 [${thread.name}] ${record.name}: ${record.message}", throwable)

            // 零崩溃护栏：协程（scope.launch / LaunchedEffect）里未捕获的异常会经
            // kotlinx.coroutines 的 handleCoroutineException 投递到这里，此时协程已经结束、
            // Main Looper 并未受损。这类异常只需记录，绝不能退出进程——否则一次网络抖动
            // 就会让用户看到「闪崩」。真正的崩溃是发生在 View/点击回调里的原生主线程异常。
            val fromCoroutine = Thread.currentThread().stackTrace.any {
                it.className.startsWith("kotlinx.coroutines")
            }
            val isMain = thread == Thread.currentThread() && Looper.myLooper() == Looper.getMainLooper()
            if (isMain && restartOnMainCrash && !fromCoroutine) {
                // 主线程原生异常：Looper 会退出，界面冻结。安排重启到首页后主动退出，
                // 避免系统弹出「应用已停止」，用户回到首页即可看到刚才的异常。
                runCatching { scheduleRestart(ctx) }
                exitProcess(0)
            }
            // 协程异常 / 子线程异常：只记录，进程继续，App 不闪退。
        }
    }

    /**
     * 主动记录异常（不退出进程），用于业务代码里的容错分支。
     */
    fun record(throwable: Throwable, tag: String = "业务") {
        record(
            CrashRecord(
                time = timeFormat.format(Date()),
                thread = tag,
                name = throwable.javaClass.name,
                message = throwable.message ?: "(无错误信息)",
                stack = throwable.stackTraceToString()
            )
        )
    }

    fun clear() {
        _records.value = emptyList()
        runCatching { crashFile?.takeIf { it.exists() }?.delete() }
    }

    private fun record(item: CrashRecord) {
        _records.value = (listOf(item) + _records.value).take(MAX_RECORDS)
        runCatching {
            crashFile?.let { file ->
                val all = (_records.value + loadFromFile(file)).distinctBy { it.key() }.take(MAX_RECORDS)
                file.writeText(gson.toJson(all), Charsets.UTF_8)
            }
        }
    }

    private fun load() {
        crashFile?.let { _records.value = loadFromFile(it) }
    }

    private fun loadFromFile(file: File): List<CrashRecord> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val type = object : TypeToken<List<CrashRecord>>() {}.type
            gson.fromJson<List<CrashRecord>>(file.readText(Charsets.UTF_8), type).orEmpty()
        }.getOrDefault(emptyList())
    }

    private fun scheduleRestart(context: Context) {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pending = PendingIntent.getActivity(context, 1001, intent, flags)
        val alarm = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            alarm?.setExactAndAllowWhileIdle(AlarmManager.RTC, System.currentTimeMillis() + 400, pending)
        } else {
            alarm?.set(AlarmManager.RTC, System.currentTimeMillis() + 400, pending)
        }
    }

    private fun CrashRecord.key(): String = "$time|$name|$message|$stack"
}

data class CrashRecord(
    val time: String,
    val thread: String,
    val name: String,
    val message: String,
    val stack: String
)
