package com.simohypers.limusic.friends

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.nullable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.modules.SerializersModule

/*
 * The wire types of Limusic's friends server (`crates/friends-protocol` in the Limusic repo), which
 * desktop speaks too. Fields are added, never changed or removed. A message, an item kind or a field
 * this app does not know is skipped, never an error.
 */

const val NAME_MAX = 24

/** The line of text next to a status. */
const val NOTE_MAX = 80

/** How many colours a face can have; [Face.tint] counts below it. */
const val TINTS = 8

/** A profile picture as uploaded: a square JPEG the app made itself. */
const val PHOTO_MAX_BYTES = 48 * 1024
const val PHOTO_SIDE = 256

/** Friends one song can go to at once. */
const val SEND_MAX = 10

/** How long a "can I listen with you" stays open. */
const val KNOCK_SECS = 5 * 60L

internal const val VERSION = 1

internal val wire =
    Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        classDiscriminator = "type"
        serializersModule =
            SerializersModule {
                polymorphicDefaultDeserializer(ServerMessage::class) { ServerMessage.Unknown.serializer() }
            }
    }

/** A song as it goes between friends: what the sender's app had, nothing looked up. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class FriendTrack(
    val id: String,
    val title: String,
    val artist: String,
    @Serializable(with = GoogleImage::class) val thumbnail: String? = null,
    @SerialName("duration_ms") @EncodeDefault val durationMs: Long = 0,
)

/**
 * What stands for a person: their picture, or a cover they picked, or their first letter on a colour.
 * The first one there wins.
 */
@Serializable
data class Face(
    val tint: Int = 0,
    @Serializable(with = GoogleImage::class) val cover: String? = null,
    /** The id of an uploaded picture. Only the server sets it. */
    val photo: String? = null,
)

/**
 * How a person appears. For a friend, what the server makes of it: [Off] is offline and invisible
 * alike, and the reader is never told which. For [Me], what the person picked.
 */
@Serializable(with = StatusName::class)
enum class Status(
    internal val wire: String,
) {
    On("on"),
    Idle("idle"),

    /** Do Not Disturb: their app shows nothing that pops up about friends. */
    Dnd("dnd"),
    Off("off"),
}

/** A song a friend plays, or played last. [at] is unix seconds: when it started, or when it ended. */
@Serializable
data class Played(
    val track: FriendTrack,
    val at: Long,
)

@Serializable
data class Me(
    val id: String = "",
    val name: String = "",
    val face: Face = Face(),
    /** Friends see what this person plays. */
    val sharing: Boolean = false,
    val status: Status = Status.On,
    val note: String = "",
)

@Serializable
data class Friend(
    val id: String,
    val name: String,
    val face: Face = Face(),
    /** Whether this friend sees what the reader plays. */
    val shows: Boolean = false,
    val status: Status = Status.Off,
    val note: String = "",
    val now: Played? = null,
    /** The last song, for a day after it ended. Somebody who hides sends neither. */
    val last: Played? = null,
)

@Serializable(with = ItemKindName::class)
enum class ItemKind(
    internal val wire: String,
) {
    Song("song"),

    /** An open Listen Together room, or the answer to a knock. */
    Room("room"),

    /** "Can I listen with you?" */
    Knock("knock"),

    /** Someone opened the reader's link. */
    Friend("friend"),
    Unknown("unknown"),
}

/** Something that waits for the reader until they dismiss it or it runs out. */
@Serializable
data class Item(
    val id: String,
    /** The sender's id. Their name and face come with the friend. */
    val from: String,
    val kind: ItemKind,
    val track: FriendTrack? = null,
    /** A Listen Together invite: `CODE` or `CODE@host`. */
    val invite: String? = null,
    val at: Long,
)

/** For a notification's button, which may be tapped when nothing else of it is left. */
fun Item.toJson(): String = wire.encodeToString(this)

fun itemOf(json: String): Item? = runCatching { wire.decodeFromString<Item>(json) }.getOrNull()

/** The reader's own link. */
@Serializable
data class Link(
    val code: String,
    @SerialName("expires_at") val expiresAt: Long,
    /** How many more people it works for. */
    val left: Int,
)

/** Who a link is from, for asking before adding. */
@Serializable
data class LinkOwner(
    val name: String,
    val face: Face = Face(),
    /** Their picture itself, base64: whoever asks may have no profile to fetch it with. */
    val picture: String? = null,
)

@Serializable
data class Device(
    val id: String,
    val name: String,
    /** The day it was last here, in days since 1970. The server keeps no times. */
    val day: Long,
    /** The one asking. */
    @SerialName("this") val here: Boolean = false,
)

@Serializable
data class Blocked(
    val id: String,
    val name: String,
)

@Serializable
internal sealed interface ClientMessage {
    /** The first message on every socket. */
    @Serializable
    @SerialName("hello")
    class Hello(
        val v: Int,
        val key: String,
        val app: String,
        val idle: Boolean,
    ) : ClientMessage

