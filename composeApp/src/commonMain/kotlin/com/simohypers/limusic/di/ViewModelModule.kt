package com.simohypers.limusic.di

import com.simohypers.limusic.viewModel.DeviceLinkViewModel
import com.simohypers.limusic.viewModel.AlbumViewModel
import com.simohypers.limusic.viewModel.ListenTogetherViewModel
import com.simohypers.limusic.viewModel.ArtistViewModel
import com.simohypers.limusic.viewModel.BrowseViewModel
import com.simohypers.limusic.viewModel.FriendsViewModel
import com.simohypers.limusic.viewModel.HomeViewModel
import com.simohypers.limusic.viewModel.ImportViewModel
import com.simohypers.limusic.viewModel.LibraryDynamicPlaylistViewModel
import com.simohypers.limusic.viewModel.LibraryViewModel
import com.simohypers.limusic.viewModel.LocalPlaylistViewModel
import com.simohypers.limusic.viewModel.MoodViewModel
import com.simohypers.limusic.viewModel.MoreAlbumsViewModel
import com.simohypers.limusic.viewModel.NotificationViewModel
import com.simohypers.limusic.viewModel.NowPlayingBottomSheetViewModel
import com.simohypers.limusic.viewModel.PlaylistViewModel
import com.simohypers.limusic.viewModel.PodcastViewModel
import com.simohypers.limusic.viewModel.RecentlySongsViewModel
import com.simohypers.limusic.viewModel.SpotifyImportViewModel
import com.simohypers.limusic.viewModel.StatsViewModel
import com.simohypers.limusic.viewModel.SearchViewModel
import com.simohypers.limusic.viewModel.AutoEqViewModel
import com.simohypers.limusic.viewModel.SettingsViewModel
import com.simohypers.limusic.viewModel.SharedViewModel
import com.simohypers.limusic.viewModel.SongSelectionViewModel
import com.simohypers.limusic.viewModel.CommentsViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancel
import org.koin.core.definition.Definition
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.koin.dsl.onClose

/**
 * A view model that asks for things by itself. MainActivity makes a new one whenever it starts over (the
 * app opened again while it plays, another theme), and the one before has to stop: each that stayed asked
 * YouTube and every lyrics source for each song once more. The other singles here do only what they are
 * told, and what they were told before that is to be finished.
 */
private inline fun <reified T : ViewModel> Module.stoppedWhenReplaced(noinline make: Definition<T>) = single(definition = make) onClose { it?.viewModelScope?.cancel() }

val viewModelModule =
    module {
        // One for the app, like the store desktop keeps: reopening the sheet on the same track sends nothing.
        single { CommentsViewModel(get()) }
        single { FriendsViewModel(get(), get(), get(), get()) }
        stoppedWhenReplaced {
            SharedViewModel(
                get(),
                get(),
                get(),
                get(),
                get(),
                get(),
                get(),
                get(),
            )
        }
        stoppedWhenReplaced {
            SearchViewModel(
                get(),
                get(),
                get(),
                get(),
            )
        }
        viewModel {
            SongSelectionViewModel(
                get(),
                get(),
            )
        }
        // Only one of these resolves on a given platform: Desktop binds the host repository, Android the
        // sender. Koin resolves dependencies when a ViewModel is created, not when it is declared.
        viewModel {
            NowPlayingBottomSheetViewModel(
                get(),
                get(),
                get(),
                get(),
            )
        }
        viewModel {
            LibraryViewModel(
                get(),
                get(),
                get(),
                get(),
                get(),
                get(),
                get(),
                get(),
            )
        }
        viewModel {
            LibraryDynamicPlaylistViewModel(
                get(),
                get(),
            )
        }
        viewModel {
            ImportViewModel(
                get(),
            )
        }
        viewModel {
            AlbumViewModel(
                get(),
                get(),
            )
        }
        viewModel {
            HomeViewModel(
                get(),
                get(),
                get(),
                get(),
            )
        }
        viewModel {
            AutoEqViewModel(
                get(),
                get(),
            )
        }
        viewModel {
            SettingsViewModel(
                get(),
                get(),
                get(),
                get(),
                get(),
                get(),
                get(),
            )
        }
        viewModel {
            ArtistViewModel(
                get(),
                get(),
                get(),
                get(),
            )
        }
        viewModel {
            PlaylistViewModel(
                get(),
                get(),
                get(),
            )
        }
        viewModel {
            PodcastViewModel(
                get(),
            )
        }
        viewModel {
            MoreAlbumsViewModel(
                get(),
            )
        }
        viewModel {
            BrowseViewModel(
                get(),
            )
        }
        viewModel {
            RecentlySongsViewModel(
                get(),
            )
        }
        viewModel {
            StatsViewModel(
                get(),
            )
        }
        viewModel { SpotifyImportViewModel(get()) }
        viewModel {
            LocalPlaylistViewModel(
                get(),
                get(),
                get(),
            )
        }
        viewModel {
            NotificationViewModel(
                get(),
            )
        }
        viewModel {
            MoodViewModel(
                get(),
                get(),
            )
        }
        viewModel { DeviceLinkViewModel(repository = get()) }
        viewModel {
            ListenTogetherViewModel(
                repository = get(),
                dataStore = get(),
                bridge = get(),
                friends = get(),
            )
        }

    }