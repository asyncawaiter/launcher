package de.mm20.launcher2.ui.launcher.search.deck

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.search.command.DispatchTarget
import de.mm20.launcher2.ui.launcher.search.command.dispatchQueryToTarget
import de.mm20.launcher2.ui.launcher.search.lens.SearchLens
import de.mm20.launcher2.ui.launcher.search.lens.hintRes
import de.mm20.launcher2.ui.launcher.widgets.clock.launchGoogleLens
import de.mm20.launcher2.ui.launcher.widgets.clock.launchGoogleSongSearch
import de.mm20.launcher2.ui.launcher.widgets.clock.launchShazam
import de.mm20.launcher2.ui.locals.LocalIsUnfolded
import de.mm20.launcher2.ui.modifier.consumeAllScrolling

/** The deck is a sheet that rises from the bottom of the screen: only its top corners are round. */
private val SheetCorner = 20.dp
private val SheetShape = RoundedCornerShape(topStart = SheetCorner, topEnd = SheetCorner)

private val CoverSlabCorner = 22.dp
private val CoverSlabShape = RoundedCornerShape(CoverSlabCorner)
private val UnfoldedSlabCorner = 26.dp
private val UnfoldedSlabShape = RoundedCornerShape(UnfoldedSlabCorner)

/** How tall the cover deck is, for the frame before it has been measured (4 + 40 + 46 + 42 + 6). */
internal val SearchDeckRestingHeight = 138.dp

/**
 * The B+ Composer command deck of Search: one obsidian sheet docked at the bottom of the screen,
 * riding directly above the keyboard when up or the navigation bar when down.
 *
 * Three visual languages replace ten bordered grey boxes:
 * 1. Plain typographic lens words (`Apps · People · Events · Files · Jots · Alerts · System`) that
 *    filter results above with sky superscript counts and a solid light active pill.
 * 2. One unified composer slab holding the search input (with a tappable sky inline active-lens
 *    pill, Song Search / long-press Shazam, and Google Lens inside the field).
 * 3. Bare colored brand logos (`Gemini · Claude · Maps · YouTube · Play · Google`) on the slab's
 *    darker base tray — stacked beneath the input on Cover (`138dp`), side-by-side on Unfolded
 *    (`104dp`).
 */
