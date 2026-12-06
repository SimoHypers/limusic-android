package com.simohypers.limusic.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.updater.Updater
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.update_available
import limusic.composeapp.generated.resources.update_closes_to_install
import limusic.composeapp.generated.resources.update_downloading
import limusic.composeapp.generated.resources.update_install
import limusic.composeapp.generated.resources.update_installing
import org.jetbrains.compose.resources.stringResource

/** Desktop's update banner: "Version X is available" with Update and ✕, progress in place. */
@Composable
fun UpdateBanner(modifier: Modifier = Modifier) {
    val state by Updater.state.collectAsStateWithLifecycle()
    val version = rememberLastNonNull(state.available)?.version.orEmpty()
    val progress = state.progress
    FloatingBanner(
        visible = state.available != null,
        title =
            stringResource(
                when {
                    progress == null -> Res.string.update_available
                    progress < 1f -> Res.string.update_downloading
                    else -> Res.string.update_installing
                },
                version,
            ),
        modifier = modifier,
        subtitle =
            if (progress != null && progress < 1f) {
                "${(progress * 100).toInt()}%"
            } else {
                stringResource(Res.string.update_closes_to_install)
            },
        action = if (progress == null) stringResource(Res.string.update_install) to Updater::install else null,
        onDismiss = if (progress == null) Updater::dismiss else null,
        below =
            progress?.let {
                {
                    LinearProgressIndicator(
                        progress = { it },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, end = 12.dp),
                    )
                }
            },
    )
}
