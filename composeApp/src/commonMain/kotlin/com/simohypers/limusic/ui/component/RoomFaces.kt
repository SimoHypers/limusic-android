package com.simohypers.limusic.ui.component

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.simohypers.limusic.domain.data.model.listentogether.RoomFace
import com.simohypers.limusic.domain.repository.ListenTogetherRepository
import com.simohypers.limusic.friends.TINTS
import com.simohypers.limusic.ui.component.friends.Choice
import com.simohypers.limusic.ui.component.friends.FaceImage
import com.simohypers.limusic.ui.component.friends.LetterCircle
import com.simohypers.limusic.ui.component.friends.tint
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.FriendsViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.added_by
import limusic.composeapp.generated.resources.face_alien
import limusic.composeapp.generated.resources.face_bear
import limusic.composeapp.generated.resources.face_cat
import limusic.composeapp.generated.resources.face_dog
import limusic.composeapp.generated.resources.face_drum
import limusic.composeapp.generated.resources.face_fox
import limusic.composeapp.generated.resources.face_frog
import limusic.composeapp.generated.resources.face_ghost
import limusic.composeapp.generated.resources.face_guitar
import limusic.composeapp.generated.resources.face_headphones
import limusic.composeapp.generated.resources.face_koala
import limusic.composeapp.generated.resources.face_lion
import limusic.composeapp.generated.resources.face_microphone
import limusic.composeapp.generated.resources.face_octopus
import limusic.composeapp.generated.resources.face_owl
import limusic.composeapp.generated.resources.face_panda
import limusic.composeapp.generated.resources.face_penguin
import limusic.composeapp.generated.resources.face_rabbit
import limusic.composeapp.generated.resources.face_raccoon
import limusic.composeapp.generated.resources.face_robot
import limusic.composeapp.generated.resources.face_saxophone
import limusic.composeapp.generated.resources.face_tiger
import limusic.composeapp.generated.resources.face_unicorn
import limusic.composeapp.generated.resources.friends_picture_colour
import limusic.composeapp.generated.resources.friends_picture_cover
import limusic.composeapp.generated.resources.ltd_added_by_you
import limusic.composeapp.generated.resources.ltd_choose_picture
import limusic.composeapp.generated.resources.ltd_picture_hint
import limusic.composeapp.generated.resources.ltd_picture_letter
import limusic.composeapp.generated.resources.ltd_picture_number
import limusic.composeapp.generated.resources.ltd_you
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * The pictures somebody can be in a room, in the order the picker shows them. A name is what other
 * people's apps know a picture by: never rename one, only add. They are Microsoft's Fluent Emoji (MIT,
 * `files/faces/LICENSE-FluentEmoji.md`), the same files as desktop's.
 */
internal val RoomPictures =
    linkedMapOf(
        "fox" to Res.drawable.face_fox,
        "cat" to Res.drawable.face_cat,
        "dog" to Res.drawable.face_dog,
        "panda" to Res.drawable.face_panda,
        "bear" to Res.drawable.face_bear,
        "tiger" to Res.drawable.face_tiger,
        "lion" to Res.drawable.face_lion,
        "koala" to Res.drawable.face_koala,
        "rabbit" to Res.drawable.face_rabbit,
        "frog" to Res.drawable.face_frog,
        "penguin" to Res.drawable.face_penguin,
        "owl" to Res.drawable.face_owl,
        "raccoon" to Res.drawable.face_raccoon,
        "unicorn" to Res.drawable.face_unicorn,
        "octopus" to Res.drawable.face_octopus,
        "headphones" to Res.drawable.face_headphones,
        "microphone" to Res.drawable.face_microphone,
        "guitar" to Res.drawable.face_guitar,
        "saxophone" to Res.drawable.face_saxophone,
        "drum" to Res.drawable.face_drum,
        "ghost" to Res.drawable.face_ghost,
        "alien" to Res.drawable.face_alien,
        "robot" to Res.drawable.face_robot,
    )

/** The colour of [face], by the UTF-8 bytes of the name when they picked none: the same on every screen. */
internal fun tintOf(
    face: RoomFace,
    name: String,
): Int = (face.tint ?: name.encodeToByteArray().sumOf { it.toInt() and 0xFF }).mod(TINTS)

