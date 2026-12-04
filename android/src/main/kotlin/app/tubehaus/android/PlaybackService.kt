package app.tubehaus.android

import com.nuvex.tube.R
import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaNotification
import androidx.media3.session.CommandButton
import android.app.Notification
import android.os.Bundle
import com.google.common.collect.ImmutableList
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Puts the app's one player in a media session: notification, lock screen, headset buttons, background play,
 * and Android Auto, which browses the lists [CarLibrary] gives it.
 */
@OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {
    private var session: MediaLibrarySession? = null
    private val scope = MainScope()

    override fun onCreate() {
        super.onCreate()
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // the system's media notification: Media3's own (with the video's thumbnail as its full artwork), tinted
        // with the accent picked in Settings → Appearance & Glass
        setMediaNotificationProvider(AccentNotifications(this, DefaultMediaNotificationProvider.Builder(this).build().apply { setSmallIcon(R.drawable.ic_notification) }))
        val car = CarLibrary(this)
        session = MediaLibrarySession.Builder(this, CarPlayer(this, tube.platform.androidPlayer.exo, car), car).setSessionActivity(open).build()
        // the notification's heart follows what plays and what is liked, wherever it was changed
        val app = tube.state
        scope.launch {
            combine(app.player.state.map { it.videoId }.distinctUntilChanged(), app.store.lib.state.map { l -> l.likes.map { it.id } }.distinctUntilChanged()) { _, _ -> car.liked() }
                .distinctUntilChanged().collect { session?.setMediaButtonPreferences(listOf(car.likeButton())) }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        // swiped away from recents while paused, or while playing unless Settings says to go on: stop and close
        val p = session?.player
        val goOn = tube.state.store.settings.value.playAfterSwipe
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0 || !goOn) {
            p?.stop()
            stopSelf()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        session?.run { release() }   // the player itself belongs to the app and stays
        session = null
        super.onDestroy()
    }
}

/**
 * Media3's notification with NuvexTube's accent: the colour Android tints its icon and buttons with, and
 * on Android up to 11 the whole notification (colorized). Android 12+ draws media controls from the
 * artwork itself and may keep only the icon's tint.
 */
@OptIn(UnstableApi::class)
private class AccentNotifications(private val ctx: android.content.Context, private val base: MediaNotification.Provider) : MediaNotification.Provider {
    private fun tint(n: MediaNotification): MediaNotification {
        n.notification.color = ctx.tube.state.store.settings.value.accentColor.toInt()
        n.notification.extras.putBoolean(Notification.EXTRA_COLORIZED, true)
        return n
    }

    override fun createNotification(
        mediaSession: MediaSession,
        mediaButtonPreferences: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        onNotificationChangedCallback: MediaNotification.Provider.Callback,
    ): MediaNotification =
        // the artwork arrives later: the notification Media3 makes then is tinted too
        tint(base.createNotification(mediaSession, mediaButtonPreferences, actionFactory) { onNotificationChangedCallback.onNotificationChanged(tint(it)) })

    override fun handleCustomCommand(session: MediaSession, action: String, extras: Bundle): Boolean =
        base.handleCustomCommand(session, action, extras)
}
