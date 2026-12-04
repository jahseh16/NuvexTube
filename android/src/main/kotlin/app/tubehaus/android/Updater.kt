package app.tubehaus.android

import com.nuvex.tube.R
import android.app.DownloadManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import androidx.work.CoroutineWorker
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.tubehaus.engine.Remote
import app.tubehaus.ui.VERSION
import app.tubehaus.ui.tr
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * NuvexTube's own updates on Android (the server's answer is Remote.UPDATE_URL):
 *  - [start]: the file is downloaded by Android's DownloadManager (its progress bar is in the notification shade),
 *    checked against the server's SHA-256, and handed to the system installer (ACTION_VIEW with the file's FileProvider
 *    Uri), which installs it over this app: the same signing key, so the library stays;
 *  - [UpdateWorker]: every 12 hours, in the background, a notification says a newer version is out (once per version);
 *  - [UpdateDownloadReceiver]: if the download ends while the app isn't on the screen (Android doesn't let a
 *    background app open the installer), a notification says it is ready.
 */
object Updater {
    /** the extra of the intents that open MainActivity from the update notification: [SHOW] the dialog, [INSTALL] start at once */
    const val EXTRA = "nuvex_update"
    const val SHOW = "show"
    const val INSTALL = "install"
    private const val MIME = "application/vnd.android.package-archive"
    /** inside the app's own downloads folder (getExternalFilesDir): needs no storage permission; see res/xml/update_paths.xml */
    private const val REL = "updates/NuvexTube-update.apk"
    private const val CHANNEL = "app-updates"
    private const val AVAILABLE_ID = 4713
    private const val READY_ID = 4714
    private const val PREFS = "updates"
    private const val WORK = "nuvextube-update-check"
    /** a download that moves no bytes for this long is given up (no network, a stuck server) */
    private const val STALL_MS = 90_000L

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun apk(ctx: Context): File? = ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.let { File(it, REL) }
    private val main = Handler(Looper.getMainLooper())

    /** the check every 12 hours; a job already scheduled is left as it is. Asked at each start. */
    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<UpdateWorker>(12, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /**
     * Downloads [url] with the DownloadManager and opens the installer. [progress] gets 0..1 on the main thread, [done]
     * how it ended (true: the installer is open, or the notification says it is ready). False when it can't start.
     */
    fun start(ctx: Context, url: String, sha256: String, progress: (Float) -> Unit, done: (Boolean) -> Unit): Boolean {
        val file = apk(ctx) ?: return false
        val dm = ctx.getSystemService(DownloadManager::class.java) ?: return false
        file.parentFile?.mkdirs()
        file.delete()
        val id = runCatching {
            dm.enqueue(
                DownloadManager.Request(Uri.parse(url))
                    .setTitle("NuvexTube")
                    .setDescription(tr("Downloading the update"))
                    .setMimeType(MIME)
                    // the progress bar in the notification shade; it goes away by itself when the file is there
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                    .setDestinationInExternalFilesDir(ctx, Environment.DIRECTORY_DOWNLOADS, REL),
            )
        }.getOrNull() ?: return false
        prefs(ctx).edit().putLong("id", id).putString("sha", sha256).putBoolean("handled", false).apply()
        Thread {
            var ok: Boolean? = null
            var last = -1
            var bytes = -1L
            var movedAt = System.currentTimeMillis()
            while (ok == null) {
                dm.query(DownloadManager.Query().setFilterById(id))?.use { c ->
                    if (!c.moveToFirst()) ok = false
                    else when (c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                        DownloadManager.STATUS_SUCCESSFUL -> ok = true
                        DownloadManager.STATUS_FAILED -> ok = false
                        else -> {
                            val got = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                            val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                            if (got != bytes) { bytes = got; movedAt = System.currentTimeMillis() }
                            else if (System.currentTimeMillis() - movedAt > STALL_MS) ok = false
                            val pct = if (total > 0) (got * 100 / total).toInt() else 0
                            if (pct != last) { last = pct; main.post { progress(pct / 100f) } }
                        }
                    }
                } ?: run { ok = false }
                if (ok == null) Thread.sleep(400)
            }
            if (ok == true) {
                main.post { progress(1f) }
                val good = finish(ctx, id)
                main.post { done(good) }
            } else {
                runCatching { dm.remove(id) }
                main.post { done(false) }
            }
        }.start()
        return true
    }

    /**
     * The download [id] is there: checks it against the server's SHA-256 and opens the installer (or, with the app
     * out of sight, says it is ready). Once per download: the polling in [start] and [UpdateDownloadReceiver] both
     * come here, and the one that comes second finds it done. False when the file is damaged.
     */
    fun finish(ctx: Context, id: Long): Boolean {
        val p = prefs(ctx)
        synchronized(this) {
            if (p.getLong("id", -1) != id || p.getBoolean("handled", false)) return true
            p.edit().putBoolean("handled", true).apply()
        }
        val file = apk(ctx)?.takeIf { it.isFile } ?: return false
        val want = p.getString("sha", "").orEmpty()
        if (want.isNotEmpty() && sha256(file) != want.lowercase()) {
            file.delete()
            main.post { Toast.makeText(ctx, tr("The downloaded file is damaged. Try again."), Toast.LENGTH_LONG).show() }
            return false
        }
        val install = installIntent(ctx, file)
        if (ctx.tube.platform.appOnScreen) runCatching { ctx.startActivity(install) }.onFailure { notifyReady(ctx, install) }
        else notifyReady(ctx, install)
        return true
    }

    /** the system installer on [file]: ACTION_VIEW with the file's Uri from our FileProvider */
    private fun installIntent(ctx: Context, file: File): Intent =
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(FileProvider.getUriForFile(ctx, ctx.packageName + ".updates", file), MIME)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { i -> val buf = ByteArray(64 * 1024); while (true) { val n = i.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** the id of the download this app is waiting for, or -1 */
    fun pendingId(ctx: Context) = prefs(ctx).getLong("id", -1)

    private fun canNotify(ctx: Context): NotificationManager? {
        if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return null
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return null
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CHANNEL, tr("App updates"), NotificationManager.IMPORTANCE_DEFAULT))
        return nm
    }

    /** NuvexTube's logo for the notification: the small icon is the white one, the large icon the app's own */
    private fun builder(ctx: Context): NotificationCompat.Builder =
        NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ctx.tube.state.store.settings.value.accentColor.toInt())
            .also { b ->
                runCatching {
                    val d = ctx.getDrawable(R.mipmap.ic_launcher)!!
                    val size = (64 * ctx.resources.displayMetrics.density).toInt()
                    b.setLargeIcon(androidx.core.graphics.drawable.DrawableCompat.wrap(d).let { w ->
                        val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
                        val c = android.graphics.Canvas(bmp); w.setBounds(0, 0, size, size); w.draw(c); bmp
                    })
                }
            }
            .setAutoCancel(true)

