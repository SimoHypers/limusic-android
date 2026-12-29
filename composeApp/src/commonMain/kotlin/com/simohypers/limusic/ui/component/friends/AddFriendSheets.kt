package com.simohypers.limusic.ui.component.friends

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.simohypers.limusic.expect.copyToClipboard
import com.simohypers.limusic.expect.shareUrl
import com.simohypers.limusic.friends.Link
import com.simohypers.limusic.friends.PHOTO_MAX_BYTES
import com.simohypers.limusic.friends.codeInLink
import com.simohypers.limusic.friends.friendLink
import com.simohypers.limusic.ui.component.LimusicLoader
import com.simohypers.limusic.ui.component.RoomQrScanner
import com.simohypers.limusic.ui.component.ScannerWords
import com.simohypers.limusic.ui.component.SettingSheet
import com.simohypers.limusic.ui.icon.Check
import com.simohypers.limusic.ui.icon.ContentCopy
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.icon.QrCodeScanner
import com.simohypers.limusic.ui.icon.Share
import com.simohypers.limusic.ui.screen.home.QrToggle
import com.simohypers.limusic.ui.theme.rounded
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.FriendsPage
import com.simohypers.limusic.viewModel.FriendsViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.io.encoding.Base64
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.add
import limusic.composeapp.generated.resources.friends_add
import limusic.composeapp.generated.resources.friends_add_desc
import limusic.composeapp.generated.resources.friends_add_setup_first
import limusic.composeapp.generated.resources.friends_add_title
import limusic.composeapp.generated.resources.friends_code_placeholder
import limusic.composeapp.generated.resources.friends_got_code
import limusic.composeapp.generated.resources.friends_invite_desc
import limusic.composeapp.generated.resources.friends_new_link
import limusic.composeapp.generated.resources.friends_qr_description
import limusic.composeapp.generated.resources.friends_qr_hint
import limusic.composeapp.generated.resources.friends_scan_hint
import limusic.composeapp.generated.resources.friends_scan_title
import limusic.composeapp.generated.resources.friends_scan_wrong
import limusic.composeapp.generated.resources.friends_sign_in_again
import limusic.composeapp.generated.resources.friends_signed_out_note
import limusic.composeapp.generated.resources.friends_start
import limusic.composeapp.generated.resources.friends_works_for
import limusic.composeapp.generated.resources.ltd_copied
import limusic.composeapp.generated.resources.ltd_copy
import limusic.composeapp.generated.resources.ltd_scan
import limusic.composeapp.generated.resources.share
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Add friend: the link that makes whoever opens it one, and a place for somebody else's. */
@Composable
internal fun AddFriendSheet(
    viewModel: FriendsViewModel,
    onDismiss: () -> Unit,
) {
    val link by viewModel.link.collectAsStateWithLifecycle()
    // Asked for on every way in: how many people it still works for changes as they open it.
    LaunchedEffect(Unit) { viewModel.loadLink() }
    SettingSheet(stringResource(Res.string.friends_add), onDismiss) { colors ->
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(Res.string.friends_invite_desc), style = typo().bodyMedium, color = colors.subtitle)
            OwnLink(link)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(link?.let { worksFor(it) }.orEmpty(), style = typo().bodySmall, color = colors.subtitle, modifier = Modifier.weight(1f))
                TextButton({ viewModel.loadLink(fresh = true) }, enabled = link != null) { Text(stringResource(Res.string.friends_new_link)) }
            }
            Text(stringResource(Res.string.friends_got_code), style = typo().titleMedium, color = colors.content, modifier = Modifier.padding(top = 4.dp))
            TheirLink(viewModel)
        }
    }
}

@Composable
private fun worksFor(link: Link): String {
    val until = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(Instant.ofEpochSecond(link.expiresAt).atZone(ZoneId.systemDefault()))
    return pluralStringResource(Res.plurals.friends_works_for, link.left, link.left, until)
}

