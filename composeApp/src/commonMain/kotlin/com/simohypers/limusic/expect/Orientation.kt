package com.simohypers.limusic.expect

import androidx.compose.runtime.Composable

enum class Orientation {
    PORTRAIT, LANDSCAPE, UNSPECIFIED
}

@Composable
expect fun currentOrientation(): Orientation