    /** This device plays [track] now. The newest one of a person's devices counts. */
    @Serializable
    @SerialName("song")
    data class Song(
        val track: FriendTrack,
    ) : ClientMessage

    /** Nothing plays here any more. [forget] drops the last song too. */
    @Serializable
    @SerialName("stopped")
    data class Stopped(
        val forget: Boolean,
    ) : ClientMessage

    /** Nobody used this device for a while, or somebody does again. */
    @Serializable
    @SerialName("idle")
    data class Idle(
        val on: Boolean,
    ) : ClientMessage

    @Serializable
    @SerialName("dismiss")
    data class Dismiss(
        val id: String,
    ) : ClientMessage

    @Serializable
    @SerialName("ping")
    data object Ping : ClientMessage
}

@Serializable
internal sealed interface ServerMessage {
    /** Everything, after `hello`. */
    @Serializable
    @SerialName("state")
    data class State(
        val me: Me,
        @Serializable(with = ReadableFriends::class) val friends: List<Friend>,
        @Serializable(with = ReadableItems::class) val items: List<Item>,
    ) : ServerMessage

    @Serializable
    @SerialName("me")
    data class Mine(
        val me: Me,
    ) : ServerMessage

    /** A friend is new, or changed their name, face or the like. Carries their songs too. */
    @Serializable
    @SerialName("friend")
    data class Changed(
        val friend: Friend,
    ) : ServerMessage

    @Serializable
    @SerialName("friend_gone")
    data class FriendGone(
        val id: String,
    ) : ServerMessage

    /** A friend came, left, or went idle. */
    @Serializable
    @SerialName("presence")
    data class Presence(
        val id: String,
        val status: Status,
        val note: String = "",
    ) : ServerMessage

    /** A missing [now] means nothing plays. */
    @Serializable
    @SerialName("playing")
    data class Playing(
        val id: String,
        val now: Played? = null,
        val last: Played? = null,
    ) : ServerMessage

    /** Takes the place of one with the same sender, kind and song, if there is one. */
    @Serializable
    @SerialName("item")
    data class Arrived(
        val item: Item,
    ) : ServerMessage

    @Serializable
    @SerialName("item_gone")
    data class ItemGone(
        val id: String,
    ) : ServerMessage

    /** The server closes the socket. [reason] is `full`, `signed_out`, `update` or `restart`. */
    @Serializable
    @SerialName("bye")
    data class Bye(
        val reason: String,
        @SerialName("retry_after_s") val retryAfterS: Long = 0,
    ) : ServerMessage

    @Serializable
    @SerialName("pong")
    data object Pong : ServerMessage

    @Serializable
    data object Unknown : ServerMessage
}

// --- HTTP bodies ------------------------------------------------------------------------------

/** The answer to making a profile, `recover` and `claim`. Both codes are credentials. */
@Serializable
internal class SignedIn(
    val key: String,
    val recovery: String? = null,
    val me: Me,
)

/** `POST /v1/people` and `PATCH /v1/me`, where what is absent stays. */
@Serializable
internal data class Profile(
    val name: String? = null,
    val face: Face? = null,
    val sharing: Boolean? = null,
    val status: Status? = null,
    val note: String? = null,
    /** What to call this device in the list of devices. */
    val device: String? = null,
)

@Serializable
internal class Code(
    val code: String,
    val device: String? = null,
)

@Serializable
internal class Recovery(
    val recovery: String,
)

@Serializable
internal data class Send(
    val to: List<String>,
    val kind: ItemKind,
    val track: FriendTrack? = null,
    val invite: String? = null,
)

/** The items a send made, so it can be taken back. */
@Serializable
internal class Sent(
    val ids: List<String>,
)

@Serializable
internal class Shows(
    val shows: Boolean,
)

@Serializable
internal class Id(
    val id: String,
)

@Serializable
internal class Problem(
    val error: String,
)

// --- Reading what is not ours -----------------------------------------------------------------

/** A status from a newer app reads as online. */
internal object StatusName : KSerializer<Status> {
    override val descriptor = PrimitiveSerialDescriptor("friends.Status", PrimitiveKind.STRING)

    override fun serialize(
        encoder: Encoder,
        value: Status,
    ) = encoder.encodeString(value.wire)

    override fun deserialize(decoder: Decoder) = decoder.decodeString().let { name -> Status.entries.find { it.wire == name } ?: Status.On }
}

internal object ItemKindName : KSerializer<ItemKind> {
    override val descriptor = PrimitiveSerialDescriptor("friends.ItemKind", PrimitiveKind.STRING)

    override fun serialize(
        encoder: Encoder,
        value: ItemKind,
    ) = encoder.encodeString(value.wire)

