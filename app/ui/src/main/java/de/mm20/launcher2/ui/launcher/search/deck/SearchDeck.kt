package de.mm20.launcher2.ui.launcher.search.deck

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.statusBarsPadding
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
 * Slim top Search header: the search field and the single-row all-visible lens strip, docked
 * cleanly under the status bar. Everything fits in ~98dp with zero progressive disclosure so
 * results keep the vast majority of the viewport even when the keyboard is open.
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
    val colors = deckColors()

    val query by viewModel.searchQuery
    val scope by viewModel.scope
    val counts by viewModel.lensCounts
    val replyTarget by viewModel.replyTarget
    val replyText by viewModel.replyText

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
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 5.dp),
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
                }
            } else {
                Column(
                    modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 4.dp),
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
                        )
                    }
                    DeckLensGrid(
                        scope = scope,
                        counts = counts,
                        hasQuery = query.isNotEmpty(),
                        colors = colors,
                        onSelect = onSelectLens,
                    )
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
        }
    }
}

/**
 * Slim bottom action strip docked directly above the keyboard. Appears only when typing, saving a
 * jot, replying, or when there is a real Paste/Recent chip to show — 0dp when idle with nothing to
 * offer so zero-query results get the entire screen.
 */
@Composable
fun SearchBottomBar(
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
    val saved by viewModel.jotSaved
    val customTargets by viewModel.commandDeckDispatchTargets.collectAsState(emptyList())
    val recentQueries by viewModel.recentQueries.collectAsState()
    val replyTarget by viewModel.replyTarget
    val noticeText by viewModel.notice
    val panesInstalled by viewModel.panesInstalled
    val clipboard = rememberClipboardPeek()

    val targets = remember(customTargets, isUnfolded, panesInstalled) {
        DispatchTarget.resolveForDeck(
            customIds = customTargets,
            isUnfolded = isUnfolded,
            panesInstalled = panesInstalled,
        )
    }

    fun tick() = haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)

    val notice = when {
        replyTarget != null -> StripNotice(
            text = stringResource(R.string.search_reply_strip, replyTarget!!.title),
            icon = R.drawable.reply_24px,
            actionLabel = stringResource(android.R.string.cancel),
            onAction = { viewModel.cancelReply() },
        )

        else -> noticeText?.let { StripNotice(text = it, icon = R.drawable.check_circle_20px) }
    }

    val hasActiveContent = query.isNotBlank() || saved != null || notice != null
    val hasIdleContent = clipboard.hasText || recentQueries.isNotEmpty()
    val visible = hasActiveContent || hasIdleContent

    LaunchedEffect(visible) {
        if (!visible) onHeightChange(0)
    }

    AnimatedVisibility(
        visible = visible,
        modifier = modifier.fillMaxWidth(),
        enter = fadeIn(tween(80)) + slideInVertically(tween(90)) { it / 2 },
        exit = fadeOut(tween(65)) + slideOutVertically(tween(75)) { it / 2 },
    ) {
        val wideLabels = LocalConfiguration.current.screenWidthDp >= 900
        val stripHeight = when {
            !hasActiveContent -> 36.dp
            isUnfolded -> 44.dp
            else -> 42.dp
        }
        Column(
            modifier = Modifier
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
                HorizontalDivider(thickness = 0.5.dp, color = colors.divider)
                DeckActionStrip(
                    query = query,
                    saved = saved,
                    targets = targets,
                    height = stripHeight,
                    colors = colors,
                    labelFor = {
                        if (!isUnfolded) null
                        else if (wideLabels) it.unfoldedLabel
                        else it.shortLabel
                    },
                    keepTargetsWhenIdle = false,
                    onDispatch = { target ->
                        tick()
                        viewModel.recordQuery()
                        dispatchQueryToTarget(context, target, query)
                    },
                    onSaveJot = {
                        tick()
                        viewModel.saveQueryAsJot()
                    },
                    onUndoJot = { viewModel.undoJotSave() },
                    onInsert = { viewModel.search(it) },
                    onPaste = { viewModel.search(it) },
                    notice = notice,
                    recent = recentQueries,
                    modifier = Modifier.padding(horizontal = if (isUnfolded) 12.dp else 8.dp, vertical = 5.dp),
                )
            }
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
