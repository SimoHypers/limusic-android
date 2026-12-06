package com.simohypers.limusic.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInCubic
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.simohypers.limusic.ui.icon.Close
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.theme.rounded
import com.simohypers.limusic.ui.theme.typo
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.close
import org.jetbrains.compose.resources.stringResource

/** A card above the mini player with an optional [action] button, dismiss button and [below] content. */
@Composable
fun FloatingBanner(
    visible: Boolean,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleMaxLines: Int = Int.MAX_VALUE,
    leading: (@Composable () -> Unit)? = null,
    action: Pair<String, () -> Unit>? = null,
    onDismiss: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
) {
    // Expands with its top gap so anything stacked above moves smoothly.
    AnimatedVisibility(
        visible,
        modifier,
        enter = expandVertically(tween(350, easing = EaseOutCubic), expandFrom = Alignment.Top, clip = false),
        exit = shrinkVertically(tween(250, easing = EaseInCubic), shrinkTowards = Alignment.Top, clip = false),
    ) {
        Column(
            Modifier
                .padding(top = 8.dp)
                .fillMaxWidth()
                .shadow(6.dp, rounded(12.dp))
                .clip(rounded(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(
                    start = if (leading != null) 10.dp else 16.dp,
                    // The dismiss button's touch target already pads it.
                    end = if (onDismiss != null) 4.dp else 10.dp,
                    top = 10.dp,
                    bottom = 10.dp,
                ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                leading?.invoke()
                Column(Modifier.weight(1f).padding(start = if (leading != null) 4.dp else 0.dp)) {
                    Text(
                        title,
                        style = typo().labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            style = typo().bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = subtitleMaxLines,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (action != null) {
                    Button(
                        onClick = action.second,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        modifier = Modifier.height(36.dp),
                    ) {
                        Text(action.first, style = typo().labelLarge)
                    }
                }
                if (onDismiss != null) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            LimusicIcons.Close,
                            contentDescription = stringResource(Res.string.close),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
            below?.invoke()
        }
    }
}

/** [value], or the last non-null one while it's null, so a banner keeps its content as it hides. */
@Composable
internal fun <T : Any> rememberLastNonNull(value: T?): T? {
    val last = remember { LastValue<T>() }
    SideEffect { if (value != null) last.value = value }
    return value ?: last.value
}

private class LastValue<T : Any> {
    var value: T? = null
}
