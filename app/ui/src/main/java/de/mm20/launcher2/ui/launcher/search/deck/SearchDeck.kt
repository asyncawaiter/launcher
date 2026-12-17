package de.mm20.launcher2.ui.launcher.search.deck

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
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
 * The unified top header of Search, docked under the status bar. Three rows, always visible, that
 * read as one cockpit rather than three toolbars: nothing is ruled off from anything else, and the
 * only line is the hairline that finishes the header's bottom edge.
 * 1. The command pill (+ Online / Hidden on cover).
 * 2. The lens strip (all 8 lenses).
 * 3. The launch dock (AI & web targets in a recessed tray) and Jot beside it.
 *
 * Keeping filters and launch triggers together at the top leaves 0dp at the bottom above the
 * keyboard so nothing ever covers the results.
 *
 * @param focused whether the search field should hold focus.
 * @param onFocused called when the user puts the cursor in the field.
 * @param onHeightChange reports the header's height without the status bar, so the results can
 * start below it.
 * @param onDismiss called when the header is swiped down, which leaves Search for Home.
 */
@Composable
fun SearchTopHeader(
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
    val wideLabels = LocalConfiguration.current.screenWidthDp >= 900
    val colors = deckColors()

    val query by viewModel.searchQuery
    val scope by viewModel.scope
    val counts by viewModel.lensCounts
    val saved by viewModel.jotSaved
    val customTargets by viewModel.commandDeckDispatchTargets.collectAsState(emptyList())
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
    LaunchedEffect(replyTarget?.key) {
        if (replyTarget != null) onFocused()
    }
    val onGo = {
        if (reply != null) reply.onSend() else viewModel.launchEnterTarget(context)
        Unit
    }

    val replying = replyTarget
    val notice = when {
        replying != null -> StripNotice(
            text = stringResource(R.string.search_reply_strip, replying.title),
            icon = R.drawable.reply_24px,
            actionLabel = stringResource(android.R.string.cancel),
            onAction = { viewModel.cancelReply() },
        )

        else -> noticeText?.let { StripNotice(text = it, icon = R.drawable.check_circle_20px) }
    }

    val onDispatch: (DispatchTarget) -> Unit = { target ->
        tick()
        if (query.isNotBlank()) viewModel.recordQuery()
        dispatchQueryToTarget(context, target, query)
    }
    val onSaveJot = {
        tick()
        if (query.isNotBlank()) {
            viewModel.saveQueryAsJot()
        } else {
            viewModel.selectLens(SearchLens.Jots)
            onFocused()
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .consumeAllScrolling()
            .swipeDownToDismiss(onDismiss)
            .background(colors.background)
            .statusBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { onHeightChange(it.height) },
        ) {
            if (isUnfolded) {
                Column(
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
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
                        colors = colors,
                        labelFor = { if (wideLabels) it.unfoldedLabel else it.shortLabel },
                        onDispatch = onDispatch,
                        onSaveJot = onSaveJot,
                        onUndoJot = { viewModel.undoJotSave() },
                        notice = notice,
                    )
                }
            } else {
                Column(
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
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
                            // Online is a live connection and takes the signal colour. Hidden is
                            // only a filter, and is plain white when it is on.
                            tone = colors.content,
                        )
                    }
                    DeckLensGrid(
                        scope = scope,
                        counts = counts,
                        hasQuery = query.isNotEmpty(),
                        colors = colors,
                        onSelect = onSelectLens,
                    )
                    DeckActionStrip(
                        query = query,
                        saved = saved,
                        targets = targets,
                        colors = colors,
                        labelFor = { null },
                        onDispatch = onDispatch,
                        onSaveJot = onSaveJot,
                        onUndoJot = { viewModel.undoJotSave() },
                        notice = notice,
                    )
                }
            }
            Spacer(
                Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(colors.headerEdge)
            )
        }
    }
}

/**
 * Leaves Search when dragged down by [DismissDistance], or flicked down. Only vertical drags are
 * claimed, so horizontal strips and cursor drags keep working.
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
