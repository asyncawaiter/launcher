package de.mm20.launcher2.ui.launcher.search.results

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import de.mm20.launcher2.files.FileNames
import de.mm20.launcher2.search.File
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.SearchHit
import de.mm20.launcher2.ui.launcher.search.SearchVM
import de.mm20.launcher2.ui.launcher.search.deck.DeckEyebrowStyle
import de.mm20.launcher2.ui.launcher.search.deck.deckColors
import de.mm20.launcher2.ui.launcher.search.lens.ResultKind
import de.mm20.launcher2.ui.launcher.search.lens.SearchLens
import de.mm20.launcher2.ui.launcher.search.lens.iconRes
import de.mm20.launcher2.ui.modifier.consumeHorizontalScrolling
import de.mm20.launcher2.ui.launcher.search.lens.labelRes
import de.mm20.launcher2.ui.launcher.search.rank.FileRow
import de.mm20.launcher2.ui.launcher.search.rank.MoreChip
import java.time.LocalDate
import java.time.ZoneId

private val MoreChipHeight = 30.dp
private val MoreChipShape = RoundedCornerShape(MoreChipHeight / 2)

private val MoreChipStyle = TextStyle(
    fontSize = 12.5.sp,
    lineHeight = 16.sp,
    fontWeight = FontWeight.Medium,
)

/**
 * Everything All found and did not list, as one quiet line: "More · 12 files · 3 web". Each count
 * is a chip that switches to the lens that holds those results.
 *
 * It stands in for the cards those results would otherwise have filled the screen with: once the
 * query has its answer, a guess is worth a count, not a card.
 */
