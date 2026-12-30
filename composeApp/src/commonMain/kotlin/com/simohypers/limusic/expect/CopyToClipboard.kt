package com.simohypers.limusic.expect


expect fun copyToClipboard(
    label: String,
    text: String,
    /** Not shown in the preview Android puts up for what was copied. */
    secret: Boolean = false,
)