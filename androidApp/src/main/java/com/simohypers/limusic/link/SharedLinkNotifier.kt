package com.simohypers.limusic.link

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.simohypers.limusic.MainActivity
import com.simohypers.limusic.R
import com.simohypers.limusic.common.AppVisible
import com.simohypers.limusic.domain.data.model.browse.album.Track
import com.simohypers.limusic.domain.manager.DataStoreManager
import com.simohypers.limusic.domain.utils.connectArtists
import com.simohypers.limusic.domain.utils.toListName
import com.simohypers.limusic.utils.ComposeResUtils
import com.simohypers.limusic.utils.ComposeResUtils.StringType
import com.simohypers.limusic.viewModel.SharedLinkHandler
import com.simohypers.limusic.viewModel.SharedLinkNotice
import com.simohypers.limusic.viewModel.SharedLinkReporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * Reports what was done with song links while Limusic is off screen, in a notification per link
 * with a Play now action. Falls back to a plain toast when notifications are off, as custom toasts
 * aren't shown from the background.
 */
object SharedLinkNotifier : KoinComponent, SharedLinkReporter {
    private const val CHANNEL_ID = "shared_links"

    // Tagged with the video id, so each link gets its own notification.
    private const val NOTIFICATION_ID = 7002
    private const val TIMEOUT_MS = 10_000L
    private const val EXTRA_VIDEO_ID = "video_id"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val context: Context by inject()
    private val sharedLinks: SharedLinkHandler by inject()

    /** Applies the saved [action] to [videoId], with a progress notification while its song loads. */
    fun queue(
        videoId: String,
        action: String,
    ) {
        scope.launch {
            if (canNotify()) post(videoId, builder().setContentTitle(ComposeResUtils.getResString(StringType.OPENING_LINK)).setProgress(0, 0, true))
            sharedLinks.handle(videoId, action)
            // Limusic came on screen meanwhile, so its banner reported the outcome instead.
            if (AppVisible.state.value) NotificationManagerCompat.from(context).cancel(videoId, NOTIFICATION_ID)
        }
    }

    override suspend fun report(notice: SharedLinkNotice) {
        if (canNotify()) post(notice.videoId, result(notice)) else toast(notice)
    }

    private suspend fun result(notice: SharedLinkNotice): NotificationCompat.Builder {
        val builder = builder().setContentTitle(title(notice))
        val track = notice.track ?: return builder
        val play =
            PendingIntent.getBroadcast(
                context,
                0,
                Intent(context, PlayNowReceiver::class.java)
                    // Distinct data per video, so each notification keeps its own PendingIntent.
                    .setData(Uri.fromParts("limusic-link", track.videoId, null))
                    .putExtra(EXTRA_VIDEO_ID, track.videoId),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        return builder
            .setContentText(subtitle(track))
            .setLargeIcon(cover(track))
            .addAction(0, ComposeResUtils.getResString(StringType.PLAY_NOW), play)
    }

    private suspend fun builder(): NotificationCompat.Builder {
        createChannel()
        val open =
            PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        return NotificationCompat
            .Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.mono)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(TIMEOUT_MS)
    }

    private fun post(
        videoId: String,
        builder: NotificationCompat.Builder,
    ) {
        try {
            NotificationManagerCompat.from(context).notify(videoId, NOTIFICATION_ID, builder.build())
        } catch (e: SecurityException) {
            // Permission revoked after canNotify.
        }
    }

    private suspend fun toast(notice: SharedLinkNotice) {
        val text = listOfNotNull(title(notice), notice.track?.let(::subtitle)).joinToString("\n")
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    }

    private suspend fun title(notice: SharedLinkNotice): String =
        ComposeResUtils.getResString(
            when {
                notice.track == null -> StringType.COULD_NOT_LOAD_SONG_INFO
                notice.action == DataStoreManager.SHARED_LINK_ACTION_ADD_TO_QUEUE -> StringType.ADDED_TO_QUEUE
                else -> StringType.PLAYING_NEXT
            },
        )

    private fun subtitle(track: Track): String =
        listOfNotNull(track.title, track.artists.toListName().connectArtists().ifBlank { null }).joinToString(" · ")

    private suspend fun cover(track: Track): Bitmap? {
        val url = track.thumbnails?.lastOrNull()?.url ?: return null
        val request = ImageRequest.Builder(context).data(url).allowHardware(false).build()
        return (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
    }

    private fun canNotify(): Boolean {
        val notifications = NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            notifications.getNotificationChannel(CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    private suspend fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        // High importance to show over the calling app; silent since it follows a user action.
        val channel =
            NotificationChannel(CHANNEL_ID, ComposeResUtils.getResString(StringType.SHARED_LINK_CHANNEL), NotificationManager.IMPORTANCE_HIGH)
                .apply {
                    description = ComposeResUtils.getResString(StringType.SHARED_LINK_CHANNEL_DESCRIPTION)
                    setSound(null, null)
                    enableVibration(false)
                }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** Handles the notification's Play now action. */
    class PlayNowReceiver : BroadcastReceiver() {
        override fun onReceive(
            context: Context,
            intent: Intent,
        ) {
            val videoId = intent.getStringExtra(EXTRA_VIDEO_ID) ?: return
            NotificationManagerCompat.from(context).cancel(videoId, NOTIFICATION_ID)
            val pending = goAsync()
            scope.launch {
                try {
                    sharedLinks.playNow(videoId)
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
