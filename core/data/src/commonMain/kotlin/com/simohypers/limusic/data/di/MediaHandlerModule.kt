package com.simohypers.limusic.data.di

import com.simohypers.limusic.common.Config
import com.simohypers.limusic.data.friends.follow
import com.simohypers.limusic.data.listentogether.LinkAwareMediaPlayerHandler
import com.simohypers.limusic.data.mediaservice.createMediaServiceHandler
import com.simohypers.limusic.domain.mediaservice.handler.MediaPlayerHandler
import com.simohypers.limusic.friends.FriendsSession
import kotlinx.coroutines.CoroutineScope
import org.koin.core.qualifier.named
import org.koin.dsl.module

/** This phone's own player. The app sees [LinkAwareMediaPlayerHandler] over it; what plays here asks for this one. */
val LOCAL_PLAYER_HANDLER = named("local_player_handler")

val mediaHandlerModule =
    module {
        single<MediaPlayerHandler>(LOCAL_PLAYER_HANDLER, createdAtStart = true) {
            createMediaServiceHandler(
                dataStoreManager = get(),
                songRepository = get(),
                streamRepository = get(),
                localPlaylistRepository = get(),
                coroutineScope = get<CoroutineScope>(named(Config.SERVICE_SCOPE)),
                // With the player, not a screen: a headset can start the music too.
            ).also { get<FriendsSession>().follow(it, get<CoroutineScope>(named(Config.SERVICE_SCOPE))) }
        }
        single<MediaPlayerHandler>(createdAtStart = true) {
            LinkAwareMediaPlayerHandler(
                local = get(LOCAL_PLAYER_HANDLER),
                deviceLink = get(),
                listenTogether = get(),
                songRepository = get(),
                scope = get<CoroutineScope>(named(Config.SERVICE_SCOPE)),
            )
        }
    }
