package de.mm20.launcher2.ui.launcher.search.deck

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.search.command.DispatchTarget
import de.mm20.launcher2.ui.launcher.search.command.dispatchQueryToTarget
import de.mm20.launcher2.ui.launcher.search.lens.SearchLens
import de.mm20.launcher2.ui.launcher.search.lens.hintRes
import de.mm20.launcher2.ui.launcher.search.lens.iconRes
import de.mm20.launcher2.ui.locals.LocalIsUnfolded
import de.mm20.launcher2.ui.modifier.consumeAllScrolling

/**
 * Everything docked at the bottom of Search: the search field, the lenses, the Online and Hidden
 * toggles and the strip of things to do with the query. It stays on screen whether or not the
 * keyboard is up, so the lenses can be browsed with one hand.
 *
 * Top to bottom, the field always comes first, right under the results. On the cover screen the
 * action strip and a 2×4 lens grid follow; unfolded, a single row of lenses and toggles, then the
 * strip.
 *
 * @param focused whether the search field should hold focus.
 * @param onFocused called when the user puts the cursor in the field.
 * @param onHeightChange reports the deck's height without the keyboard and navigation bar, so the
 * results can make room for it.
 * @param onDismiss called when the deck is swiped down, which leaves Search for Home.
 */
@Composable
fun SearchDeck(
    focused: Boolean,
    onFocused: () -> Unit,
    onHeightChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit = {},
) {
    val viewModel: SearchVM = viewModel()
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val isUnfolded = LocalIsUnfolded.current
    val colors = deckColors()

    val query by viewModel.searchQuery
    val scope by viewModel.scope
    val counts by viewModel.lensCounts
    val saved by viewModel.jotSaved
    val customTargets by viewModel.commandDeckDispatchTargets.collectAsState(emptyList())
    val recentQueries by viewModel.recentQueries.collectAsState()
    val replyTarget by viewModel.replyTarget
    val replyText by viewModel.replyText
    val noticeText by viewModel.notice

    val panesInstalled by viewModel.panesInstalled
    val targets = remember(customTargets, isUnfolded, panesInstalled) {
        DispatchTarget.resolveForDeck(
            customIds = customTargets,
            isUnfolded = isUnfolded,
            panesInstalled = panesInstalled,
        )
    }

    fun tick() = haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)

    val onSelectLens: (SearchLens) -> Unit = {
        tick()
        viewModel.selectLens(it)
    }
    val onToggleOnline = {
        tick()
        viewModel.toggleOnline()
    }
    val onToggleHidden = {
        tick()
        viewModel.toggleHidden()
    }
    val onDispatch: (DispatchTarget) -> Unit = {
        tick()
        viewModel.recordQuery()
        dispatchQueryToTarget(context, it, query)
    }
    val onSaveJot = {
        tick()
        viewModel.saveQueryAsJot()
    }

    val reply = replyTarget?.let { target ->
        ReplyField(
            title = target.title,
            text = replyText,
            onTextChange = { viewModel.replyText.value = it },
            onSend = {
                tick()
                viewModel.sendReply(context)
            },
            onCancel = { viewModel.cancelReply() },
        )
    }
    // Starting a reply puts the cursor in the field, wherever the reply button was.
    LaunchedEffect(replyTarget?.key) {
        if (replyTarget != null) onFocused()
    }
    val notice = when {
        reply != null -> StripNotice(
            text = stringResource(R.string.search_reply_strip, reply.title),
            icon = R.drawable.reply_24px,
            actionLabel = stringResource(android.R.string.cancel),
            onAction = reply.onCancel,
        )

        else -> noticeText?.let { StripNotice(text = it, icon = R.drawable.check_circle_20px) }
    }
    val onGo = {
        if (reply != null) reply.onSend() else viewModel.launchEnterTarget(context)
        Unit
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .consumeAllScrolling()
            .swipeDownToDismiss(onDismiss)
            .background(colors.background)
            .navigationBarsPadding()
            .imePadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { onHeightChange(it.height) },
        ) {
            HorizontalDivider(thickness = 1.dp, color = colors.divider)

            if (isUnfolded) {
                // Full names fit on the widest screens; below that the short ones avoid scrolling.
                val wideLabels = LocalConfiguration.current.screenWidthDp >= 900
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        DeckSearchInput(
                            query = query,
                            onQueryChange = { viewModel.search(it) },
                            hint = stringResource(scope.lens.hintRes),
                            leadingIcon = scope.lens.iconRes,
                            focused = focused,
                            onFocused = onFocused,
                            onGo = onGo,
                            colors = colors,
                            reply = reply,
                            modifier = Modifier
                                .widthIn(max = 720.dp)
                                .fillMaxWidth(),
                        )
                    }
                    DeckLensRow(
                        scope = scope,
                        counts = counts,
                        hasQuery = query.isNotEmpty(),
                        colors = colors,
                        onSelect = onSelectLens,
                        onToggleOnline = onToggleOnline,
                        onToggleHidden = onToggleHidden,
                    )
                    DeckActionStrip(
                        query = query,
                        saved = saved,
                        targets = targets,
                        height = 52.dp,
                        colors = colors,
                        labelFor = { if (wideLabels) it.unfoldedLabel else it.shortLabel },
                        keepTargetsWhenIdle = true,
                        onDispatch = onDispatch,
                        onSaveJot = onSaveJot,
                        onUndoJot = { viewModel.undoJotSave() },
                        onInsert = { viewModel.search(it) },
                        onPaste = { viewModel.search(it) },
                        notice = notice,
                        recent = recentQueries,
                    )
                }
            } else {
                Column(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DeckSearchInput(
                        query = query,
                        onQueryChange = { viewModel.search(it) },
                        hint = stringResource(scope.lens.hintRes),
                        leadingIcon = scope.lens.iconRes,
                        focused = focused,
                        onFocused = onFocused,
                        onGo = onGo,
                        colors = colors,
                        reply = reply,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        DeckIconToggle(
                            icon = R.drawable.public_20px,
                            checked = scope.online,
                            label = stringResource(R.string.search_deck_online),
                            stateDescription = stringResource(
                                if (scope.online) R.string.search_deck_online_on else R.string.search_deck_online_off
                            ),
                            colors = colors,
                            onToggle = onToggleOnline,
                        )
                        DeckIconToggle(
                            icon = if (scope.hidden) R.drawable.visibility_20px else R.drawable.visibility_off_20px,
                            checked = scope.hidden,
                            label = stringResource(R.string.search_deck_hidden),
                            stateDescription = stringResource(
                                if (scope.hidden) R.string.search_deck_hidden_on else R.string.search_deck_hidden_off
                            ),
                            colors = colors,
                            onToggle = onToggleHidden,
                        )
                    }
                    DeckActionStrip(
                        query = query,
                        saved = saved,
                        targets = targets,
                        height = 48.dp,
                        colors = colors,
                        labelFor = { null },
                        keepTargetsWhenIdle = false,
                        onDispatch = onDispatch,
                        onSaveJot = onSaveJot,
                        onUndoJot = { viewModel.undoJotSave() },
                        onInsert = { viewModel.search(it) },
                        onPaste = { viewModel.search(it) },
                        notice = notice,
                        recent = recentQueries,
                    )
                    DeckLensGrid(
                        scope = scope,
                        counts = counts,
                        hasQuery = query.isNotEmpty(),
                        colors = colors,
                        onSelect = onSelectLens,
                    )
                }
            }
        }
    }
}

