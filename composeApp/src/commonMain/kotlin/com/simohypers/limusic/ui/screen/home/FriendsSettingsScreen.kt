package com.simohypers.limusic.ui.screen.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.simohypers.limusic.expect.copyToClipboard
import com.simohypers.limusic.friends.Device
import com.simohypers.limusic.friends.FriendsView
import com.simohypers.limusic.ui.component.friends.AskSheet
import com.simohypers.limusic.ui.component.friends.OwnFace
import com.simohypers.limusic.ui.component.friends.PRIVACY_PAGE
import com.simohypers.limusic.ui.component.friends.WaysIn
import com.simohypers.limusic.ui.icon.Block
import com.simohypers.limusic.ui.icon.Computer
import com.simohypers.limusic.ui.icon.LimusicIcons
import com.simohypers.limusic.ui.icon.Smartphone
import com.simohypers.limusic.ui.theme.rounded
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.FriendsPage
import com.simohypers.limusic.viewModel.FriendsViewModel
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.delete
import limusic.composeapp.generated.resources.devices_this_phone
import limusic.composeapp.generated.resources.friends
import limusic.composeapp.generated.resources.friends_add_device
import limusic.composeapp.generated.resources.friends_add_device_desc
import limusic.composeapp.generated.resources.friends_another_device
import limusic.composeapp.generated.resources.friends_blocked
import limusic.composeapp.generated.resources.friends_blocked_hint
import limusic.composeapp.generated.resources.friends_copy_code
import limusic.composeapp.generated.resources.friends_count
import limusic.composeapp.generated.resources.friends_delete_desc
import limusic.composeapp.generated.resources.friends_delete_hint
import limusic.composeapp.generated.resources.friends_delete_profile
import limusic.composeapp.generated.resources.friends_delete_title
import limusic.composeapp.generated.resources.friends_devices
import limusic.composeapp.generated.resources.friends_devices_hint
import limusic.composeapp.generated.resources.friends_edit_title
import limusic.composeapp.generated.resources.friends_end_desc
import limusic.composeapp.generated.resources.friends_end_new_code
import limusic.composeapp.generated.resources.friends_end_new_code_hint
import limusic.composeapp.generated.resources.friends_end_title
import limusic.composeapp.generated.resources.friends_forget_hint
import limusic.composeapp.generated.resources.friends_have_profile
import limusic.composeapp.generated.resources.friends_hide
import limusic.composeapp.generated.resources.friends_intro_text
import limusic.composeapp.generated.resources.friends_new_code
import limusic.composeapp.generated.resources.friends_privacy
import limusic.composeapp.generated.resources.friends_privacy_apart
import limusic.composeapp.generated.resources.friends_privacy_more
import limusic.composeapp.generated.resources.friends_privacy_songs
import limusic.composeapp.generated.resources.friends_privacy_yours
import limusic.composeapp.generated.resources.friends_recovery_desc
import limusic.composeapp.generated.resources.friends_recovery_none
import limusic.composeapp.generated.resources.friends_recovery_title
import limusic.composeapp.generated.resources.friends_shares
import limusic.composeapp.generated.resources.friends_shares_hint
import limusic.composeapp.generated.resources.friends_sign_out
import limusic.composeapp.generated.resources.friends_sign_out_desc
import limusic.composeapp.generated.resources.friends_sign_out_hint
import limusic.composeapp.generated.resources.friends_sign_out_no_code
import limusic.composeapp.generated.resources.friends_sign_out_title
import limusic.composeapp.generated.resources.friends_signed_out_note
import limusic.composeapp.generated.resources.friends_unblock
import limusic.composeapp.generated.resources.show
import limusic.composeapp.generated.resources.sign_out
import limusic.composeapp.generated.resources.today
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/** Settings > Friends. What is about other people is in the Friends sheets. */
@Composable
fun FriendsSettingsScreen(
    innerPadding: PaddingValues,
    navController: NavController,
    viewModel: FriendsViewModel = koinInject(),
) {
    val view by viewModel.view.collectAsStateWithLifecycle()
    // Again when the sign-in comes or goes: the way back is shown without one too.
    LaunchedEffect(view.signedIn) { viewModel.loadAccount() }
    Column(
        Modifier
            .fillMaxSize()
            .padding(top = innerPadding.calculateTopPadding())
            .verticalScroll(rememberScrollState()),
    ) {
        SettingTopBar(title = stringResource(Res.string.friends), onBack = { navController.navigateUp() }, windowInsets = WindowInsets(0))
        Column(Modifier.padding(horizontal = 16.dp)) {
            if (view.signedIn) Profile(view, viewModel) else NoProfile(view, viewModel)
            Spacer(Modifier.height(innerPadding.calculateBottomPadding() + 24.dp))
        }
    }
}

