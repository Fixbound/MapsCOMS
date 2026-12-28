package com.mapscoms.app.diagnostic

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import java.io.File
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.system.exitProcess

/**
 * Captures uncaught exceptions locally on the phone so users can copy or share
 * crash reports without an ADB connection.
 */
object CrashLogManager {

    private const val CRASH_DIR_NAME = "crash_logs"
    private const val LATEST_CRASH_FILE = "latest_crash.txt"
    private const val PREFS_NAME = "mapscoms_crash_prefs"
    private const val KEY_LAST_LAUNCH_MS = "last_crash_activity_ms"
    private const val LAUNCH_COOLDOWN_MS = 5_000L
    private const val MAX_INTENT_CHARS = 16_000

    private val installed = AtomicBoolean(false)

    fun install(context: Context) {
        if (!installed.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()

        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val report = buildCrashReport(
                threadName = thread.name,
                throwable = throwable,
                appVersion = resolveAppVersion(appContext),
                deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL} (SDK ${Build.VERSION.SDK_INT})"
            )
            runCatching { saveCrashReport(appContext, report) }

            val shouldShowReportUi = shouldLaunchCrashActivity(appContext)
            if (shouldShowReportUi) {
                runCatching {
                    val reportIntent = Intent(appContext, CrashReportActivity::class.java).apply {
                        addFlags(
                            Intent.FLAG_ACTIVITY_NEW_TASK or
                                Intent.FLAG_ACTIVITY_CLEAR_TASK or
                                Intent.FLAG_ACTIVITY_NO_ANIMATION
                        )
                        putExtra(
                            CrashReportActivity.EXTRA_CRASH_LOG,
                            report.take(MAX_INTENT_CHARS)
                        )
                    }
                    appContext.startActivity(reportIntent)
                }
                Process.killProcess(Process.myPid())
                exitProcess(10)
            } else if (previousHandler != null) {
                previousHandler.uncaughtException(thread, throwable)
            } else {
                Process.killProcess(Process.myPid())
                exitProcess(10)
            }
        }
    }

    fun buildCrashReport(
        threadName: String,
        throwable: Throwable,
        appVersion: String = "unknown",
        deviceInfo: String = "unknown",
        timestampIso: String = Instant.now().toString()
    ): String = buildString {
        appendLine("=== MapsCOMS Crash Report ===")
        appendLine("Time: $timestampIso")
        appendLine("App: $appVersion")
        appendLine("Device: $deviceInfo")
        appendLine("Thread: $threadName")
        appendLine("Exception: ${throwable::class.java.name}: ${throwable.message ?: "(no message)"}")
        appendLine()
        appendLine(throwable.stackTraceToString())
    }

    fun saveCrashReport(context: Context, report: String) {
        val internalDir = File(context.filesDir, CRASH_DIR_NAME).apply { mkdirs() }
        File(internalDir, LATEST_CRASH_FILE).writeText(report)

        runCatching {
            val externalBase = context.getExternalFilesDir(null) ?: return@runCatching
            val externalDir = File(externalBase, CRASH_DIR_NAME).apply { mkdirs() }
            File(externalDir, LATEST_CRASH_FILE).writeText(report)
        }
    }

    fun readLatestCrashLog(context: Context): String? {
        val internalFile = File(File(context.filesDir, CRASH_DIR_NAME), LATEST_CRASH_FILE)
        if (internalFile.exists() && internalFile.length() > 0L) {
            return runCatching { internalFile.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
        }
        val externalBase = runCatching { context.getExternalFilesDir(null) }.getOrNull() ?: return null
        val externalFile = File(File(externalBase, CRASH_DIR_NAME), LATEST_CRASH_FILE)
        if (externalFile.exists() && externalFile.length() > 0L) {
            return runCatching { externalFile.readText() }.getOrNull()?.takeIf { it.isNotBlank() }
        }
        return null
    }

    fun clearCrashLogs(context: Context) {
        runCatching { File(File(context.filesDir, CRASH_DIR_NAME), LATEST_CRASH_FILE).delete() }
        runCatching {
            val externalBase = context.getExternalFilesDir(null) ?: return@runCatching
            File(File(externalBase, CRASH_DIR_NAME), LATEST_CRASH_FILE).delete()
        }
    }

    private fun shouldLaunchCrashActivity(context: Context): Boolean = runCatching {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val last = prefs.getLong(KEY_LAST_LAUNCH_MS, 0L)
        if (now - last < LAUNCH_COOLDOWN_MS) {
            false
        } else {
            prefs.edit().putLong(KEY_LAST_LAUNCH_MS, now).commit()
            true
        }
    }.getOrDefault(false)

    private fun resolveAppVersion(context: Context): String = runCatching {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                context.packageName,
                PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(context.packageName, 0)
        }
        "${info.versionName ?: "?"} (${info.longVersionCode})"
    }.getOrDefault("unknown")
}
