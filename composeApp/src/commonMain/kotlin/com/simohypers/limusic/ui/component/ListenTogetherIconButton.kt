package com.simohypers.limusic.ui.component

import org.jetbrains.compose.resources.stringResource
import limusic.composeapp.generated.resources.ltd_title
import limusic.composeapp.generated.resources.Res
import com.simohypers.limusic.ui.icon.Headphones
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.domain.repository.ListenTogetherRepository
import com.simohypers.limusic.ui.icon.LimusicIcons
import org.koin.compose.koinInject

/**
 * The Listen Together entry in a top app bar, carrying a dot while a room is running.
 *
 * Shared by Home and Library rather than duplicated: the badge is the only thing that says a room
 * is still live once you have navigated away from it, so the two bars must not drift apart.
 *
 * Reads the repository rather than a ViewModel — a ViewModel here would be constructed on every
 * screen that shows the icon, and the only thing needed is one boolean off a StateFlow.
 */
@Composable
fun ListenTogetherIconButton(onClick: () -> Unit) {
    val repository = koinInject<ListenTogetherRepository>()
    val room by repository.room.collectAsStateWithLifecycle()

    DotIconButton(
        // Friends stands next to it on Home and has the people, so this one is about the listening.
        LimusicIcons.Headphones,
        dot = MaterialTheme.colorScheme.error.takeIf { room.inRoom },
        description = stringResource(Res.string.ltd_title),
        onClick = onClick,
    )
}

/** A top app bar's icon, wearing a [dot] of that colour while there is one. */
@Composable
internal fun DotIconButton(
    icon: ImageVector,
    dot: Color?,
    description: String? = null,
    onClick: () -> Unit,
) {
    Box {
        IconButton(onClick) { Icon(icon, contentDescription = description, tint = MaterialTheme.colorScheme.onBackground) }
        if (dot != null) {
            // A ring of page colour around the dot: without it the dot merges into the icon's own
            // dark shapes and stops reading as a badge.
            Box(
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 8.dp, bottom = 8.dp)
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(dot))
            }
        }
    }
}