@Composable
private fun NoProfile(
    view: FriendsView,
    viewModel: FriendsViewModel,
) {
    SettingCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val text = if (view.signedOut) Res.string.friends_signed_out_note else Res.string.friends_intro_text
            Text(stringResource(text), style = typo().bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            WaysIn(view, viewModel)
        }
    }
    Privacy()
    if (view.canReturn) {
        Spacer(Modifier.height(20.dp))
        SignOut(viewModel, stringResource(Res.string.friends_forget_hint))
    }
}

@Composable
private fun SignOut(
    viewModel: FriendsViewModel,
    hint: String = stringResource(Res.string.friends_sign_out_hint),
) {
    val account by viewModel.account.collectAsStateWithLifecycle()
    var leaving by remember { mutableStateOf(false) }
    Way(stringResource(Res.string.friends_sign_out), hint, MaterialTheme.colorScheme.onSurface) { leaving = true }
    if (leaving) {
        AskSheet(
            stringResource(Res.string.friends_sign_out_title),
            stringResource(Res.string.friends_sign_out_desc),
            stringResource(Res.string.sign_out),
            onDismiss = { leaving = false },
            danger = false,
            // The way back goes from this phone as well.
            more = { account.recovery?.let { CodeBox(it, viewModel) } ?: Line(stringResource(Res.string.friends_sign_out_no_code)) },
            onConfirm = viewModel::signOut,
        )
    }
}

@Composable
private fun Profile(
    view: FriendsView,
    viewModel: FriendsViewModel,
) {
    val account by viewModel.account.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf(false) }

    val me = view.me
    SettingCard {
        Column {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                OwnFace(me, 48.dp)
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(me.name, style = typo().labelMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(pluralStringResource(Res.plurals.friends_count, view.friends.size, view.friends.size), style = typo().bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton({ viewModel.open(FriendsPage.Edit) }) { Text(stringResource(Res.string.friends_edit_title)) }
            }
            SwitchRow(stringResource(Res.string.friends_shares), stringResource(Res.string.friends_shares_hint), me.sharing, viewModel::setSharing)
        }
    }

    SettingLabel(stringResource(Res.string.friends_another_device))
    SettingCard {
        Column(Modifier.padding(vertical = 14.dp)) {
            Recovery(account.recovery, viewModel)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Devices(account.devices, account.adding, viewModel)
        }
    }

    if (account.blocked.isNotEmpty()) {
        SettingLabel(stringResource(Res.string.friends_blocked))
        SettingCard {
            Column(Modifier.padding(vertical = 14.dp)) {
                Line(stringResource(Res.string.friends_blocked_hint), Modifier.padding(horizontal = 16.dp))
                account.blocked.forEach { Entry(LimusicIcons.Block, it.name, null, stringResource(Res.string.friends_unblock)) { viewModel.unblock(it.id) } }
            }
        }
    }

    Privacy()

    Spacer(Modifier.height(20.dp))
    SignOut(viewModel)
    Way(stringResource(Res.string.friends_delete_profile), stringResource(Res.string.friends_delete_hint), MaterialTheme.colorScheme.error) { deleting = true }

    if (deleting) {
        AskSheet(
            stringResource(Res.string.friends_delete_title),
            stringResource(Res.string.friends_delete_desc),
            stringResource(Res.string.delete),
            onDismiss = { deleting = false },
            onConfirm = viewModel::deleteProfile,
        )
    }
}

/** The recovery code, covered until it is asked for and again when the page is left. */
@Composable
private fun Recovery(
    code: String?,
    viewModel: FriendsViewModel,
) {
    var shown by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 16.dp)) {
        Title(stringResource(Res.string.friends_recovery_title))
        if (code == null) {
            Line(stringResource(Res.string.friends_recovery_none))
            FilledTonalButton(
                onClick = {
                    shown = true
                    viewModel.newRecovery()
                },
                modifier = Modifier.padding(top = 8.dp),
            ) { Text(stringResource(Res.string.friends_new_code)) }
            return@Column
        }
        Line(stringResource(Res.string.friends_recovery_desc))
        CodeBox(code, viewModel, Modifier.padding(top = 10.dp), shown) {
            shown = !shown
            viewModel.codeRead()
        }
    }
}