@Composable
fun SearchBottomDeck(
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

    val lensDesc = stringResource(R.string.google_bar_lens)
    val songDesc = stringResource(R.string.google_bar_song_search)

    Column(modifier = modifier.fillMaxWidth()) {
        SearchDeckVeil(colors)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind { drawRect(colors.deck, size = Size(size.width, SheetCorner.toPx())) }
                .consumeAllScrolling()
                .swipeDownToDismiss(onDismiss)
                .clip(SheetShape)
                .background(colors.deck)
                .topEdgeHairline(colors.headerEdge, SheetCorner)
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onSizeChanged { onHeightChange(it.height) }
                    .padding(
                        start = if (isUnfolded) 12.dp else 8.dp,
                        end = if (isUnfolded) 12.dp else 8.dp,
                        top = 4.dp,
                        bottom = 6.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(if (isUnfolded) 2.dp else 0.dp),
            ) {
                DeckLensBar(
                    scope = scope,
                    counts = counts,
                    hasQuery = query.isNotEmpty(),
                    isUnfolded = isUnfolded,
                    colors = colors,
                    onSelect = onSelectLens,
                )

                if (isUnfolded) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Row(
                            modifier = Modifier
                                .widthIn(max = 820.dp)
                                .fillMaxWidth()
                                .height(UnfoldedSlabHeight)
                                .clip(UnfoldedSlabShape)
                                .topEdgeHairline(colors.composerTopRim, UnfoldedSlabCorner),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DeckSearchInput(
                                query = query,
                                onQueryChange = { viewModel.search(it) },
                                hint = stringResource(scope.lens.hintRes),
                                activeLens = scope.lens,
                                onClearLens = { if (scope.lens != SearchLens.All) onSelectLens(scope.lens) },
                                focused = focused,
                                onFocused = onFocused,
                                onGo = onGo,
                                colors = colors,
                                height = UnfoldedSlabHeight,
                                reply = reply,
                                modifier = Modifier.weight(1f),
                                trailing = {
                                    DeckFieldAssistButton(
                                        icon = R.drawable.music_note_24px,
                                        contentDescription = songDesc,
                                        label = "Song",
                                        colors = colors,
                                        onClick = {
                                            tick()
                                            launchGoogleSongSearch(context)
                                        },
                                        onLongClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            launchShazam(context)
                                        },
                                    )
                                    DeckFieldAssistButton(
                                        icon = R.drawable.ic_google_lens_20dp,
                                        contentDescription = lensDesc,
                                        label = "Lens",
                                        colors = colors,
                                        onClick = {
                                            tick()
                                            launchGoogleLens(context)
                                        },
                                    )
                                },
                            )
                            Spacer(
                                Modifier
                                    .width(0.5.dp)
                                    .fillMaxHeight()
                                    .background(colors.hairline),
                            )
                            DeckComposerTray(
                                saved = saved,
                                targets = targets,
                                colors = colors,
                                isUnfolded = true,
                                onDispatch = onDispatch,
                                onUndoJot = { viewModel.undoJotSave() },
                                notice = notice,
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CoverSlabShape)
                            .topEdgeHairline(colors.composerTopRim, CoverSlabCorner),
                    ) {
                        DeckSearchInput(
                            query = query,
                            onQueryChange = { viewModel.search(it) },
                            hint = stringResource(scope.lens.hintRes),
                            activeLens = scope.lens,
                            onClearLens = { if (scope.lens != SearchLens.All) onSelectLens(scope.lens) },
                            focused = focused,
                            onFocused = onFocused,
                            onGo = onGo,
                            colors = colors,
                            height = CoverFieldHeight,
                            reply = reply,
                            modifier = Modifier.fillMaxWidth(),
                            trailing = {
                                DeckFieldAssistButton(
                                    icon = R.drawable.music_note_24px,
                                    contentDescription = songDesc,
                                    colors = colors,
                                    onClick = {
                                        tick()
                                        launchGoogleSongSearch(context)
                                    },
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        launchShazam(context)
                                    },
                                )
                                DeckFieldAssistButton(
                                    icon = R.drawable.ic_google_lens_20dp,
                                    contentDescription = lensDesc,
                                    colors = colors,
                                    onClick = {
                                        tick()
                                        launchGoogleLens(context)
                                    },
                                )
                            },
                        )
                        DeckComposerTray(
                            saved = saved,
                            targets = targets,
                            colors = colors,
                            isUnfolded = false,
                            onDispatch = onDispatch,
                            onUndoJot = { viewModel.undoJotSave() },
                            notice = notice,
                        )
                    }
                }
            }
        }
    }
}

/**
 * The deck's side of the 8dp the nearest card stands clear of it: the deck's own colour, melting
 * away upward. Results slide out of sight under a soft edge instead of being cut off by the sheet,
 * the way [SearchStatusBarVeil] finishes the top of the page.
 */
@Composable
private fun SearchDeckVeil(colors: DeckColors) {
    Spacer(
        Modifier
            .fillMaxWidth()
            .height(DeckVeilHeight)
            .background(Brush.verticalGradient(listOf(colors.deck.copy(alpha = 0f), colors.deck)))
    )
}

/** As tall as the gap above the deck, so a card at rest is never under it. */
private val DeckVeilHeight = 8.dp

/**
 * Keeps the status bar readable now that nothing of Search is docked under it: the deck's own
 * obsidian behind the clock and the icons, melting away over the 8dp the first card stands clear
 * of it, so results scroll out from under a clean edge instead of through the clock.
 */
@Composable
fun SearchStatusBarVeil(modifier: Modifier = Modifier) {
    val colors = deckColors()
    Column(modifier = modifier.fillMaxWidth()) {
        Spacer(
            Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(colors.background)
        )
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(Brush.verticalGradient(listOf(colors.background, colors.background.copy(alpha = 0f))))
        )
    }
}

/**
 * A hairline of light along a rounded container's top edge that follows the top corners and fades
 * out down the sides, finishing the silhouette without boxing it in.
 */
private fun Modifier.topEdgeHairline(color: Color, cornerRadius: Dp): Modifier = drawWithCache {
    val stroke = 0.5.dp.toPx()
    val half = stroke / 2f
    val corner = cornerRadius.toPx()
    val edge = Path().apply {
        addRoundRect(
            RoundRect(
                left = half,
                top = half,
                right = size.width - half,
                bottom = size.height + corner,
                topLeftCornerRadius = CornerRadius(corner),
                topRightCornerRadius = CornerRadius(corner),
            )
        )
    }
    val fade = Brush.verticalGradient(0f to color, 1f to Color.Transparent, startY = 0f, endY = corner * 1.4f)
    onDrawWithContent {
        drawContent()
        drawPath(edge, fade, style = Stroke(stroke))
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
