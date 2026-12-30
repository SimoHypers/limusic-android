package com.simohypers.limusic.kotlinytmusicscraper.parser

import io.ktor.http.decodeURLQueryComponent
import io.ktor.http.encodeURLParameter
import kotlin.io.encoding.Base64

// Desktop's crates/innertube/src/ctoken.rs. A playlist's continuation token says where the next page
// starts, so the page at any place can be asked for directly instead of walked to:
//
//   80226972 { 2: "VL<id>", 3: "<params>", 35: "<id>" }
//     params = percent-encoded base64url of { 15: "PT:<pt>", 18: { 1: 570 }, 30: 0 }
//     pt     = unpadded base64url of { 1: 103, 4: "07AAEEE4EA16ACC1" }
//
// pt.1 is the place, counting rows YouTube doesn't hand back, and pt.4 the row the page before ended
// on. Only that exact shape is rewritten: a token with anything else in it (a sorted list's, a field
// added later) is left alone.

private const val OUTER = 80226972L

/** A protobuf field: [bytes], or the number [n] when it has none. These tokens hold nothing else. */
private class Field(
    val num: Long,
    val n: Long = 0,
    val bytes: ByteArray? = null,
)

/**
 * [token] pointed at the page that starts at [place] (from 0) of the whole playlist. Null when the
 * place comes before the page [token] is for, and for a token of any other shape.
 */
fun playlistTokenAt(
    token: String,
    place: Int,
): String? {
    val outer = unwrap(token)?.fields()?.singleOrNull()?.takeIf { it.num == OUTER }?.bytes?.fields()?.only(2, 3, 35) ?: return null
    val params = outer.text(3)?.let(::unwrap)?.fields()?.only(15, 18, 30) ?: return null
    val pt = params.text(15)?.takeIf { it.startsWith("PT:") }?.let { unwrap(it.removePrefix("PT:")) }?.fields()?.only(1, 4) ?: return null
    val start = pt.firstOrNull { it.num == 1L && it.bytes == null }?.n ?: return null
    if (place < start) return null
    // Without the row it followed: YouTube takes the place on its own.
    val moved = "PT:" + Base64.UrlSafe.encode(listOf(Field(1, n = place.toLong())).encode()).trimEnd('=')
    return wrap(listOf(Field(OUTER, bytes = outer.with(3, wrap(params.with(15, moved).encode())).encode())).encode())
}

private fun List<Field>.only(vararg known: Long) = takeIf { all { it.num in known } }

private fun List<Field>.text(num: Long) = firstOrNull { it.num == num }?.bytes?.decodeToString()

private fun List<Field>.with(
    num: Long,
    text: String,
) = map { if (it.num == num) Field(num, bytes = text.encodeToByteArray()) else it }

/** Percent-encoded base64url, padded or not, as YouTube writes every layer. */
private fun unwrap(text: String): ByteArray? =
    runCatching { Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).decode(text.decodeURLQueryComponent().trimEnd('=')) }.getOrNull()

private fun wrap(bytes: ByteArray): String = Base64.UrlSafe.encode(bytes).encodeURLParameter()

private fun ByteArray.fields(): List<Field>? {
    var i = 0

    fun varint(): Long? {
        var n = 0L
        for (shift in 0 until 64 step 7) {
            val b = getOrNull(i++)?.toInt() ?: return null
            n = n or ((b and 0x7f).toLong() shl shift)
            if (b and 0x80 == 0) return n
        }
        return null
    }

    val out = mutableListOf<Field>()
    while (i < size) {
        val key = varint() ?: return null
        out +=
            when ((key and 7).toInt()) {
                0 -> Field(key shr 3, n = varint() ?: return null)
                2 -> {
                    val len = varint()?.takeIf { it in 0L..(size - i).toLong() }?.toInt() ?: return null
                    Field(key shr 3, bytes = copyOfRange(i, i + len)).also { i += len }
                }
                else -> return null
            }
    }
    return out
}

private fun varint(n: Long): ByteArray {
    val out = mutableListOf<Byte>()
    var rest = n
    while (rest >= 0x80) {
        out += (rest or 0x80).toByte()
        rest = rest shr 7
    }
    out += rest.toByte()
    return out.toByteArray()
}

private fun List<Field>.encode(): ByteArray =
    fold(ByteArray(0)) { out, f ->
        out + if (f.bytes == null) varint(f.num shl 3) + varint(f.n) else varint(f.num shl 3 or 2) + varint(f.bytes.size.toLong()) + f.bytes
    }
