package com.simohypers.limusic.media3

import androidx.media3.common.C
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.ContentMetadataMutations
import androidx.media3.datasource.cache.DefaultContentMetadata
import com.simohypers.limusic.media3.extension.fileOf
import com.simohypers.limusic.media3.extension.keepOnly
import com.simohypers.limusic.media3.service.download.StartOverException
import com.simohypers.limusic.media3.service.download.StreamedPart
import com.simohypers.limusic.media3.service.download.checkNoGap
import com.simohypers.limusic.media3.service.download.fillWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.lang.reflect.Proxy

private const val UNSET = C.LENGTH_UNSET.toLong()

class OneFileDownloadTest {
    private val streamed = cache()
    private val saved = cache()

    @Test
    fun theStreamedPartIsThereOnlyWhileItIsTheDownloadsFile() {
        val part = StreamedPart(streamed, saved)
        assertNull("nobody knows whose bytes these are", part.startReadWriteNonBlocking("song", 0, UNSET))
        saved.fillWith("song", "high", 0, UNSET)
        streamed.keepOnly("song", "high")
        streamed.applyContentMetadataMutations("song", ContentMetadataMutations().also { ContentMetadataMutations.setContentLength(it, 900) })
        assertNotNull(part.startReadWriteNonBlocking("song", 0, UNSET))
        assertEquals(900, ContentMetadata.getContentLength(part.getContentMetadata("song")))

        // Played at another quality while it downloads.
        streamed.keepOnly("song", "low")
        streamed.applyContentMetadataMutations("song", ContentMetadataMutations().also { ContentMetadataMutations.setContentLength(it, 400) })
        assertNull(part.startReadWriteNonBlocking("song", 100, UNSET))
        assertEquals(UNSET, ContentMetadata.getContentLength(part.getContentMetadata("song")))
    }

    @Test
    fun anInterruptedDownloadGoesOnWithItsOwnFile() {
        saved.fillWith("song", "high", 0, UNSET)
        written["song"] = 500
        saved.checkNoGap("song", 500)
        saved.fillWith("song", "high", 500, UNSET)
        assertEquals(500L, written["song"])
    }

    @Test
    fun anotherFileStartsTheDownloadOver() {
        saved.fillWith("song", "high", 0, UNSET)
        written["song"] = 500
        assertThrows(StartOverException::class.java) { saved.fillWith("song", "low", 500, UNSET) }
        assertNull(written["song"])
        // The same writer again: it stands at 500 and would leave a hole before it.
        assertThrows(StartOverException::class.java) { saved.checkNoGap("song", 500) }
        // A new one starts at the first byte.
        saved.checkNoGap("song", 0)
        saved.fillWith("song", "low", 0, UNSET)
        assertEquals("low", saved.fileOf("song"))
    }

    @Test
    fun theOldFilesLengthIsNotUsedForTheNewOne() {
        saved.fillWith("song", "high", 0, UNSET)
        assertThrows(StartOverException::class.java) { saved.fillWith("song", "low", 0, 900) }
        saved.fillWith("song", "low", 0, UNSET)
    }

    /** Bytes on disk from the first one on, for [saved]. */
    private val written = HashMap<String, Long>()

    /** What of a cache these rules touch: whose bytes, how long, how far. */
    private fun cache(): Cache {
        val metadata = HashMap<String, DefaultContentMetadata>()
        return Proxy.newProxyInstance(javaClass.classLoader, arrayOf(Cache::class.java)) { _, method, args ->
            val key = args[0] as String
            when (method.name) {
                "getContentMetadata" -> metadata[key] ?: DefaultContentMetadata.EMPTY
                "applyContentMetadataMutations" -> {
                    metadata[key] = (metadata[key] ?: DefaultContentMetadata.EMPTY).copyWithMutationsApplied(args[1] as ContentMetadataMutations)
                    null
                }
                "removeResource" -> {
                    metadata.remove(key)
                    written.remove(key)
                    null
                }
                "isCached" -> (written[key] ?: 0L) >= (args[1] as Long) + (args[2] as Long)
                "startReadWriteNonBlocking" -> CacheSpan(key, args[1] as Long, args[2] as Long)
                else -> error(method.name)
            }
        } as Cache
    }
}
