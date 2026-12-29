package com.simohypers.limusic.media3.service.download

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.DefaultContentMetadata
import com.simohypers.limusic.media3.extension.fileOf
import com.simohypers.limusic.media3.extension.keepOnly
import java.io.IOException

/**
 * What was streamed of a song ([streamed]), for its download to reuse: there only while it is the very
 * file the download is filling [saved] with. Asked at every span, because CacheDataSource looks at the
 * cache again every 100 KB, and a play at another quality replaces the bytes in the middle of a download.
 * For a source without FLAG_BLOCK_ON_CACHE: null reads as "locked", and it goes to the network.
 */
@UnstableApi
internal class StreamedPart(
    private val streamed: Cache,
    private val saved: Cache,
) : Cache by streamed {
    private fun shows(key: String): Boolean = streamed.fileOf(key).let { it != null && it == saved.fileOf(key) }

    override fun startReadWriteNonBlocking(
        key: String,
        position: Long,
        length: Long,
    ): CacheSpan? = if (shows(key)) streamed.startReadWriteNonBlocking(key, position, length) else null

    override fun getContentMetadata(key: String): ContentMetadata = if (shows(key)) streamed.getContentMetadata(key) else DefaultContentMetadata.EMPTY
}

/** The download has to be started again, from its first byte. */
internal class StartOverException(
    key: String,
) : IOException("$key: what was downloaded before is another file")

/** A download only ever writes on: what comes before [position] has to be there, or it would end up with a hole. */
@UnstableApi
internal fun Cache.checkNoGap(
    key: String,
    position: Long,
) {
    if (position > 0L && !isCached(key, 0L, position)) throw StartOverException(key)
}

/**
 * Keeps [key]'s download to one file. An interrupted one can come back to another [file] (played at
 * another quality meanwhile, the quality changed, the old address expired): what it had goes. The
 * writer still counts on it, by where it stands or by the old file's length, so it starts over.
 */
@UnstableApi
internal fun Cache.fillWith(
    key: String,
    file: String,
    position: Long,
    length: Long,
) {
    if (fileOf(key) == file) return
    keepOnly(key, file)
    if (position > 0L || length != C.LENGTH_UNSET.toLong()) throw StartOverException(key)
}
