package de.mm20.launcher2.ui.launcher.search.deck

import androidx.annotation.DrawableRes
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
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.lens.SearchLens
import de.mm20.launcher2.ui.launcher.search.lens.iconRes
import de.mm20.launcher2.ui.launcher.search.lens.labelRes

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

internal val CoverFieldHeight = 46.dp
internal val UnfoldedSlabHeight = 52.dp

/**
 * The input tier of the B+ Composer slab: borderless on [DeckColors.composerField] so the unified
 * slab itself carries the silhouette.
 *
 * - When [activeLens] is not [SearchLens.All], a tappable sky-tinted inline pill names the active
 *   scope right beside the cursor and clears it on tap.
 * - While [reply] is set it becomes a reply box: a pill names who is being answered and cancels
 *   on tap, the keyboard writes prose, and Enter or Send sends.
 * - Song Search (tap Google Song Search / long-press Shazam) and Google Lens sit inside the
 *   trailing edge as bare icon/label controls with no outer rings.
 */
@Composable
internal fun DeckSearchInput(
    query: String,
    onQueryChange: (String) -> Unit,
    hint: String,
    activeLens: SearchLens,
    onClearLens: () -> Unit,
    focused: Boolean,
    onFocused: () -> Unit,
    onGo: () -> Unit,
    colors: DeckColors,
    modifier: Modifier = Modifier,
    height: Dp = CoverFieldHeight,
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
    val glyph by animateColorAsState(
        if (hasFocus) colors.content else colors.contentMuted,
        tween(140),
        label = "search glyph",
    )
    val textStyle = MaterialTheme.typography.bodyLarge.copy(
        fontSize = 16.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.1.sp,
    )
    val hasInlinePill = replying || activeLens != SearchLens.All

    Row(
        modifier = modifier
            .height(height)
            .background(colors.composerField)
            .padding(start = if (hasInlinePill) 8.dp else 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            reply != null -> {
                ReplyPill(title = reply.title, colors = colors, onCancel = reply.onCancel)
                Spacer(Modifier.width(8.dp))
            }

            activeLens != SearchLens.All -> {
                ActiveLensPill(lens = activeLens, colors = colors, onClear = onClearLens)
                Spacer(Modifier.width(8.dp))
            }

            else -> {
                Icon(
                    painter = painterResource(R.drawable.search_24px),
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                    tint = glyph,
                )
                Spacer(Modifier.width(9.dp))
            }
        }
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (field.text.isEmpty()) {
                Text(
                    text = when {
                        replying -> stringResource(R.string.search_reply_hint)
                        activeLens != SearchLens.All -> stringResource(R.string.search_hint_all)
                        else -> hint
                    },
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

/**
 * Sky-tinted inline scope pill inside the input field (borrowed from direction C): keeps the
 * active lens unmistakably visible right beside the query and clears it with one tap.
 */
@Composable
private fun ActiveLensPill(
    lens: SearchLens,
    colors: DeckColors,
    onClear: () -> Unit,
) {
    val label = stringResource(lens.labelRes)
    val clearLabel = stringResource(R.string.action_clear)
    val pill = RoundedCornerShape(15.dp)
    Box(
        modifier = Modifier
            .fillMaxHeight()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = clearLabel,
                onClick = onClear,
            )
            .semantics { contentDescription = "$clearLabel $label" },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .height(30.dp)
                .clip(pill)
                .background(colors.signalTile)
                .border(0.5.dp, colors.signalBorder, pill)
                .padding(start = 9.dp, end = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(lens.iconRes),
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = colors.signal,
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.signal,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.width(3.dp))
            Icon(
                painter = painterResource(R.drawable.close_20px),
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = colors.signal.copy(alpha = 0.78f),
            )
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
    val pill = RoundedCornerShape(16.dp)
    Box(
        modifier = Modifier
            .fillMaxHeight()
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
                .height(32.dp)
                .clip(pill)
                .background(colors.accentTile)
                .border(0.75.dp, colors.accentBorder, pill)
                .padding(start = 10.dp, end = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.reply_24px),
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = colors.accent,
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = stringResource(R.string.search_reply_to, title),
                modifier = Modifier.widthIn(max = 148.dp),
                style = MaterialTheme.typography.labelLarge,
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(4.dp))
            Icon(
                painter = painterResource(R.drawable.close_20px),
                contentDescription = null,
                modifier = Modifier.size(15.dp),
                tint = colors.contentMuted,
            )
        }
    }
}

/** A bare icon button for inline field actions such as Clear and Send. */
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
            .size(width = 34.dp, height = 40.dp)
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
 * A bare quick-assist control sitting inside the trailing end of the composer input (used for
 * Song Search / Shazam and Google Lens). Zero outer border or tile so the field stays unified.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DeckFieldAssistButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    colors: DeckColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    onLongClick: (() -> Unit)? = null,
) {
    val tint = if (colors.isDark) colors.content.copy(alpha = 0.86f) else colors.content
    Row(
        modifier = modifier
            .height(40.dp)
            .then(if (label == null) Modifier.width(40.dp) else Modifier)
            .clip(RoundedCornerShape(20.dp))
            .semantics { this.contentDescription = contentDescription }
            .combinedClickable(
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = if (label == null) 0.dp else 11.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = tint,
        )
        if (label != null) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                color = tint,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