    override fun deserialize(decoder: Decoder) = decoder.decodeString().let { name -> ItemKind.entries.find { it.wire == name } ?: ItemKind.Unknown }
}

/** A list without the entries this app cannot read: one of them must not cost all the others. */
internal abstract class Readable<T>(
    private val entry: KSerializer<T>,
) : KSerializer<List<T>> {
    private val all = ListSerializer(entry)
    override val descriptor = all.descriptor

    override fun serialize(
        encoder: Encoder,
        value: List<T>,
    ) = all.serialize(encoder, value)

    override fun deserialize(decoder: Decoder): List<T> {
        val from = decoder as JsonDecoder
        return from.decodeJsonElement().jsonArray.mapNotNull { runCatching { from.json.decodeFromJsonElement(entry, it) }.getOrNull() }
    }
}

internal object ReadableFriends : Readable<Friend>(Friend.serializer())

internal object ReadableItems : Readable<Item>(Item.serializer())

/** Anything but a [googleImage] is read as none. */
internal object GoogleImage : KSerializer<String?> {
    private val inner = String.serializer().nullable
    override val descriptor = inner.descriptor

    override fun serialize(
        encoder: Encoder,
        value: String?,
    ) = inner.serialize(encoder, value)

    override fun deserialize(decoder: Decoder) = inner.deserialize(decoder)?.takeIf(::googleImage)
}

/**
 * Whether [url] is a picture on one of Google's image hosts, the only ones YouTube's covers are on.
 * A friend's cover loads without a tap, so any other address would let them make this app fetch what
 * they like. The host is one name of plain letters, digits and dashes before the domain (`lh3.`, `yt3.`,
 * `i.`), up to the first slash, so that no parser reads it differently.
 */
fun googleImage(url: String): Boolean {
    if (!url.startsWith("https://") || url.length > 512) return false
    val rest = url.removePrefix("https://")
    val host = rest.substringBefore('/', missingDelimiterValue = "")
    val name = host.substringBefore('.')
    return name.isNotEmpty() && name.all { it.isPlain() || it == '-' } &&
        host.removePrefix("$name.") in listOf("googleusercontent.com", "ggpht.com", "ytimg.com")
}

internal fun Char.isPlain() = this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'

/** A YouTube video id. Songs on the phone have ids of their own, which nobody else could play. */
fun isYouTubeId(id: String) = id.length == 11 && id.all { it.isPlain() || it == '-' || it == '_' }

/**
 * Trimmed, with inner runs of spaces made one, or null when it is too long or holds a character that
 * draws nothing or turns the text around.
 */
private fun clean(
    raw: String,
    max: Int,
): String? {
    val text = raw.split(Regex("[\\s\\p{Z}]+")).filter { it.isNotEmpty() }.joinToString(" ")
    val points = text.codePoints().toArray()
    return text.takeIf { points.size <= max && it.encodeToByteArray().size <= 4 * max && points.none(::isHidden) }
}

private fun isHidden(c: Int) =
    Character.getType(c) == Character.CONTROL.toInt() ||
        c in intArrayOf(0xad, 0x61c, 0x115f, 0x1160, 0x3164, 0xffa0, 0x200b, 0xfeff) ||
        c in 0x200e..0x200f ||
        c in 0x2028..0x202e ||
        c in 0x2060..0x206f ||
        c in 0xfff9..0xfffb ||
        c in 0xe0000..0xe007f

/** The two joiners pass [clean], Persian names and family emoji need them, but not on their own. */
private fun isEmpty(text: String) = text.all { it == '\u200c' || it == '\u200d' }

/** A name as it is kept, or null when it cannot be one. */
fun cleanName(raw: String): String? = clean(raw, NAME_MAX)?.takeUnless(::isEmpty)

/** The line next to a status as it is kept. Empty is fine: there is none then. */
fun cleanNote(raw: String): String? = clean(raw, NOTE_MAX)?.let { if (isEmpty(it)) "" else it }

/**
 * A code as typed or pasted, down to its letters: no spaces, dashes or case, and the letters that look
 * like digits read as them. Codes are made without I, L, O and U.
 */
fun cleanCode(raw: String): String =
    raw
        .filter { it.isPlain() }
        .uppercase()
        .replace('O', '0')
        .replace('I', '1')
        .replace('L', '1')

/** The link that makes whoever opens it a friend. */
fun friendLink(code: String) = "https://limusic.app/friend/#$code"

/** The code in a friend link of either form, or null when [link] is something else. */
fun codeInLink(link: String): String? =
    Regex("(?:https?://limusic\\.app/friend/?#|limusic://friend/)([0-9A-Za-z-]+)/?")
        .matchEntire(link.trim())
        ?.let { cleanCode(it.groupValues[1]) }
        ?.takeIf { it.length == LINK_CODE_LENGTH }

const val LINK_CODE_LENGTH = 10
