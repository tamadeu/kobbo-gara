package br.com.kobbo.gara.data

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import br.com.kobbo.gara.MainActivity
import br.com.kobbo.gara.R
import org.mozilla.geckoview.WebNotification
import org.mozilla.geckoview.WebNotificationDelegate

object NotificationChannels {
    const val DOWNLOADS = "downloads"
    const val SITES = "sites"

    fun create(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(DOWNLOADS, "Downloads", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Progresso e fim dos downloads"
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(SITES, "Notificações dos sites", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Avisos dos sites que você autorizou"
            }
        )
    }
}

@SuppressLint("MissingPermission")
private fun Context.notifySafely(tag: String, id: Int, builder: NotificationCompat.Builder) {
    val manager = NotificationManagerCompat.from(this)
    if (!manager.areNotificationsEnabled()) return
    try {
        manager.notify(tag, id, builder.build())
    } catch (e: SecurityException) {
        // Sem permissão de notificação: segue sem avisar.
    }
}

/** Notificação com o progresso de cada download. */
class DownloadNotifier(private val context: Context) {

    private val lastUpdate = HashMap<Long, Long>()

    fun progress(id: Long, name: String, bytes: Long, total: Long) {
        val now = System.currentTimeMillis()
        if (now - (lastUpdate[id] ?: 0L) < 500) return
        lastUpdate[id] = now
        val builder = base(name)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (total > 0) {
            builder.setProgress(100, ((bytes * 100) / total).toInt().coerceIn(0, 100), false)
        } else {
            builder.setProgress(0, 0, true)
        }
        context.notifySafely(TAG, id.toInt(), builder)
    }

    fun done(id: Long, name: String, uri: Uri, mime: String?) {
        lastUpdate.remove(id)
        val open = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime ?: "*/*")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        val pending = PendingIntent.getActivity(
            context, id.toInt(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = base(name)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentText("Download concluído. Toque para abrir.")
            .setContentIntent(pending)
            .setAutoCancel(true)
        context.notifySafely(TAG, id.toInt(), builder)
    }

    fun paused(id: Long, name: String, bytes: Long, total: Long) {
        lastUpdate.remove(id)
        val builder = base(name)
            .setSmallIcon(R.drawable.ic_stat_gara)
            .setContentText("Pausado. Retome em Downloads, no menu do Gara.")
            .setOngoing(false)
        if (total > 0) builder.setProgress(100, ((bytes * 100) / total).toInt().coerceIn(0, 100), false)
        context.notifySafely(TAG, id.toInt(), builder)
    }

    fun cancel(id: Long) {
        lastUpdate.remove(id)
        NotificationManagerCompat.from(context).cancel(TAG, id.toInt())
    }

    fun failed(id: Long, name: String) {
        lastUpdate.remove(id)
        val builder = base(name)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentText("O download falhou.")
            .setAutoCancel(true)
        context.notifySafely(TAG, id.toInt(), builder)
    }

    private fun base(name: String) = NotificationCompat.Builder(context, NotificationChannels.DOWNLOADS)
        .setContentTitle(name)
        .setCategory(NotificationCompat.CATEGORY_PROGRESS)

    private companion object {
        const val TAG = "download"
    }
}

/** Mostra as notificações dos sites (Notification API) como notificações do Android. */
class WebNotifications(private val context: Context) : WebNotificationDelegate {

    private val active = HashMap<String, WebNotification>()

    override fun onShowNotification(notification: WebNotification) {
        val tag = notification.tag
        active[tag] = notification
        val intent = Intent(context, MainActivity::class.java)
            .setAction(ACTION_CLICK)
            .putExtra(EXTRA_TAG, tag)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(
            context, tag.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(context, NotificationChannels.SITES)
            .setSmallIcon(R.drawable.ic_stat_gara)
            .setContentTitle(notification.title ?: LoginStore.host(notification.source))
            .setContentText(notification.text)
            .setSubText(LoginStore.host(notification.source))
            .setStyle(NotificationCompat.BigTextStyle().bigText(notification.text))
            .setContentIntent(pending)
            .setAutoCancel(true)
        context.notifySafely(TAG, tag.hashCode(), builder)
    }

    override fun onCloseNotification(notification: WebNotification) {
        active.remove(notification.tag)
        NotificationManagerCompat.from(context).cancel(TAG, notification.tag.hashCode())
    }

    /** A pessoa tocou na notificação: avisa a página. */
    fun click(tag: String) {
        active.remove(tag)?.click()
    }

    companion object {
        const val ACTION_CLICK = "br.com.kobbo.gara.WEB_NOTIFICATION_CLICK"
        const val EXTRA_TAG = "tag"
        private const val TAG = "web"
    }
}
