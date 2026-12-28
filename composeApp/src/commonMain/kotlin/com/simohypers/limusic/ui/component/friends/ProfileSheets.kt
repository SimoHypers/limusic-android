package com.simohypers.limusic.ui.component.friends

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.simohypers.limusic.friends.Face
import com.simohypers.limusic.friends.NAME_MAX
import com.simohypers.limusic.friends.TINTS
import com.simohypers.limusic.friends.cleanCode
import com.simohypers.limusic.friends.cleanName
import com.simohypers.limusic.ui.component.SettingSheet
import com.simohypers.limusic.ui.component.SurfaceDarkColors
import com.simohypers.limusic.ui.theme.rounded
import com.simohypers.limusic.ui.theme.typo
import com.simohypers.limusic.viewModel.FriendsPage
import com.simohypers.limusic.viewModel.FriendsViewModel
import limusic.composeapp.generated.resources.Res
import limusic.composeapp.generated.resources.friends_code
import limusic.composeapp.generated.resources.friends_edit_title
import limusic.composeapp.generated.resources.friends_go
import limusic.composeapp.generated.resources.friends_have_profile
import limusic.composeapp.generated.resources.friends_name_placeholder
import limusic.composeapp.generated.resources.friends_nickname
import limusic.composeapp.generated.resources.friends_picture
import limusic.composeapp.generated.resources.friends_picture_colour
import limusic.composeapp.generated.resources.friends_picture_cover
import limusic.composeapp.generated.resources.friends_privacy_more
import limusic.composeapp.generated.resources.friends_restore_desc
import limusic.composeapp.generated.resources.friends_restore_go
import limusic.composeapp.generated.resources.friends_restore_title
import limusic.composeapp.generated.resources.friends_setup_note
import limusic.composeapp.generated.resources.friends_start
import limusic.composeapp.generated.resources.save
import org.jetbrains.compose.resources.stringResource
import kotlin.random.Random

private const val PRIVACY_PAGE = "https://limusic.app/privacy/"

