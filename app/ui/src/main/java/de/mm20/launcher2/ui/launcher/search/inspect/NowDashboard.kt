package de.mm20.launcher2.ui.launcher.search.inspect

import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.SearchHit
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.search.deck.ClipKind
import de.mm20.launcher2.ui.launcher.search.deck.rememberClipboardPeek
import de.mm20.launcher2.ui.launcher.search.files.RecentFilesStrip
import de.mm20.launcher2.ui.launcher.search.files.RecentTileUnfolded
import de.mm20.launcher2.ui.launcher.search.files.partitionRecentMedia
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
    val files = if (activeLens == SearchLens.Files) emptyList() else viewModel.recentMediaFiles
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

        if (files.isNotEmpty()) {
            val buckets = remember(files.toList()) { partitionRecentMedia(files) }
            if (buckets.screenshots.isNotEmpty()) {
                PaneSection(title = stringResource(R.string.search_recent_screenshots)) {
                    RecentFilesStrip(files = buckets.screenshots, tile = RecentTileUnfolded)
                }
            }
            if (buckets.images.isNotEmpty()) {
                PaneSection(title = stringResource(R.string.search_recent_images)) {
                    RecentFilesStrip(files = buckets.images, tile = RecentTileUnfolded)
                }
            }
            if (buckets.files.isNotEmpty()) {
                PaneSection(title = stringResource(R.string.search_recent_files)) {
                    RecentFilesStrip(files = buckets.files, tile = RecentTileUnfolded)
                }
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

        val nothing = otps.isEmpty() && meeting == null && files.isEmpty() &&
                clipboard.kind == null
        if (nothing) {
            PaneHint(stringResource(if (nowIsInList) R.string.search_recent_empty else R.string.search_now_empty))
        }
    }
}
