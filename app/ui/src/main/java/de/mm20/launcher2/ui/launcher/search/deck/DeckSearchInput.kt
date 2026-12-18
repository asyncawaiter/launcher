package de.mm20.launcher2.ui.launcher.search.deck

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.annotation.DrawableRes
import de.mm20.launcher2.ui.R

/**
 * What the field is doing while it answers a notification instead of searching.
 *
 * @param title who the reply goes to.
 */
internal class ReplyField(
    val title: String,
    val text: String,
    val onTextChange: (String) -> Unit,
    val onSend: () -> Unit,
    val onCancel: () -> Unit,
)

/** The command pill is this tall, and a full pill: its corner is half of that. */
private val FieldHeight = 48.dp
private val FieldShape = RoundedCornerShape(24.dp)

/**
 * The command pill, the last row of the Search deck: frosted glass with a hairline that brightens
 * while the cursor is in it, and room on its trailing edge for the always-visible toggles.
 *
 * While [reply] is set it is a reply box: a pill names who is being answered and cancels on tap,
 * the keyboard writes prose, and Enter or Send sends.
 *
 * @param focused whether the field should hold focus. Focus is requested and given up to follow
 * it, so the scaffold stays the one place that decides when the keyboard is up.
 * @param onFocused called when the user puts the cursor in the field.
 */
@Composable
internal fun DeckSearchInput(
    query: String,
    onQueryChange: (String) -> Unit,
    hint: String,
    @DrawableRes leadingIcon: Int,
    focused: Boolean,
    onFocused: () -> Unit,
    onGo: () -> Unit,
    colors: DeckColors,
    modifier: Modifier = Modifier,
    reply: ReplyField? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(focused) {
        if (focused) focusRequester.requestFocus() else focusManager.clearFocus()
    }

    val replying = reply != null
    val text = reply?.text ?: query
    val onTextChange = reply?.onTextChange ?: onQueryChange

    // The field keeps its own cursor. It only takes the text back when something other than
    // typing changed it (Clear, Paste, Undo, entering or leaving a reply), and then puts the
    // cursor at the end.
    var field by remember(replying) { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    if (field.text != text) {
        field = TextFieldValue(text, TextRange(text.length))
    }

    var hasFocus by remember { mutableStateOf(false) }
    val rim by animateColorAsState(if (hasFocus) colors.fieldBorderFocused else colors.fieldBorder, tween(140))
    val glyph by animateColorAsState(if (hasFocus) colors.content else colors.contentMuted, tween(140))
    val textStyle = MaterialTheme.typography.bodyLarge.copy(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp,
    )
    Row(
        modifier = modifier
            .height(FieldHeight)
            .clip(FieldShape)
            .background(colors.field)
            .border(0.75.dp, rim, FieldShape)
            // A reply's pill sits the same 7dp from the field's edge on every side it touches.
            .padding(start = if (replying) 7.dp else 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (reply != null) {
            ReplyPill(title = reply.title, colors = colors, onCancel = reply.onCancel)
            Spacer(Modifier.width(9.dp))
        } else {
            Icon(
                painter = painterResource(leadingIcon),
                contentDescription = null,
                modifier = Modifier.size(19.dp),
                tint = glyph,
            )
            Spacer(Modifier.width(9.dp))
        }
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (field.text.isEmpty()) {
                Text(
                    text = if (replying) stringResource(R.string.search_reply_hint) else hint,
                    style = textStyle,
                    color = colors.contentFaint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = field,
                onValueChange = {
                    val changed = it.text != field.text
                    field = it
                    if (changed) onTextChange(it.text)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged {
                        hasFocus = it.isFocused
                        if (it.isFocused) onFocused()
                    },
                textStyle = textStyle.copy(color = colors.content),
                singleLine = true,
                cursorBrush = SolidColor(colors.signal),
                keyboardOptions = if (replying) {
                    KeyboardOptions(
                        imeAction = ImeAction.Send,
                        autoCorrectEnabled = true,
                        capitalization = KeyboardCapitalization.Sentences,
                    )
                } else {
                    KeyboardOptions(
                        imeAction = ImeAction.Go,
                        autoCorrectEnabled = false,
                        capitalization = KeyboardCapitalization.None,
                    )
                },
                keyboardActions = KeyboardActions(
                    onGo = { onGo() },
                    onSend = { reply?.onSend?.invoke() },
                ),
            )
        }
        if (reply != null) {
            DeckIconButton(
                icon = R.drawable.send_24px,
                contentDescription = stringResource(R.string.search_reply_send),
                colors = colors,
                enabled = field.text.isNotBlank(),
                accent = true,
                onClick = reply.onSend,
            )
        } else {
            if (field.text.isNotEmpty()) {
                DeckIconButton(
                    icon = R.drawable.close_20px,
                    contentDescription = stringResource(R.string.action_clear),
                    colors = colors,
                    onClick = { onQueryChange("") },
                )
            }
            trailing()
        }
    }
}

/** Says who the reply goes to. The whole pill, at the field's full height, cancels the reply. */
@Composable
private fun ReplyPill(
    title: String,
    colors: DeckColors,
    onCancel: () -> Unit,
) {
    val pill = RoundedCornerShape(17.dp)
    Box(
        modifier = Modifier
            .height(FieldHeight)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = stringResource(R.string.search_reply_cancel),
                onClick = onCancel,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .height(34.dp)
                .clip(pill)
                .background(colors.accentTile)
                .border(0.75.dp, colors.accentBorder, pill)
                .padding(start = 11.dp, end = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.reply_24px),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = colors.accent,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.search_reply_to, title),
                modifier = Modifier.widthIn(max = 150.dp),
                style = MaterialTheme.typography.labelLarge,
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                painter = painterResource(R.drawable.close_20px),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = colors.contentMuted,
            )
        }
    }
}

/** A bare 48dp icon button for one-off actions such as Clear and Send. */
@Composable
internal fun DeckIconButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    colors: DeckColors,
    onClick: () -> Unit,
    enabled: Boolean = true,
    accent: Boolean = false,
) {
    Box(
        modifier = Modifier
            .size(width = 36.dp, height = 40.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = contentDescription,
            modifier = Modifier.size(if (accent) 20.dp else 18.dp),
            tint = when {
                !enabled -> colors.contentMuted.copy(alpha = 0.4f)
                accent -> colors.accent
                else -> colors.contentMuted
            },
        )
    }
}

/**
 * A dedicated smoked-glass quick-launch button sitting right beside the Search command pill
 * (used for Gemini Live and Google Lens). Full [FieldHeight] tall for effortless right-thumb
 * reach; icon-only on Cover and labelled on Unfolded.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DeckAssistButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    colors: DeckColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    signal: Boolean = false,
    onLongClick: (() -> Unit)? = null,
) {
    val fill = if (signal) colors.signalTile else colors.tile
    val rim = if (signal) colors.signalBorder else colors.tileBorder
    val tint = if (signal) colors.signal else colors.content
    Row(
        modifier = modifier
            .height(FieldHeight)
            .then(if (label == null) Modifier.width(46.dp) else Modifier)
            .deckGlass(
                fill = fill,
                rim = rim,
                shape = FieldShape,
                rimWidth = if (signal) 0.75.dp else 0.5.dp,
            )
            .semantics { this.contentDescription = contentDescription }
            .combinedClickable(
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = if (label == null) 0.dp else 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(if (label == null) 21.dp else 19.dp),
            tint = tint,
        )
        if (label != null) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = if (signal) FontWeight.SemiBold else FontWeight.Medium,
                color = if (signal) colors.signal else colors.content,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