/** Making a profile: a nickname, which is never the Google account's, and a face. */
@Composable
internal fun SetupSheet(
    page: FriendsPage.Setup,
    viewModel: FriendsViewModel,
    onDismiss: () -> Unit,
) {
    // A colour of its own to start on, not everyone on the same pink.
    val start = remember { Face(tint = Random.nextInt(TINTS)) }
    ProfileSheet(
        title = stringResource(Res.string.friends_start),
        done = stringResource(Res.string.friends_go),
        name = "",
        face = start,
        viewModel = viewModel,
        onDismiss = onDismiss,
        onDone = { name, face -> viewModel.create(page, name, face) },
        note = { colors -> SetupNote(colors) },
    ) {
        FilledTonalButton(
            onClick = {
                onDismiss()
                viewModel.open(FriendsPage.Restore(page.then))
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
        ) { Text(stringResource(Res.string.friends_have_profile), maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
internal fun EditSheet(
    viewModel: FriendsViewModel,
    onDismiss: () -> Unit,
) {
    val me = remember { viewModel.view.value.me }
    ProfileSheet(
        title = stringResource(Res.string.friends_edit_title),
        done = stringResource(Res.string.save),
        name = me.name,
        face = me.face,
        viewModel = viewModel,
        onDismiss = onDismiss,
        onDone = viewModel::save,
    )
}

/** What friends see and who it is for, with the way to the page that says it all. */
@Composable
private fun SetupNote(colors: SurfaceDarkColors) {
    val more = stringResource(Res.string.friends_privacy_more)
    val note = stringResource(Res.string.friends_setup_note)
    Text(
        buildAnnotatedString {
            append("$note ")
            withLink(LinkAnnotation.Url(PRIVACY_PAGE, TextLinkStyles(SpanStyle(color = colors.content, textDecoration = TextDecoration.Underline)))) { append(more) }
        },
        style = typo().bodySmall,
        color = colors.subtitle,
    )
}

@Composable
private fun ProfileSheet(
    title: String,
    done: String,
    name: String,
    face: Face,
    viewModel: FriendsViewModel,
    onDismiss: () -> Unit,
    onDone: (String, Face) -> Unit,
    note: (@Composable (SurfaceDarkColors) -> Unit)? = null,
    other: (@Composable () -> Unit)? = null,
) {
    var typed by rememberSaveable { mutableStateOf(name) }
    var worn by remember { mutableStateOf(face) }
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val covers by produceState(emptyList<String>()) { value = viewModel.covers(first = face.cover) }
    val clean = cleanName(typed)
    val go = { if (clean != null) onDone(clean, worn) }
    SettingSheet(title, onDismiss, fieldOnTop = true) { colors ->
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FaceCircle(worn, typed, 60.dp)
                Spacer(Modifier.width(16.dp))
                OutlinedTextField(
                    value = typed,
                    onValueChange = { if (it.codePointCount(0, it.length) <= NAME_MAX) typed = it },
                    singleLine = true,
                    label = { Text(stringResource(Res.string.friends_nickname)) },
                    placeholder = { Text(stringResource(Res.string.friends_name_placeholder)) },
                    textStyle = typo().bodyMedium.copy(color = colors.content),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    shape = rounded(12.dp),
                    modifier = Modifier.weight(1f),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(Res.string.friends_picture), style = typo().bodySmall, color = colors.subtitle)
                val own = worn.photo != null
                if (covers.isNotEmpty()) {
                    val cover = stringResource(Res.string.friends_picture_cover)
                    Row {
                        covers.forEach { url ->
                            Choice(!own && worn.cover == url, cover, colors, { worn = Face(tint = worn.tint, cover = url) }) {
                                AsyncImage(url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                            }
                        }
                        // As wide as the colours below, however few covers there are.
                        if (covers.size < TINTS) Spacer(Modifier.weight((TINTS - covers.size).toFloat()))
                    }
                }
                Row {
                    repeat(TINTS) { n ->
                        Choice(
                            !own && worn.cover == null && worn.tint == n,
                            stringResource(Res.string.friends_picture_colour, n + 1, TINTS),
                            colors,
                            { worn = Face(tint = n) },
                        ) { Box(Modifier.fillMaxSize().background(tint(n))) }
                    }
                }
            }
            note?.invoke(colors)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                WideButton(done, enabled = clean != null, busy = busy, onClick = go)
                other?.invoke()
            }
        }
    }
}

/** One of eight in a row. The picked one wears a ring. */
@Composable
private fun RowScope.Choice(
    selected: Boolean,
    description: String,
    colors: SurfaceDarkColors,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier
            .weight(1f)
            .aspectRatio(1f)
            .clip(CircleShape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = description }
            .border(2.dp, if (selected) colors.content else Color.Transparent, CircleShape)
            .padding(5.dp)
            .clip(CircleShape),
    ) { content() }
}

/** "I have a profile already": the recovery code, or the code another device shows. */
@Composable
internal fun RestoreSheet(
    page: FriendsPage.Restore,
    viewModel: FriendsViewModel,
    onDismiss: () -> Unit,
) {
    // Not saved with the screen: it opens the profile.
    var code by remember { mutableStateOf("") }
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val go = { if (cleanCode(code).isNotEmpty()) viewModel.restore(page, code) }
    SettingSheet(stringResource(Res.string.friends_restore_title), onDismiss) { colors ->
        Text(stringResource(Res.string.friends_restore_desc), style = typo().bodyMedium, color = colors.subtitle)
        OutlinedTextField(
            value = code,
            onValueChange = { code = it },
            singleLine = true,
            label = { Text(stringResource(Res.string.friends_code)) },
            textStyle = typo().bodyMedium.copy(color = colors.content),
            // A password to the keyboard, which then learns nothing of it.
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { go() }),
            shape = rounded(12.dp),
            modifier = Modifier.fillMaxWidth(),
        )
        WideButton(stringResource(Res.string.friends_restore_go), enabled = cleanCode(code).isNotEmpty(), busy = busy, onClick = go)
    }
}
