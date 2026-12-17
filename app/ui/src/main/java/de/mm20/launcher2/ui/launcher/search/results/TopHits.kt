package de.mm20.launcher2.ui.launcher.search.results

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import de.mm20.launcher2.ui.launcher.search.SearchHit
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.search.command.NotificationAlertItem
import de.mm20.launcher2.ui.launcher.search.command.SystemSettingEntry
import de.mm20.launcher2.ui.launcher.search.common.ShowAllButton
import de.mm20.launcher2.ui.launcher.search.common.list.ListItem
import de.mm20.launcher2.ui.launcher.search.jots.JotRow
import de.mm20.launcher2.ui.launcher.search.jots.SaveJotRow

private const val ShowAllId = "show-all"

/**
 * The best few results from every source in one card, best first. The first row is the one Enter
 * runs.
 *
 * @param expandedId the hit whose details are open, if any.
 * @param onInspect set on the unfolded screen: a long press puts the row in the inspector, and a
 * row that would open its details in place puts them there instead.
 */
fun LazyListScope.TopHits(
    hits: List<SearchHit>,
    enterId: String?,
    reverse: Boolean,
    expandedId: String?,
    onExpand: (String?) -> Unit,
    viewModel: SearchVM,
    onInspect: ((SearchHit) -> Unit)? = null,
) {
    if (hits.isEmpty()) return
    CardRows(
        key = "top",
        ids = hits.map { it.id },
        reverse = reverse,
        expandedIndex = hits.indexOfFirst { it.id == expandedId },
    ) { index ->
        val hit = hits[index]
        HitRowFor(
            hit = hit,
            highlight = hit.id == enterId,
            expanded = hit.id == expandedId,
            onExpand = {
                if (onInspect != null) {
                    if (it) onInspect(hit)
                } else {
                    onExpand(if (it) hit.id else null)
                }
            },
            onInspect = onInspect,
            viewModel = viewModel,
        )
    }
}

/** Draws any hit as a row, with the row its own source would draw. */
@Composable
internal fun HitRowFor(
    hit: SearchHit,
    highlight: Boolean,
    expanded: Boolean,
    onExpand: (Boolean) -> Unit,
    viewModel: SearchVM,
    onInspect: ((SearchHit) -> Unit)? = null,
) {
    val context = LocalContext.current
    val inspect: (() -> Unit)? = onInspect?.let { { it(hit) } }
    when (hit) {
        is SearchHit.Item -> ListItem(
            modifier = Modifier.fillMaxWidth(),
            item = hit.searchable,
            highlight = highlight,
            showDetails = expanded,
            onShowDetails = onExpand,
        )

        is SearchHit.Jot -> JotRow(task = hit.task, highlight = highlight, viewModel = viewModel, onLongClick = inspect)

        is SearchHit.Alert -> AlertRow(
            item = hit.item,
            highlight = highlight,
            onClick = { viewModel.openAlert(context, hit.item) },
            onDismiss = { viewModel.dismissNotification(hit.item) },
            onReply = { viewModel.startReply(hit.item) },
            onLongClick = inspect,
        )

        is SearchHit.Setting -> SettingRow(
            entry = hit.entry,
            highlight = highlight,
            onClick = { viewModel.launch(context, hit) },
            onLongClick = inspect,
        )

        is SearchHit.Command -> CommandRow(
            command = hit.command,
            highlight = highlight,
            onClick = { viewModel.launch(context, hit) },
            onLongClick = inspect,
        )

        is SearchHit.SaveJot -> SaveJotRow(
            capture = hit.capture,
            highlight = highlight,
            onSave = { viewModel.saveJot(hit.capture) },
        )
    }
}

/**
 * Alerts as a card of rows.
 *
 * @param key tells two cards of alerts on the same screen apart.
 */
fun LazyListScope.AlertResults(
    alerts: List<NotificationAlertItem>,
    enterId: String?,
    reverse: Boolean,
    viewModel: SearchVM,
    limit: Int = Int.MAX_VALUE,
    onShowAll: () -> Unit = {},
    onInspect: ((SearchHit) -> Unit)? = null,
    key: String = "alert",
) {
    if (alerts.isEmpty()) return
    val shown = alerts.take(limit)
    val ids = shown.map { it.key } + listOfNotNull(ShowAllId.takeIf { alerts.size > shown.size })
    CardRows(key = key, ids = ids, reverse = reverse) { index ->
        val context = LocalContext.current
        val item = shown.getOrNull(index)
        if (item == null) {
            ShowAllButton(onShowAll = onShowAll)
        } else {
            AlertRow(
                item = item,
                highlight = enterId == "alert:${item.key}",
                onClick = { viewModel.openAlert(context, item) },
                onDismiss = { viewModel.dismissNotification(item) },
                onReply = { viewModel.startReply(item) },
                onLongClick = onInspect?.let { { it(SearchHit.Alert(item)) } },
            )
        }
    }
}

/** Android settings and switches as a card of rows. */
fun LazyListScope.SettingResults(
    settings: List<SystemSettingEntry>,
    enterId: String?,
    reverse: Boolean,
    viewModel: SearchVM,
    limit: Int = Int.MAX_VALUE,
    onShowAll: () -> Unit = {},
    onInspect: ((SearchHit) -> Unit)? = null,
) {
    if (settings.isEmpty()) return
    val shown = settings.take(limit)
    val ids = shown.map { it.id } + listOfNotNull(ShowAllId.takeIf { settings.size > shown.size })
    CardRows(key = "setting", ids = ids, reverse = reverse) { index ->
        val context = LocalContext.current
        val entry = shown.getOrNull(index)
        if (entry == null) {
            ShowAllButton(onShowAll = onShowAll)
        } else {
            val hit = SearchHit.Setting(entry)
            SettingRow(
                entry = entry,
                highlight = enterId == hit.id,
                onClick = { viewModel.launch(context, hit) },
                onLongClick = onInspect?.let { { it(hit) } },
            )
        }
    }
}
