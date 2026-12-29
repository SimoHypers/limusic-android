package com.simohypers.limusic.ui.component.friends

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.simohypers.limusic.friends.Face
import com.simohypers.limusic.friends.Friend
import com.simohypers.limusic.friends.FriendTrack
import com.simohypers.limusic.friends.FriendsSession
import com.simohypers.limusic.friends.Me
import com.simohypers.limusic.friends.Status
import com.simohypers.limusic.friends.TINTS
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.icon.MusicNote
import com.simohypers.limusic.ui.icon.Notifications
import com.simohypers.limusic.ui.theme.rounded
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.friends_dnd
import limusic.composeapp.generated.resources.friends_idle
import limusic.composeapp.generated.resources.friends_offline
import limusic.composeapp.generated.resources.friends_online
import limusic.composeapp.generated.resources.play
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

// The eight colours a face can have, as hue and saturation. Not the theme's: it is somebody's own
// colour, and has to be the same one on every friend's screen (desktop's `ui/friends.rs`).
private val Tints = listOf(348f to .86f, 24f to .84f, 44f to .62f, 130f to .42f, 182f to .62f, 209f to .9f, 258f to .86f, 318f to .62f)

internal fun tint(n: Int): Color {
    val (hue, saturation) = Tints[n.mod(TINTS)]
    return Color.hsl(hue, saturation, if (saturation < .7f) .62f else .76f)
}

/** Dark enough to read on every tint. */
private fun tintInk(n: Int) = Color.hsl(Tints[n.mod(TINTS)].first, .5f, .13f)

/** Fixed as well: a status is told by the same colour everywhere. */
@Composable
internal fun statusColour(status: Status): Color =
    when (status) {
        Status.On -> Color(0xFF3FB268)
        Status.Idle -> Color(0xFFE8A33D)
        Status.Dnd -> Color(0xFFE5534B)
        Status.Off -> MaterialTheme.colorScheme.onSurfaceVariant
    }

/** What a status is called on a friend. The user's own [Status.Off] is "Invisible": theirs could be either. */
internal fun statusWord(status: Status): StringResource =
    when (status) {
        Status.On -> Res.string.friends_online
        Status.Idle -> Res.string.friends_idle
        Status.Dnd -> Res.string.friends_dnd
        Status.Off -> Res.string.friends_offline
    }

/**
 * Somebody's face, a circle: their picture, or a cover, or their first letter, which also stands in
 * until the image is there. [picture] is one that is not on the server or not on this phone yet.
 */
@Composable
internal fun FaceCircle(
    face: Face,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
    picture: Any? = null,
) {
    val session = koinInject<FriendsSession>()
    val view by session.view.collectAsStateWithLifecycle()
    val image = picture ?: remember(face, view.photos) { session.photo(face) ?: face.cover }
    Box(modifier.size(size).clip(CircleShape).background(tint(face.tint)), contentAlignment = Alignment.Center) {
        Text(
            name.trim().firstOrNull()?.uppercase() ?: "?",
            // By the circle, not by the text size of the phone.
            style = TextStyle(fontSize = with(LocalDensity.current) { (size * .42f).toSp() }, fontWeight = FontWeight.Bold),
            color = tintInk(face.tint),
        )
        if (image != null) {
            AsyncImage(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size).scale(zoomOf(image as? String)))
        }
    }
}

/** A video's plain still is 4:3 with black bands above and below, which anything square would show. */
internal fun zoomOf(url: String?) = if (url.orEmpty().endsWith("hqdefault.jpg")) 1.36f else 1f

/**
 * A friend's face with how they are on it: the mark of their status, or a note in its colour while
 * they listen. Who is not here steps back and wears nothing. [bell]: they left something.
 */
@Composable
internal fun FriendFace(
    friend: Friend,
    size: Dp,
    modifier: Modifier = Modifier,
    bell: Boolean = false,
    // Not on the cover of their song, which says it already.
    note: Boolean = true,
) {
    val here = friend.status != Status.Off
    Marked(
        size = size,
        mark = if (here) ({ StatusMark(friend.status, it, listening = note && friend.now != null) }) else null,
        bell = bell,
        modifier = modifier,
    ) { FaceCircle(friend.face, friend.name, size, Modifier.alpha(if (here) 1f else .5f)) }
}