fun LazyListScope.MoreChips(
    chips: List<MoreChip>,
    reverse: Boolean,
    onSelect: (SearchLens) -> Unit,
) {
    if (chips.isEmpty()) return
    item(key = "more-chips", contentType = "more-chips") {
        val colors = deckColors()
        Row(
            modifier = Modifier
                .animateItem()
                .fillMaxWidth()
                .consumeHorizontalScrolling()
                .horizontalScroll(rememberScrollState())
                .padding(
                    start = 12.dp,
                    end = 12.dp,
                    top = if (reverse) 8.dp else 2.dp,
                    bottom = if (reverse) 2.dp else 8.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.search_more_label).uppercase(),
                style = DeckEyebrowStyle,
                color = colors.contentFaint,
                maxLines = 1,
            )
            Spacer(Modifier.width(2.dp))
            for (chip in chips) {
                val lens = stringResource(chip.lens.labelRes)
                val description = stringResource(R.string.search_more_chip_description, chip.count, lens)
                Row(
                    modifier = Modifier
                        .height(MoreChipHeight)
                        .clip(MoreChipShape)
                        .background(colors.tile)
                        .border(BorderStroke(0.5.dp, colors.tileBorder), MoreChipShape)
                        .clickable(role = Role.Button) { onSelect(chip.lens) }
                        .padding(start = 9.dp, end = 12.dp)
                        .semantics { contentDescription = description },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter = painterResource(chip.lens.iconRes),
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = colors.contentMuted,
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.search_more_chip, chip.count, lens.lowercase()),
                        style = MoreChipStyle,
                        color = colors.contentMuted,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/**
 * The Files lens for a query: one card of compact rows, where a burst of files a program named,
 * from one folder and one day, is a single row until it is opened. Forty screenshots from
 * Tuesday are then one line of the list, not forty.
 *
 * @param openBursts the keys of the bursts whose files are listed.
 * @param expandedId the file whose details are open, if any.
 */
fun LazyListScope.FileRowResults(
    rows: List<FileRow<File>>,
    enterId: String?,
    reverse: Boolean,
    openBursts: Set<String>,
    onToggleBurst: (String) -> Unit,
    expandedId: String?,
    onExpand: (String?) -> Unit,
    viewModel: SearchVM,
    onInspect: ((SearchHit) -> Unit)? = null,
) {
    if (rows.isEmpty()) return
    // The card as it is drawn: every row, and under an opened burst the files it holds.
    val lines = ArrayList<FileLine>(rows.size)
    for (row in rows) {
        when (row) {
            is FileRow.Single -> lines += FileLine.Hit(SearchHit.Item(row.file, ResultKind.File))
            is FileRow.Burst -> {
                val open = row.key in openBursts
                val files = if (open) {
                    row.files.map { FileLine.Hit(SearchHit.Item(it, ResultKind.File), inBurst = true) }
                } else {
                    emptyList()
                }
                // The burst's own row is always above its files. Laid out from the bottom up,
                // that is after them, with the first file nearest to it.
                if (reverse) {
                    lines += files.asReversed()
                    lines += FileLine.Group(row, open)
                } else {
                    lines += FileLine.Group(row, open)
                    lines += files
                }
            }
        }
    }
    CardRows(
        key = "file-rows",
        ids = lines.map { it.id },
        reverse = reverse,
        expandedIndex = lines.indexOfFirst { it is FileLine.Hit && it.hit.id == expandedId },
    ) { index ->
        when (val line = lines[index]) {
            is FileLine.Group -> BurstRow(burst = line.burst, open = line.open, onToggle = { onToggleBurst(line.burst.key) })
            is FileLine.Hit -> HitRowFor(
                hit = line.hit,
                highlight = line.hit.id == enterId,
                expanded = line.hit.id == expandedId,
                onExpand = {
                    if (onInspect != null) {
                        if (it) onInspect(line.hit)
                    } else {
                        onExpand(if (it) line.hit.id else null)
                    }
                },
                onInspect = onInspect,
                viewModel = viewModel,
            )
        }
    }
}

private sealed interface FileLine {
    val id: String

    /** @param inBurst listed under an opened burst, so it needs an id of its own there. */
    class Hit(val hit: SearchHit.Item, inBurst: Boolean = false) : FileLine {
        override val id: String = if (inBurst) "in-burst:${hit.id}" else hit.id
    }

    class Group(val burst: FileRow.Burst<File>, val open: Boolean) : FileLine {
        override val id: String get() = burst.key
    }
}

/** One burst: how many files, where they are from and the day, and a chevron that opens it. */
@Composable
private fun BurstRow(burst: FileRow.Burst<File>, open: Boolean, onToggle: () -> Unit) {
    val context = LocalContext.current
    val colors = deckColors()
    val first = burst.files.first()
    val source = remember(burst.key) { FileNames.sourceLabel(first.path) }
    val day = remember(burst.key) {
        val start = LocalDate.ofEpochDay(burst.day).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        shortDay(context, start)
    }
    val state = stringResource(if (open) R.string.search_burst_collapse else R.string.search_burst_expand)
    val picture = first.path?.takeIf { first.mimeType.startsWith("image/") || first.mimeType.startsWith("video/") }
    HitRow(
        title = pluralStringResource(R.plurals.search_burst_title, burst.files.size, burst.files.size),
        overline = source,
        subtitle = day,
        highlight = false,
        showMatch = false,
        onClick = onToggle,
        modifier = Modifier.semantics { stateDescription = state },
        leading = {
            if (picture != null) {
                AsyncImage(
                    model = java.io.File(picture),
                    contentDescription = null,
                    modifier = Modifier
                        .size(HitIconSize)
                        .clip(HitIconShape)
                        .background(colors.tile),
                    contentScale = ContentScale.Crop,
                )
            } else {
                RowIcon(R.drawable.folder_24px)
            }
        },
        trailing = {
            Icon(
                painter = painterResource(
                    if (open) R.drawable.keyboard_arrow_up_24px else R.drawable.keyboard_arrow_down_24px
                ),
                contentDescription = null,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(20.dp),
                tint = colors.contentMuted,
            )
        },
    )
}
