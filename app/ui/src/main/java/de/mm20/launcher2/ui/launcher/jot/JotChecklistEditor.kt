package de.mm20.launcher2.ui.launcher.jot

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import de.mm20.launcher2.ui.R

/**
 * The checklist of the jot being edited. Return adds the next item, deleting backwards out of an
 * empty one removes it, and the handle on the right drags an item to its place.
 */
@Composable
internal fun JotChecklistEditor(
    draft: JotEditDraft,
    modifier: Modifier = Modifier,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val heights = remember(draft) { mutableStateMapOf<String, Int>() }
    var draggingId by remember(draft) { mutableStateOf<String?>(null) }
    var dragOffset by remember(draft) { mutableFloatStateOf(0f) }

    // shortcut: dragging does not scroll the editor, so a long list takes more than one drag; add
    // edge scrolling if lists outgrow a screen.
    fun drag(item: JotChecklistDraftItem, delta: Float) {
        dragOffset += delta
        while (true) {
            val index = draft.items.indexOf(item)
            val step = if (dragOffset > 0) 1 else -1
            val neighbour = draft.items.getOrNull(index + step)?.let { heights[it.id] } ?: return
            if (dragOffset * step <= neighbour / 2f) return
            draft.moveItem(item, step)
            dragOffset -= neighbour * step
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        draft.items.forEach { item ->
            key(item.id) {
                val dragging = draggingId == item.id
                JotChecklistItemRow(
                    draft = draft,
                    item = item,
                    onDragStart = {
                        draggingId = item.id
                        dragOffset = 0f
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onDrag = { drag(item, it) },
                    onDragEnd = { draggingId = null },
                    modifier = Modifier
                        .onSizeChanged { heights[item.id] = it.height }
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (dragging) dragOffset else 0f
                            alpha = if (dragging) 0.8f else 1f
                        },
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 32.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button) { draft.addItem() }
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.add_24px),
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Add item",
                    color = scheme.onSurfaceVariant,
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Box(Modifier.weight(1f))
            trailingAction?.invoke()
        }
    }
}

@Composable
private fun JotChecklistItemRow(
    draft: JotEditDraft,
    item: JotChecklistDraftItem,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val name = item.text.text.toString().ifBlank { "New item" }

    LaunchedEffect(item) {
        snapshotFlow { '\n' in item.text.text }.collect { if (it) draft.splitItem(item) }
    }

    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .toggleable(value = item.done, role = Role.Checkbox, onValueChange = { item.done = it })
                .semantics { contentDescription = name },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(
                    if (item.done) R.drawable.check_circle_24px_filled else R.drawable.radio_button_unchecked_24px
                ),
                contentDescription = null,
                tint = if (item.done) scheme.primary else scheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        JotLinkTextField(
            state = item.text,
            placeholder = "New item",
            style = TextStyle(
                fontSize = 13.5.sp,
                lineHeight = 18.sp,
                color = if (item.done) scheme.onSurfaceVariant else scheme.onSurface,
                textDecoration = if (item.done) TextDecoration.LineThrough else null,
            ),
            focusRequested = draft.focusItemId == item.id,
            onFocusTaken = { draft.focusItemId = null },
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 8.dp),
            fieldModifier = Modifier.onPreviewKeyEvent {
                val backspace = it.type == KeyEventType.KeyDown && it.key == Key.Backspace
                if (backspace && item.text.text.isEmpty()) {
                    draft.removeItem(item, focusPrevious = true)
                    true
                } else {
                    false
                }
            },
        )
        JotIconButton(
            icon = R.drawable.close_20px,
            contentDescription = "Delete $name",
            tint = scheme.onSurfaceVariant,
            buttonSize = 32.dp,
            iconSize = 16.dp,
            onClick = { draft.removeItem(item) },
        )
        Box(
            modifier = Modifier
                .size(width = 26.dp, height = 34.dp)
                .pointerInput(item) {
                    detectDragGestures(
                        onDragStart = { onDragStart() },
                        onDragEnd = onDragEnd,
                        onDragCancel = onDragEnd,
                        onDrag = { change, amount ->
                            change.consume()
                            onDrag(amount.y)
                        },
                    )
                }
                .semantics {
                    contentDescription = "Reorder $name"
                    customActions = listOf(
                        CustomAccessibilityAction("Move up") { draft.moveItem(item, -1) },
                        CustomAccessibilityAction("Move down") { draft.moveItem(item, 1) },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.drag_indicator_24px),
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