/** Somebody in a room, a circle: the cover they picked, or a picture, or their first letter. */
@Composable
internal fun RoomFaceCircle(
    face: RoomFace,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val cover = face.cover
    val picture = RoomPictures[face.pic]
    if (cover == null && picture != null) {
        Box(modifier.size(size).clip(CircleShape).background(tint(tintOf(face, name))).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
            Image(painterResource(picture), contentDescription = null, modifier = Modifier.size(size * .76f))
        }
    } else {
        LetterCircle(tintOf(face, name), name, size, modifier) { if (cover != null) FaceImage(cover, size) }
    }
}

/** Who put a song in the room's queue. */
class Adder(
    val name: String,
    val face: RoomFace,
    private val me: Boolean,
) {
    /** The name as a row shows it. */
    val shown: String @Composable get() = if (me) stringResource(Res.string.ltd_you) else name

    /** The whole sentence. */
    val said: String @Composable get() = if (me) stringResource(Res.string.ltd_added_by_you) else stringResource(Res.string.added_by, name)
}

/** Says who added a song, while in a room. The songs of the list the host started with have nobody. */
@Composable
internal fun rememberAdders(): (queuedBy: String?) -> Adder? {
    val repository = koinInject<ListenTogetherRepository>()
    // Not the whole room: that changes with every pause and seek.
    val people by
        remember(repository) { repository.room.map { it.me?.username to it.faces }.distinctUntilChanged() }
            .collectAsStateWithLifecycle(null to emptyMap())
    return remember(people) {
        val (me, faces) = people
        { name -> if (me == null || name.isNullOrBlank()) null else Adder(name, faces[name] ?: RoomFace(), me = name == me) }
    }
}

private const val PER_ROW = 6

/** The user's own picture in rooms. A tap wears one, and whoever is in the room sees it at once. */
@Composable
internal fun PictureSheet(
    face: RoomFace,
    name: String,
    onPick: (RoomFace) -> Unit,
    onDismiss: () -> Unit,
    viewModel: FriendsViewModel = koinInject(),
) {
    val covers by produceState(emptyList<String>()) { value = viewModel.covers(first = face.cover) }
    SettingSheet(stringResource(Res.string.ltd_choose_picture), onDismiss) { colors ->
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoomFaceCircle(face, name, 64.dp)
                Spacer(Modifier.width(16.dp))
                Text(stringResource(Res.string.ltd_picture_hint), style = typo().bodySmall, color = colors.subtitle, modifier = Modifier.weight(1f))
            }
            Column {
                val letter = stringResource(Res.string.ltd_picture_letter)
                (listOf(null) + RoomPictures.keys).chunked(PER_ROW).forEachIndexed { y, row ->
                    Row {
                        row.forEachIndexed { x, pic ->
                            val worn = face.cover == null && face.pic == pic
                            val number = y * PER_ROW + x
                            val said = if (pic == null) letter else stringResource(Res.string.ltd_picture_number, number, RoomPictures.size)
                            Choice(worn, said, colors, { onPick(RoomFace(tint = face.tint, pic = pic)) }) {
                                // The colour is on the one worn alone: on all of them it is a wall.
                                if (pic == null) {
                                    BoxWithConstraints { LetterCircle(tintOf(face, name), name, maxWidth) }
                                } else {
                                    Box(
                                        Modifier.fillMaxSize().background(if (worn) tint(tintOf(face, name)) else colors.content.copy(alpha = .06f)),
                                        contentAlignment = Alignment.Center,
                                    ) { Image(painterResource(RoomPictures.getValue(pic)), contentDescription = null, modifier = Modifier.fillMaxSize(.76f)) }
                                }
                            }
                        }
                    }
                }
            }
            Column {
                if (covers.isNotEmpty()) {
                    val cover = stringResource(Res.string.friends_picture_cover)
                    Row {
                        covers.forEach { url ->
                            Choice(face.cover == url, cover, colors, { onPick(RoomFace(tint = face.tint, cover = url)) }) {
                                // Something to see and tap before it has loaded, and without a connection.
                                AsyncImage(
                                    url,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().background(colors.content.copy(alpha = .06f)),
                                )
                            }
                        }
                        // As wide as the colours below, however few covers there are.
                        val empty = TINTS - covers.size
                        if (empty > 0) Spacer(Modifier.weight(empty.toFloat()))
                    }
                }
                Row {
                    repeat(TINTS) { n ->
                        Choice(
                            face.cover == null && tintOf(face, name) == n,
                            stringResource(Res.string.friends_picture_colour, n + 1, TINTS),
                            colors,
                            { onPick(RoomFace(tint = n, pic = face.pic)) },
                        ) { Box(Modifier.fillMaxSize().background(tint(n))) }
                    }
                }
            }
        }
    }
}
