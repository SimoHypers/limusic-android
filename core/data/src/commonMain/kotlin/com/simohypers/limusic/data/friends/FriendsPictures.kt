package com.simohypers.limusic.data.friends

/**
 * Whether [bytes] are a picture as small as the ones the apps make for a profile. Reads its size only,
 * with the reader that would draw it.
 */
expect fun isSmallPicture(bytes: ByteArray): Boolean
