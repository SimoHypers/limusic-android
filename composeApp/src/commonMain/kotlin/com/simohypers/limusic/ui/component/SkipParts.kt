package com.simohypers.limusic.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.domain.mediaservice.SkipKind
import com.simohypers.limusic.domain.mediaservice.handler.MediaPlayerHandler
import com.simohypers.limusic.extension.formatDuration
import com.simohypers.limusic.ui.theme.SkipPartColor
import com.simohypers.limusic.ui.theme.typo
import kotlin.math.roundToLong
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.part_intro
import limusic.composeapp.generated.resources.part_offtopic
import limusic.composeapp.generated.resources.part_play
import limusic.composeapp.generated.resources.part_promo
import limusic.composeapp.generated.resources.part_skipped
import limusic.composeapp.generated.resources.part_sponsor
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * The parts SponsorBlock will skip, painted on the track of a seek bar where they are still ahead of
 * [played] (0..1). For the element that draws the track itself, or with the track's [height] where
 * that is taller. Every seek bar of what plays takes it.
 */
@Composable
fun Modifier.skipParts(
    played: Float,
    height: Dp = Dp.Unspecified,
    handler: MediaPlayerHandler = koinInject(),
): Modifier {
    val parts by handler.skipParts.collectAsStateWithLifecycle()
    if (parts.isEmpty()) return this
    return drawWithContent {
        drawContent()
        val h = if (height == Dp.Unspecified) size.height else height.toPx()
        for (part in parts) {
            val from = maxOf(part.start, played) * size.width
            // Two dp at least: a sponsor in a long episode is hardly wider.
            val to = minOf(maxOf(part.endInclusive * size.width, part.start * size.width + 2.dp.toPx()), size.width)
            if (from < to) drawRoundRect(SkipPartColor, Offset(from, (size.height - h) / 2), Size(to - from, h), CornerRadius(h / 2))
        }
    }
}

/** The short messages over the bottom of a page, one above the other when there are two. */
@Composable
fun BottomPills(modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        SkippedPill()
        BusyPill()
    }
}

/** A part was just skipped: says so, with the way back. The handler takes it away again. */
@Composable
private fun SkippedPill(handler: MediaPlayerHandler = koinInject()) {
    val now by handler.skippedPart.collectAsStateWithLifecycle()
    // Kept while the pill fades out.
    var skip by remember { mutableStateOf(now) }
    LaunchedEffect(now) { if (now != null) skip = now }
    AnimatedVisibility(now != null, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
        val it = now ?: skip ?: return@AnimatedVisibility
        Row(
            Modifier
                .padding(horizontal = 16.dp)
                .shadow(6.dp, CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest, CircleShape)
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val kind =
                when (it.kind) {
                    SkipKind.OFFTOPIC -> Res.string.part_offtopic
                    SkipKind.SPONSOR -> Res.string.part_sponsor
                    SkipKind.PROMO -> Res.string.part_promo
                    SkipKind.INTRO -> Res.string.part_intro
                }
            Text(
                stringResource(Res.string.part_skipped, stringResource(kind), formatDuration((it.to - it.from).roundToLong() * 1000)),
                style = typo().labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            TextButton(onClick = handler::playSkipped) { Text(stringResource(Res.string.part_play), style = typo().labelLarge) }
        }
    }
}
