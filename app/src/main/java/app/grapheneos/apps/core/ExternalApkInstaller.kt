package app.grapheneos.apps.core

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

object ExternalApkInstaller {
    private const val ACTION_INSTALL_RESULT = "app.grapheneos.apps.ACTION_EXTERNAL_INSTALL_RESULT"
    private val requestCounter = AtomicInteger(1000)

    fun installApks(
        context: Context,
        apkFiles: List<File>,
        onResult: (success: Boolean, message: String?) -> Unit,
    ) {
        if (apkFiles.isEmpty()) {
            onResult(false, "No APK files to install")
            return
        }
        val appContext = context.applicationContext
        val installer = appContext.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL
        ).apply {
            setInstallReason(android.content.pm.PackageManager.INSTALL_REASON_USER)
        }

        val sessionId = installer.createSession(params)
        val session = installer.openSession(sessionId)
        try {
            apkFiles.forEachIndexed { index, file ->
                val splitName = "split_${index}_${file.nameWithoutExtension}.apk"
                session.openWrite(splitName, 0, file.length()).use { out ->
                    file.inputStream().use { input -> input.copyTo(out) }
                    session.fsync(out)
                }
            }
        } catch (e: Exception) {
            session.abandon()
            onResult(false, e.message ?: "Failed to stage APK")
            return
        }

        val action = "$ACTION_INSTALL_RESULT.$sessionId"
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                val status = intent.getIntExtra(
                    PackageInstaller.EXTRA_STATUS,
                    PackageInstaller.STATUS_FAILURE
                )
                if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                    val confirmIntent = if (Build.VERSION.SDK_INT >= 33) {
                        intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_INTENT)
                    }
                    confirmIntent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (confirmIntent != null) {
                        ctx.startActivity(confirmIntent)
                    }
                    return
                }
                runCatching { appContext.unregisterReceiver(this) }
                if (status == PackageInstaller.STATUS_SUCCESS) {
                    onResult(true, null)
                } else {
                    val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                        ?: "Install failed ($status)"
                    onResult(false, msg)
                }
            }
        }

        appContext.registerReceiver(
            receiver,
            IntentFilter(action),
            Context.RECEIVER_NOT_EXPORTED
        )

        val pi = PendingIntent.getBroadcast(
            appContext,
            requestCounter.incrementAndGet(),
            Intent(action).setPackage(appContext.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        session.commit(pi.intentSender)
        session.close()
    }
}