    private fun open(ctx: Context, how: String, code: Int): PendingIntent =
        PendingIntent.getActivity(
            ctx, code,
            Intent(ctx, MainActivity::class.java).putExtra(EXTRA, how).setAction("com.nuvex.tube.UPDATE_$how").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** "NuvexTube 2.7.0 is available": a tap opens the update dialog, the button starts the download */
    fun notifyAvailable(ctx: Context, r: Remote.Release) {
        val nm = canNotify(ctx) ?: return
        val text = r.notes.firstOrNull()?.removePrefix("- ") ?: tr("Tap to see what's new and update")
        nm.notify(
            AVAILABLE_ID,
            builder(ctx)
                .setContentTitle(tr("NuvexTube {v} is available").replace("{v}", r.version))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(r.notes.joinToString("\n") { it.removePrefix("- ") }.ifEmpty { text }))
                .setContentIntent(open(ctx, SHOW, 1))
                .addAction(0, tr("Update"), open(ctx, INSTALL, 2))
                .build(),
        )
    }

    private fun notifyReady(ctx: Context, install: Intent) {
        val nm = canNotify(ctx) ?: return
        nm.notify(
            READY_ID,
            builder(ctx)
                .setContentTitle("NuvexTube")
                .setContentText(tr("The update is ready. Tap to install it."))
                .setContentIntent(PendingIntent.getActivity(ctx, 3, install, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                .build(),
        )
    }

    /** the notification's job is done (its dialog or button was used) */
    fun dismissAvailable(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java)?.cancel(AVAILABLE_ID)
    }

    /** the version already announced by a notification, so a new one is only for a version not told yet */
    fun notified(ctx: Context): String = prefs(ctx).getString("notified", "").orEmpty()
    fun markNotified(ctx: Context, version: String) { prefs(ctx).edit().putString("notified", version).apply() }
}

/** Every 12 hours (Updater.schedule): looks at the CodeBuds server and, for a version not announced yet, notifies */
class UpdateWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val set = ctx.tube.state.store.settings.value
        // the same switch as the one at start: off, and nothing is asked of the network
        if (!set.checkUpdates || set.kids) return Result.success()
        val info = Remote.latestInfo() ?: return Result.retry()
        val r = Remote.release(info, VERSION) ?: return Result.success()
        if (r.version == set.skipVersion || r.version == Updater.notified(ctx)) return Result.success()
        // on the screen the app shows its own dialog (MainActivity.onStart looks too)
        if (ctx.tube.platform.appOnScreen) return Result.success()
        Updater.notifyAvailable(ctx, r)
        Updater.markNotified(ctx, r.version)
        return Result.success()
    }
}

/** Android says a download ended (ACTION_DOWNLOAD_COMPLETE): if it is the update's, and the app isn't on the screen to open the installer itself */
class UpdateDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
        if (id < 0 || id != Updater.pendingId(ctx)) return
        val pending = goAsync()
        Thread { try { Updater.finish(ctx, id) } finally { pending.finish() } }.start()
    }
}
