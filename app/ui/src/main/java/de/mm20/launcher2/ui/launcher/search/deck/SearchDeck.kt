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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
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
import de.mm20.launcher2.ui.launcher.widgets.clock.launchGeminiApp
import de.mm20.launcher2.ui.launcher.widgets.clock.launchGeminiVoiceMode
import de.mm20.launcher2.ui.launcher.widgets.clock.launchGoogleLens
import de.mm20.launcher2.ui.locals.LocalIsUnfolded
import de.mm20.launcher2.ui.modifier.consumeAllScrolling

/** The deck is a sheet that rises from the bottom of the screen: only its top corners are round. */
private val SheetCorner = 20.dp
private val SheetShape = RoundedCornerShape(topStart = SheetCorner, topEnd = SheetCorner)

/** How tall the cover deck is, for the frame before it has been measured. */
internal val SearchDeckRestingHeight = 154.dp

/**
 * The command deck of Search: one sheet of obsidian docked at the bottom of the screen, right on
 * top of the keyboard while it is up and right above the navigation bar while it is not, so
 * everything that is pressed in Search is under the thumbs. Three rows, always visible, that read
 * as one piece of hardware rather than three toolbars:
 * 1. The lens rail (all 8 lenses).
 * 2. The launch keys (AI & web targets) and Jot beside them.
 * 3. The command pill (+ Online / Hidden on cover), last, so the field rests on the keyboard.
 *
 * The results read top to bottom above it, from under the status bar down to the deck.
 *
 * @param focused whether the search field should hold focus.
 * @param onFocused called when the user puts the cursor in the field.
 * @param onHeightChange reports the deck's own height, without the navigation bar or the keyboard
 * under it, so the results can end above it.
 * @param onDismiss called when the deck is swiped down, which leaves Search for Home.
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

    val lenses: @Composable () -> Unit = {
        if (isUnfolded) {
            DeckLensRow(
                scope = scope,
                counts = counts,
                hasQuery = query.isNotEmpty(),
                colors = colors,
                onSelect = onSelectLens,
            )
        } else {
            DeckLensGrid(
                scope = scope,
                counts = counts,
                hasQuery = query.isNotEmpty(),
                colors = colors,
                onSelect = onSelectLens,
            )
        }
    }
    val launchKeys: @Composable () -> Unit = {
        DeckActionStrip(
            query = query,
            saved = saved,
            targets = targets,
            colors = colors,
            labelFor = { if (!isUnfolded) null else if (wideLabels) it.unfoldedLabel else it.shortLabel },
            onDispatch = onDispatch,
            onSaveJot = onSaveJot,
            onUndoJot = { viewModel.undoJotSave() },
            notice = notice,
        )
    }

    // The veil and the sheet are one column, so the veil always ends exactly where the sheet
    // starts. Neither the column nor the veil takes any touch: a tap in the veil reaches the
    // result under it.
    Column(modifier = modifier.fillMaxWidth()) {
        SearchDeckVeil(colors)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // The sheet is solid, so the two notches its round corners would cut out of the
                // veil's edge are filled in behind it.
                .drawBehind { drawRect(colors.deck, size = Size(size.width, SheetCorner.toPx())) }
                .consumeAllScrolling()
                .swipeDownToDismiss(onDismiss)
                .clip(SheetShape)
                .background(colors.deck)
                .sheetTopEdge(colors.headerEdge)
                // The sheet itself runs down behind the navigation bar and the keyboard. Its rows stop
                // above whichever of the two is taller.
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // Measured inside the two paddings above: the results are already kept clear of
                    // the navigation bar and the keyboard, and only need to know the deck's own height.
                    .onSizeChanged { onHeightChange(it.height) }
                    .padding(
                        start = if (isUnfolded) 12.dp else 8.dp,
                        end = if (isUnfolded) 12.dp else 8.dp,
                        top = 8.dp,
                        bottom = 6.dp,
                    ),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                lenses()
                launchKeys()
                val geminiDesc = stringResource(R.string.google_bar_gemini_voice)
                val lensDesc = stringResource(R.string.google_bar_lens)

                if (isUnfolded) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Row(
                            modifier = Modifier
                                .widthIn(max = 760.dp)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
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
                                modifier = Modifier.weight(1f),
                            )
                            if (reply == null) {
                                DeckAssistButton(
                                    icon = R.drawable.ic_gemini_voice_20dp,
                                    contentDescription = geminiDesc,
                                    label = "Live",
                                    signal = true,
                                    colors = colors,
                                    onClick = {
                                        tick()
                                        launchGeminiVoiceMode(context)
                                    },
                                    onLongClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        launchGeminiApp(context)
                                    },
                                )
                                DeckAssistButton(
                                    icon = R.drawable.ic_google_lens_20dp,
                                    contentDescription = lensDesc,
                                    label = "Lens",
                                    signal = false,
                                    colors = colors,
                                    onClick = {
                                        tick()
                                        launchGoogleLens(context)
                                    },
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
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
                            modifier = Modifier.weight(1f),
                        )
                        if (reply == null) {
                            DeckAssistButton(
                                icon = R.drawable.ic_gemini_voice_20dp,
                                contentDescription = geminiDesc,
                                signal = true,
                                colors = colors,
                                onClick = {
                                    tick()
                                    launchGeminiVoiceMode(context)
                                },
                                onLongClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    launchGeminiApp(context)
                                },
                            )
                            DeckAssistButton(
                                icon = R.drawable.ic_google_lens_20dp,
                                contentDescription = lensDesc,
                                signal = false,
                                colors = colors,
                                onClick = {
                                    tick()
                                    launchGoogleLens(context)
                                },
                            )
                        }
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
 * The hairline of light along the sheet's top edge. It follows the round corners and fades out
 * down the sides, so the sheet is finished along the top without being boxed in at the edges of
 * the screen.
 */
private fun Modifier.sheetTopEdge(color: Color): Modifier = drawWithCache {
    val stroke = 0.5.dp.toPx()
    val half = stroke / 2f
    val corner = SheetCorner.toPx()
    val edge = Path().apply {
        addRoundRect(
            RoundRect(
                left = half,
                top = half,
                right = size.width - half,
                // Closed far below the sheet, where it is never drawn.
                bottom = size.height + corner,
                topLeftCornerRadius = CornerRadius(corner),
                topRightCornerRadius = CornerRadius(corner),
            )
        )
    }
    val fade = Brush.verticalGradient(0f to color, 1f to Color.Transparent, startY = 0f, endY = corner * 1.5f)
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
