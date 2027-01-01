package com.simohypers.limusic.di

import com.simohypers.limusic.viewModel.SharedLinkHandler
import com.simohypers.limusic.viewModel.YouTubeAccounts
import org.koin.dsl.module

/** Loaded once per process, unlike [viewModelModule], which MainActivity reloads on recreation. */
val processModule =
    module {
        single { SharedLinkHandler(get(), get(), get(), get(), getOrNull()) }
        // Two of them would each renew a stale sign-in, and neither would wait for the other's switch.
        single { YouTubeAccounts(get(), get(), get()) }
    }