/**
 * Leaves Search when the deck is dragged down by [DismissDistance], or flicked down. Only vertical
 * drags are claimed, so the action strip still scrolls sideways and the cursor still drags along
 * the field.
 */
@Composable
private fun Modifier.swipeDownToDismiss(onDismiss: () -> Unit): Modifier {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val dismiss by rememberUpdatedState(onDismiss)
    val distancePx = with(density) { DismissDistance.toPx() }
    val flickDistancePx = with(density) { FlickDistance.toPx() }
    val flickVelocityPx = with(density) { FlickVelocity.toPx() }

    var pulled by remember { mutableFloatStateOf(0f) }
    var dismissed by remember { mutableStateOf(false) }

    fun leave() {
        if (dismissed) return
        dismissed = true
        haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        dismiss()
    }

    return draggable(
        orientation = Orientation.Vertical,
        state = rememberDraggableState { delta ->
            // Dragging back up takes the pull back, so a hesitant swipe does not dismiss.
            pulled = (pulled + delta).coerceAtLeast(0f)
            if (pulled >= distancePx) leave()
        },
        onDragStarted = {
            pulled = 0f
            dismissed = false
        },
        onDragStopped = { velocity ->
            if (pulled >= flickDistancePx && velocity >= flickVelocityPx) leave()
            pulled = 0f
        },
    )
}

private val DismissDistance = 56.dp
private val FlickDistance = 20.dp
private val FlickVelocity = 220.dp