/** The recovery code itself, to be read or copied. */
@Composable
private fun CodeBox(
    code: String,
    viewModel: FriendsViewModel,
    modifier: Modifier = Modifier,
    shown: Boolean = false,
    onShow: (() -> Unit)? = null,
) {
    val title = stringResource(Res.string.friends_recovery_title)
    Column(
        modifier
            .fillMaxWidth()
            .clip(rounded(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 2.dp),
    ) {
        Text(
            (if (shown) code else "•".repeat(code.length)).chunked(4).joinToString(" "),
            style = typo().labelMedium,
            color = if (shown) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            if (onShow != null) TextButton(onShow) { Text(stringResource(if (shown) Res.string.friends_hide else Res.string.show)) }
            TextButton({
                copyToClipboard(title, code, secret = true)
                viewModel.codeRead()
            }) { Text(stringResource(Res.string.friends_copy_code)) }
        }
    }
}

@Composable
private fun Devices(
    devices: List<Device>,
    adding: String?,
    viewModel: FriendsViewModel,
) {
    Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Title(stringResource(Res.string.friends_devices))
            Line(stringResource(Res.string.friends_devices_hint))
        }
        Spacer(Modifier.width(12.dp))
        FilledTonalButton(viewModel::addDevice) { Text(stringResource(Res.string.friends_add_device), maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
    if (adding != null) {
        // It works for two minutes. By then the other device is in the list, or it is not.
        LaunchedEffect(adding) {
            delay(2.minutes)
            viewModel.loadAccount()
        }
        Column(
            Modifier
                .padding(start = 16.dp, end = 16.dp, top = 12.dp)
                .fillMaxWidth()
                .clip(rounded(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .padding(14.dp),
        ) {
            Text(adding.chunked(4).joinToString(" "), style = typo().headlineMedium.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.onSurface)
            Line(stringResource(Res.string.friends_add_device_desc, stringResource(Res.string.friends_have_profile)), Modifier.padding(top = 4.dp))
        }
    }
    Spacer(Modifier.height(4.dp))
    var ending by remember { mutableStateOf<Device?>(null) }
    var newCode by remember { mutableStateOf(false) }
    ending?.let { device ->
        AskSheet(
            stringResource(Res.string.friends_end_title, device.name),
            stringResource(Res.string.friends_end_desc),
            stringResource(Res.string.sign_out),
            onDismiss = { ending = null },
            danger = false,
            more = {
                Box(Modifier.clip(rounded(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                    SwitchRow(stringResource(Res.string.friends_end_new_code), stringResource(Res.string.friends_end_new_code_hint), newCode) { newCode = it }
                }
            },
        ) { viewModel.endDevice(device.id, newCode) }
    }
    devices.forEach { device ->
        Entry(
            if (device.name in PHONES) LimusicIcons.Smartphone else LimusicIcons.Computer,
            device.name,
            lastHere(device),
            stringResource(Res.string.sign_out).takeIf { !device.here },
        ) {
            newCode = false
            ending = device
        }
    }
}

/** What the apps call a phone in this list. */
private val PHONES = setOf("Android", "iPhone", "Phone")

@Composable
private fun lastHere(device: Device): String =
    when {
        device.here -> stringResource(Res.string.devices_this_phone)
        // The server counts its days in UTC.
        device.day >= LocalDate.now(ZoneOffset.UTC).toEpochDay() -> stringResource(Res.string.today)
        else -> DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(LocalDate.ofEpochDay(device.day))
    }

/** What Friends is and is not, as three plain facts, and the way to all of it. */
@Composable
private fun Privacy() {
    val links = LocalUriHandler.current
    SettingLabel(stringResource(Res.string.friends_privacy))
    SettingCard {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Line(stringResource(Res.string.friends_privacy_apart))
            Line(stringResource(Res.string.friends_privacy_songs))
            Line(stringResource(Res.string.friends_privacy_yours))
            TextButton({ links.openUri(PRIVACY_PAGE) }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(Res.string.friends_privacy_more)) }
        }
    }
}

@Composable
private fun Title(text: String) = Text(text, style = typo().labelMedium, color = MaterialTheme.colorScheme.onSurface)

@Composable
private fun Line(
    text: String,
    modifier: Modifier = Modifier,
) = Text(text, style = typo().bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)

/** A device, or somebody blocked: a name, when, and what can be done about it. */
@Composable
private fun Entry(
    icon: ImageVector,
    name: String,
    line: String?,
    action: String?,
    onAction: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(name, style = typo().labelSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (line != null) Line(line)
        }
        if (action != null) TextButton(onAction) { Text(action) }
    }
}

/** A way out, as Listen Together puts Leave room: a quiet row at the bottom, not a red button. */
@Composable
private fun Way(
    title: String,
    line: String,
    color: Color,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(rounded(20.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(title, style = typo().labelMedium, color = color)
        Spacer(Modifier.height(2.dp))
        Line(line)
    }
}
