package com.simohypers.limusic.service.friends

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.net.toUri
import com.simohypers.limusic.MainActivity
import com.simohypers.limusic.R
import com.simohypers.limusic.common.AppVisible
import com.simohypers.limusic.data.friends.isSmallPicture
import com.simohypers.limusic.data.listentogether.parseInvite
import com.simohypers.limusic.friends.Friend
import com.simohypers.limusic.friends.FriendsSession
import com.simohypers.limusic.friends.Item
import com.simohypers.limusic.friends.ItemKind
import com.simohypers.limusic.friends.Phase
import com.simohypers.limusic.friends.Status
import com.simohypers.limusic.friends.itemOf
import com.simohypers.limusic.friends.toJson
import com.simohypers.limusic.media3.di.wakeService
import com.simohypers.limusic.utils.friendsChannelName
import com.simohypers.limusic.utils.friendsNoAnswer
import com.simohypers.limusic.utils.friendsNotice
import com.simohypers.limusic.viewModel.FriendsPage
import com.simohypers.limusic.viewModel.FriendsViewModel
import com.simohypers.limusic.viewModel.ListenTogetherViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val CHANNEL_ID = "friends"

/** Every one of them has this id, and its item's id as the tag. */
private const val NOTIFICATION_ID = 7310

/** What friends leave while the app is open or plays: one notification each, gone when the thing is. */
object FriendsNotifications : KoinComponent {
    suspend fun follow(
        context: Context,
        session: FriendsSession,
    ): Unit =
        coroutineScope {
        launch { session.unanswered.collect { if (AppVisible.state.value) toast(context, friendsNoAnswer(it)) } }
        launch { tidy(context, session) }
        session.arrivals.collect { launch { show(context, session, it) } }
    }

    /** Takes off what was looked at, answered or taken back, here or on another device. */
    private suspend fun tidy(
        context: Context,
        session: FriendsSession,
    ) {
        val manager = context.getSystemService(NotificationManager::class.java)
        var here = false
        session.view
            .mapNotNull { v ->
                if (v.signedIn) here = true
                when {
                    v.phase == Phase.On && v.unseen > 0 -> v.items.map { it.id }.toSet()
                    v.phase == Phase.On || (here && !v.signedIn) -> emptySet()
                    // Not known: the server was not heard yet.
                    else -> null
                }
            }.distinctUntilChanged()
            .collect { waiting ->
                manager.activeNotifications.filter { it.id == NOTIFICATION_ID && it.tag !in waiting }.forEach { manager.cancel(it.tag, it.id) }
            }
    }

    private suspend fun show(
        context: Context,
        session: FriendsSession,
        item: Item,
    ) {
        // A new friend may come a moment after the word of it.
        val from = withTimeoutOrNull(5.seconds) { session.view.mapNotNull { it.friend(item.from) }.first() } ?: return
        val visible = AppVisible.state.value
        val viewModel = get<FriendsViewModel>()
        if (visible && viewModel.pages.value.lastOrNull() == FriendsPage.Everyone) return
        if (session.view.value.me.status == Status.Dnd) return
        val notice = friendsNotice(item, from) ?: return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) {
            if (visible) toast(context, notice.title)
            return
        }
        createChannel(context)
        val notification =
            NotificationCompat
                .Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.mono)
                .setLargeIcon(picture(session, from))
                .setContentTitle(notice.title)
                .setContentText(notice.text)
                .setCategory(NotificationCompat.CATEGORY_SOCIAL)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(open(context, item, "limusic://friends"))
                .setAutoCancel(true)
                .apply {
                    val action = notice.action
                    if (action != null && (item.kind != ItemKind.Knock || viewModel.canLetIn())) addAction(0, action, answer(context, session, item))
                    // The server keeps these no longer, and this phone may not be there to hear it.
                    if (item.kind == ItemKind.Room) setTimeoutAfter(10.minutes.inWholeMilliseconds)
                    if (item.kind == ItemKind.Knock) setTimeoutAfter(5.minutes.inWholeMilliseconds)
                }.build()
        // Put away while this was made.
        if (session.view.value.items.none { it.id == item.id }) return
        try {
            manager.notify(item.id, NOTIFICATION_ID, notification)
        } catch (e: SecurityException) {
            // Permission taken away between the check above and here.
        }
        // Or just now, and [tidy] was here before it stood.
        if (session.view.value.items.none { it.id == item.id }) remove(context, item)
    }

    /** What the button does: right there, or in the app for a room on a server the user has to agree to. */
    private suspend fun answer(
        context: Context,
        session: FriendsSession,
        item: Item,
    ): PendingIntent {
        if (item.kind == ItemKind.Room && !session.knows(item)) {
            parseInvite(item.invite.orEmpty())?.let { (server, code) -> return open(context, item, ListenTogetherViewModel.makeLink(server, code)) }
        }
        return PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, FriendsActionReceiver::class.java)
                // Told apart by this: extras do not count.
                .setData("limusic-item:${item.id}".toUri())
                .putExtra(FriendsActionReceiver.ITEM, item.toJson()),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun open(
        context: Context,
        item: Item,
        link: String,
    ): PendingIntent =
        PendingIntent.getActivity(
            context,
            item.id.hashCode(),
            Intent(context, MainActivity::class.java)
                .setData(link.toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    /** Only a picture that is on this phone: nothing is fetched because somebody sent something. */
    private suspend fun picture(
        session: FriendsSession,
        friend: Friend,
    ) = withContext(Dispatchers.IO) {
        val bytes = session.photo(friend.face)?.let { runCatching { it.readBytes() }.getOrNull() }?.takeIf(::isSmallPicture)
        bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    }

    /** It shows over other apps and buzzes, with no sound: that would turn the music down. */
    private suspend fun createChannel(context: Context) {
        val channel =
            NotificationChannel(CHANNEL_ID, friendsChannelName(), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PRIVATE
            }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private suspend fun toast(
        context: Context,
        text: String,
    ) = withContext(Dispatchers.Main) { Toast.makeText(context, text, Toast.LENGTH_SHORT).show() }

    internal fun remove(
        context: Context,
        item: Item,
    ) = NotificationManagerCompat.from(context).cancel(item.id, NOTIFICATION_ID)
}

/** Play, Join or Let in, tapped on a notification: done without opening the app, so also with the screen off. */
class FriendsActionReceiver :
    BroadcastReceiver(),
    KoinComponent {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val item = intent.getStringExtra(ITEM)?.let(::itemOf) ?: return
        val app = context.applicationContext
        val session = get<FriendsSession>()
        val viewModel = get<FriendsViewModel>()
        val pending = goAsync()
        // The tap allows this for a moment, and all three may start the music.
        wakeService(app)
        CoroutineScope(Dispatchers.Main).launch {
            try {
                // Android gives a receiver a minute at most. What takes longer goes on without it.
                withTimeoutOrNull(25.seconds) {
                    // The app may have been started for this.
                    session.view.first { it.signedIn }
                    when (item.kind) {
                        ItemKind.Song ->
                            item.track?.let {
                                viewModel.play(it)
                                viewModel.dismiss(item)
                            }
                        ItemKind.Room -> viewModel.join(item)?.join()
                        ItemKind.Knock -> viewModel.letIn(item)?.join()
                        ItemKind.Friend, ItemKind.Unknown -> {}
                    }
                }
                // What did not work stays, to be tried again.
                if (session.view.value.items.none { it.id == item.id }) FriendsNotifications.remove(app, item)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ITEM = "item"
    }
}
