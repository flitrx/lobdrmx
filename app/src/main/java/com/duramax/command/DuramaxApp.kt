package com.duramax.command

import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DuramaxApp : Application() {

    override fun onCreate() {
        super.onCreate()
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val report = buildReport(thread, throwable)
                File(filesDir, "crash-log.txt").appendText(report + "\n")
            } catch (_: Exception) {
                // Never mask the original crash.
            } finally {
                try {
                    previousHandler?.uncaughtException(thread, throwable)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun buildReport(thread: Thread, throwable: Throwable): String {
        val versionName = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: "unknown"
        } catch (_: PackageManager.NameNotFoundException) {
            "unknown"
        }
        val versionCode = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageManager.getPackageInfo(packageName, 0).longVersionCode.toString()
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0).versionCode.toString()
            }
        } catch (_: PackageManager.NameNotFoundException) {
            "unknown"
        }
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val trace = StringBuilder()
        var current: Throwable? = throwable
        while (current != null) {
            trace.append(current.javaClass.name)
                .append(": ")
                .append(current.message ?: "")
                .append('\n')
            for (element in current.stackTrace) {
                trace.append("\tat ").append(element).append('\n')
            }
            current = current.cause
            if (current != null) trace.append("Caused by: ")
        }
        return "Duramax Command crash log\n" +
            "app: $versionName ($versionCode)\n" +
            "device: ${Build.MANUFACTURER} ${Build.MODEL}\n" +
            "android: ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})\n" +
            "time: $time\n" +
            "thread: ${thread.name}\n" +
            trace.toString()
    }
}
