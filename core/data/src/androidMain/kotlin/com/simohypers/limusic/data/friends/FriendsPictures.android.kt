package com.simohypers.limusic.data.friends

import android.graphics.BitmapFactory
import com.simohypers.limusic.friends.PHOTO_MAX_BYTES
import com.simohypers.limusic.friends.PHOTO_SIDE

actual fun isSmallPicture(bytes: ByteArray): Boolean {
    if (bytes.size > PHOTO_MAX_BYTES) return false
    val found = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, found)
    // As the server has it: twice what the apps make.
    val sides = 1..2 * PHOTO_SIDE
    return found.outWidth in sides && found.outHeight in sides
}
