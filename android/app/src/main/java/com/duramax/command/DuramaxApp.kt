package com.duramax.command

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Installs a global uncaught-exception handler so a crash on the user's phone
 * leaves a readable trace behind instead of just a flicker back to home.
 *
 * On any uncaught exception the handler:
 *  1. Appends a report (app version, device, Android version, timestamp,
 *     thread, full stack trace with causes) to crash-log.txt in filesDir.
 *  2. Fires a share chooser carrying the report text, so the user can send
 *     it without a PC or Android Studio.
 *  3. Chains to the previous default handler so the system still shows the
 *     normal "app keeps stopping" dialog and kills the process as usual.
 *
 * Everything in the handler is guarded so a failure inside it can never mask
 * the original crash.
 */
class DuramaxApp : Application() {

    override fun onCreate() {
        super.onCreate()
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val report = buildReport(thread, throwable)
                try {
                    File(filesDir, "crash-log.txt").appendText(report + "\n")
                } catch (_: Exception) {
                    // Writing failed; the share intent below still carries it.
                }
                try {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Duramax Command crash log")
                        putExtra(Intent.EXTRA_TEXT, report)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(
                        Intent.createChooser(share, "Share crash log").apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                } catch (_: Exception) {
                    // No activity available to share with; the file still holds it.
                }
            } catch (_: Exception) {
                // Never let the handler itself hide the original crash.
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
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0).versionCode.toString()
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