/** Share, Copy, and the QR code for a friend who stands next to you. */
@Composable
private fun OwnLink(link: Link?) {
    val url = link?.let { friendLink(it.code) }
    val scope = rememberCoroutineScope()
    var copied by remember { mutableStateOf(false) }
    val title = stringResource(Res.string.friends_add)
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ url?.let { shareUrl(title, it) } }, Modifier.weight(1f).heightIn(min = 44.dp), enabled = url != null) {
                Icon(LimusicIcons.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.share), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalButton(
                onClick = {
                    copyToClipboard(title, url.orEmpty())
                    copied = true
                    scope.launch {
                        delay(1600)
                        copied = false
                    }
                },
                modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                enabled = url != null,
            ) {
                Icon(if (copied) LimusicIcons.Check else LimusicIcons.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(if (copied) Res.string.ltd_copied else Res.string.ltd_copy), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (url != null) {
            Spacer(Modifier.size(8.dp))
            QrToggle(url, description = stringResource(Res.string.friends_qr_description), hint = stringResource(Res.string.friends_qr_hint), live = true)
        }
    }
}

/** Somebody's link or code: pasted, typed, or scanned off their screen. */
@Composable
private fun TheirLink(viewModel: FriendsViewModel) {
    var typed by rememberSaveable { mutableStateOf("") }
    var scanning by rememberSaveable { mutableStateOf(false) }
    var cameraAt by remember { mutableStateOf<Offset?>(null) }
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    OutlinedTextField(
        value = typed,
        onValueChange = { typed = it },
        singleLine = true,
        placeholder = { Text(stringResource(Res.string.friends_code_placeholder), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        textStyle = typo().bodyMedium,
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { viewModel.enter(typed) }),
        trailingIcon = {
            when {
                busy -> LimusicLoader(Modifier.size(20.dp))
                typed.isNotBlank() -> TextButton({ viewModel.enter(typed) }, Modifier.padding(end = 4.dp)) { Text(stringResource(Res.string.add)) }
                else ->
                    IconButton(
                        { scanning = true },
                        Modifier.onGloballyPositioned { cameraAt = it.positionOnScreen() + Offset(it.size.width / 2f, it.size.height / 2f) },
                    ) { Icon(LimusicIcons.QrCodeScanner, contentDescription = stringResource(Res.string.ltd_scan)) }
            }
        },
        shape = rounded(12.dp),
        modifier = Modifier.fillMaxWidth(),
    )
    if (scanning) {
        RoomQrScanner(
            name = null,
            origin = cameraAt,
            onRoom = { code ->
                scanning = false
                viewModel.enter(code)
            },
            onDismiss = { scanning = false },
            read = ::codeInLink,
            words = ScannerWords(Res.string.friends_scan_title, Res.string.friends_scan_hint, Res.string.friends_scan_wrong),
        )
    }
}

/** Who a link is from, asked before anybody becomes a friend: any page can open one. */
@Composable
internal fun ConfirmFriendSheet(
    page: FriendsPage.Confirm,
    viewModel: FriendsViewModel,
    onDismiss: () -> Unit,
) {
    val view by viewModel.view.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val owner = page.owner
    // It comes with the answer: whoever asks may have no profile to fetch it with.
    val picture =
        remember(owner) { owner.picture?.let { runCatching { Base64.decode(it) }.getOrNull() }?.takeIf { it.size <= PHOTO_MAX_BYTES } }
    SettingSheet(stringResource(Res.string.friends_add_title, owner.name), onDismiss) { colors ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FaceCircle(owner.face, owner.name, COVER, picture = picture)
            Text(
                stringResource(
                    when {
                        view.signedIn -> Res.string.friends_add_desc
                        view.canReturn -> Res.string.friends_signed_out_note
                        else -> Res.string.friends_add_setup_first
                    },
                ),
                style = typo().bodyMedium,
                color = colors.subtitle,
                modifier = Modifier.padding(start = 16.dp),
            )
        }
        if (view.signedIn) {
            WideButton(stringResource(Res.string.friends_add), busy = busy) { viewModel.accept(page) }
        } else if (view.canReturn) {
            // Their own profile first: a new one would take the place of the way back.
            WideButton(stringResource(Res.string.friends_sign_in_again), busy = busy) { viewModel.signInAgain() }
        } else {
            WideButton(stringResource(Res.string.friends_start)) {
                onDismiss()
                viewModel.open(FriendsPage.Setup(page.code))
            }
        }
    }
}