/** The user's own face, which also says when they are invisible. */
@Composable
internal fun OwnFace(
    me: Me,
    size: Dp,
    modifier: Modifier = Modifier,
) = Marked(size, mark = { StatusMark(me.status, it) }, bell = false, modifier) { FaceCircle(me.face, me.name, size) }

/**
 * What somebody plays, with their [face] on its corner in a hole of its own, so that it stands out on any cover.
 * A tap on the cover plays it, where that is of use.
 */
@Composable
internal fun FaceOnCover(
    track: FriendTrack,
    modifier: Modifier = Modifier,
    onPlay: (() -> Unit)? = null,
    face: @Composable (Dp) -> Unit,
) {
    val badge = 30.dp
    // How far it hangs over the cover.
    val over = 5.dp
    Box(modifier) {
        Box(
            Modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val at = size.width + (over - badge / 2).toPx()
                    drawCircle(Color.Black, (badge / 2 + 2.5.dp).toPx(), Offset(at, at), blendMode = BlendMode.Clear)
                },
        ) {
            val play = stringResource(Res.string.play)
            Cover(
                track,
                COVER,
                if (onPlay != null) Modifier.clip(rounded(COVER * .15f)).clickable(onClickLabel = play, role = Role.Button, onClick = onPlay) else Modifier,
                playSign = onPlay != null,
            )
        }
        Box(Modifier.align(Alignment.BottomEnd).offset(over, over)) { face(badge) }
    }
}

/** The cover a row begins with. */
internal val COVER = 72.dp

/** The marks stand in holes cut out of the face: it can lie on a picture, so there is no colour to ring them with. */
@Composable
private fun Marked(
    size: Dp,
    mark: (@Composable (Dp) -> Unit)?,
    bell: Boolean,
    modifier: Modifier,
    face: @Composable () -> Unit,
) {
    val side = (size * .3f).coerceIn(9.dp, 16.dp)
    val edge = 2.dp
    // How far a mark hangs over the face's square.
    val over = 1.dp
    Box(modifier.size(size)) {
        Box(
            Modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val hole = side.toPx() / 2 + edge.toPx()
                    val at = this.size.width + over.toPx() - side.toPx() / 2
                    if (mark != null) drawCircle(Color.Black, hole, Offset(at, at), blendMode = BlendMode.Clear)
                    if (bell) drawCircle(Color.Black, hole, Offset(at, this.size.width - at), blendMode = BlendMode.Clear)
                },
        ) { face() }
        if (mark != null) Box(Modifier.align(Alignment.BottomEnd).offset(over, over)) { mark(side) }
        if (bell) {
            Box(
                Modifier.align(Alignment.TopEnd).offset(over, -over).size(side).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) { Icon(LimusicIcons.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(side * .72f)) }
        }
    }
}

/**
 * The mark of a status, [side] across. Each has a shape of its own, for eyes that do not tell the
 * colours apart: full, a moon, a bar, a ring.
 */
@Composable
internal fun StatusMark(
    status: Status,
    side: Dp,
    listening: Boolean = false,
) {
    val colour = statusColour(status)
    if (listening) {
        Icon(LimusicIcons.MusicNote, contentDescription = null, tint = colour, modifier = Modifier.size(side))
        return
    }
    Spacer(
        Modifier
            .size(side)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawBehind {
                val r = size.width / 2
                drawCircle(colour)
                when (status) {
                    Status.On -> Unit
                    Status.Idle -> drawCircle(Color.Black, r * .72f, Offset(r * .55f, r * .55f), blendMode = BlendMode.Clear)
                    Status.Dnd ->
                        drawRoundRect(
                            Color.Black,
                            topLeft = Offset(r * .45f, r * .78f),
                            size = Size(r * 1.1f, r * .44f),
                            cornerRadius = CornerRadius(r * .22f),
                            blendMode = BlendMode.Clear,
                        )
                    Status.Off -> drawCircle(Color.Black, r * .5f, blendMode = BlendMode.Clear)
                }
            },
    )
}
