package de.mm20.launcher2.ui.launcher.search.inspect

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.SearchHit
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.search.deck.ClipKind
import de.mm20.launcher2.ui.launcher.search.deck.rememberClipboardPeek
import de.mm20.launcher2.ui.launcher.search.files.RecentFilesStrip
import de.mm20.launcher2.ui.launcher.search.files.RecentStripFiles
import de.mm20.launcher2.ui.launcher.search.files.RecentTileUnfolded
import de.mm20.launcher2.ui.launcher.search.jots.JotRow
import de.mm20.launcher2.ui.launcher.search.lens.ResultKind
import de.mm20.launcher2.ui.launcher.search.lens.SearchLens
import de.mm20.launcher2.ui.launcher.search.now.MeetingRow
import de.mm20.launcher2.ui.launcher.search.results.AlertRow

/**
 * The right-hand pane of unfolded Search before anything is typed: what needs attention now, and
 * the quickest ways back to what was being done. A part with nothing to show is left out.
 *
 * So is a part the list beside it is already showing in full: with the Files lens open the list
 * is the recent files, so the pane does not repeat them, and likewise codes under Alerts, the next
 * meeting under Events and jots under Jots.
 *
 * In All with nothing typed the list is itself what needs attention now (codes, the next meeting,
 * jots), so there the pane is the other half: what was just made or copied, and what was
 * searched for.
 *
 * @param activeLens the lens whose browse view fills the list on the left.
 * @param nowIsInList whether the list on the left is showing the Now stack.
 */
@Composable
internal fun NowDashboard(
    viewModel: SearchVM,
    modifier: Modifier = Modifier,
    activeLens: SearchLens = SearchLens.All,
    nowIsInList: Boolean = false,
) {
    val context = LocalContext.current
    val otps = if (nowIsInList || activeLens == SearchLens.Alerts) emptyList() else viewModel.nowOtps
    val nextMeeting by viewModel.nowMeeting
    val meeting = nextMeeting.takeUnless { nowIsInList || activeLens == SearchLens.Events }
    val jots = if (nowIsInList || activeLens == SearchLens.Jots) emptyList() else viewModel.nowJots
    val files = if (activeLens == SearchLens.Files) emptyList() else viewModel.recentMediaFiles
    val queries by viewModel.recentQueries.collectAsState()
    val clipboard = rememberClipboardPeek()

    PaneSurface(scrollKey = Unit, modifier = modifier) {
        PaneHeader(
            overline = stringResource(if (nowIsInList) R.string.search_recent_title else R.string.search_now_title),
            title = remember {
                DateUtils.formatDateTime(
                    context,
                    System.currentTimeMillis(),
                    DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR,
                )
            },
            titleLines = 1,
        )

        if (otps.isNotEmpty()) {
            PaneSection(title = stringResource(R.string.search_now_codes)) {
                PaneTile {
                    otps.forEach { item ->
                        AlertRow(
                            item = item,
                            highlight = false,
                            onClick = { viewModel.openAlert(context, item) },
                            onDismiss = { viewModel.dismissNotification(item) },
                        )
                    }
                }
            }
        }

        meeting?.let { next ->
            PaneSection(title = stringResource(R.string.search_now_next_meeting)) {
                PaneTile {
                    MeetingRow(
                        meeting = next,
                        onOpen = { viewModel.launch(context, SearchHit.Item(next.event, ResultKind.Event)) },
                        onJoin = { viewModel.joinMeeting(context, next) },
                    )
                }
            }
        }

        if (jots.isNotEmpty()) {
            PaneSection(title = stringResource(R.string.search_now_jots)) {
                PaneTile {
                    jots.forEach { task -> JotRow(task = task, highlight = false, viewModel = viewModel) }
                }
            }
        }

        if (files.isNotEmpty()) {
            PaneSection(title = stringResource(R.string.search_recent_strip_title)) {
                RecentFilesStrip(files = files.take(RecentStripFiles), tile = RecentTileUnfolded)
            }
        }

        clipboard.kind?.let { kind ->
            PaneSection(title = stringResource(R.string.search_now_clipboard)) {
                PaneTile {
                    PaneFact(
                        icon = R.drawable.content_paste_24px,
                        text = stringResource(
                            when (kind) {
                                ClipKind.Link -> R.string.search_clipboard_link
                                ClipKind.Phone -> R.string.search_clipboard_phone
                                ClipKind.Email -> R.string.search_clipboard_email
                                ClipKind.Address -> R.string.search_clipboard_address
                                ClipKind.Text -> R.string.search_clipboard_text
                            }
                        ),
                        // Nothing has been read yet, and nothing is until this is tapped.
                        label = stringResource(R.string.search_clipboard_hint),
                        onClick = { clipboard.read()?.let { viewModel.search(it) } },
                    )
                }
            }
        }

        if (queries.isNotEmpty()) {
            PaneSection(
                title = stringResource(R.string.search_now_recent_queries),
                action = {
                    Text(
                        text = stringResource(R.string.search_now_clear),
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button) { viewModel.clearRecentQueries() }
                            .padding(horizontal = 12.dp, vertical = 14.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = LocalPaneColors.current.contentMuted,
                    )
                },
            ) {
                PaneActions {
                    queries.forEach { query -> QueryChip(query = query, onClick = { viewModel.search(query) }) }
                }
            }
        }

        val nothing = otps.isEmpty() && meeting == null && jots.isEmpty() && files.isEmpty() &&
                clipboard.kind == null && queries.isEmpty()
        if (nothing) {
            PaneHint(stringResource(if (nowIsInList) R.string.search_recent_empty else R.string.search_now_empty))
        }
    }
}

@Composable
private fun QueryChip(query: String, onClick: () -> Unit) {
    val colors = LocalPaneColors.current
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .height(44.dp)
            .clip(shape)
            .background(colors.tile)
            .border(BorderStroke(0.5.dp, colors.tileBorder), shape)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(R.string.search_recent_again, query),
                onClick = onClick,
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.history_24px),
            contentDescription = null,
            modifier = Modifier.size(17.dp),
            tint = colors.contentMuted,
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = query,
            modifier = Modifier.widthIn(max = 220.dp),
            style = MaterialTheme.typography.labelLarge,
            color = colors.content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
