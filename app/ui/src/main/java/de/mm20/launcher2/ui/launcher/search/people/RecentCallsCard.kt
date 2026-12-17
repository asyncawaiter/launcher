package de.mm20.launcher2.ui.launcher.search.people

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import de.mm20.launcher2.ktx.getApplicationIconOrNull
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.deck.DeckEyebrowStyle
import de.mm20.launcher2.ui.launcher.search.deck.deckColors
import de.mm20.launcher2.ui.launcher.search.deck.SearchGlassCard
import de.mm20.launcher2.ui.launcher.jot.JotTimeParser
import de.mm20.launcher2.ui.launcher.search.command.copyToClipboard

/**
 * Who called or was called lately, each with Call, WhatsApp and Copy. Tapping a row dials it.
 *
 * @param limit rows shown. The call log is a reminder of who to ring back, not a list to scroll.
 */
fun LazyListScope.RecentCallsCard(
    calls: List<RecentCall>,
    limit: Int = 12,
) {
    if (calls.isEmpty()) return
    item(key = "recent-calls-card", contentType = "recent-calls-card") {
        val context = LocalContext.current
        val whatsAppIcon = remember { context.packageManager.getApplicationIconOrNull("com.whatsapp") }
        val now = remember(calls) { System.currentTimeMillis() }
        SearchGlassCard(
            // Flush with every other card of the list, and the same 8dp from the next one.
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.search_section_recent_calls).uppercase(),
                    style = DeckEyebrowStyle,
                    color = deckColors().contentFaint,
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 4.dp),
                    maxLines = 1,
                )
                calls.take(limit).forEachIndexed { index, call ->
                    if (index > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { call.call(context) }
                            .heightIn(min = 56.dp)
                            .padding(start = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val missed = call.type == RecentCall.Type.Missed
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (missed) MaterialTheme.colorScheme.errorContainer
                                    else MaterialTheme.colorScheme.secondaryContainer
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.call_20px),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = if (missed) MaterialTheme.colorScheme.onErrorContainer
                                else MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = call.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = listOfNotNull(
                                    stringResource(
                                        when (call.type) {
                                            RecentCall.Type.Incoming -> R.string.search_call_incoming
                                            RecentCall.Type.Outgoing -> R.string.search_call_outgoing
                                            RecentCall.Type.Missed -> R.string.search_call_missed
                                        }
                                    ),
                                    JotTimeParser.formatAge(call.timestamp, now),
                                    call.number.takeIf { call.name != null },
                                    "×${call.calls}".takeIf { call.calls > 1 },
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (missed) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        CallAction(
                            label = stringResource(R.string.menu_dial),
                            onClick = { call.call(context) },
                        ) {
                            ActionIcon(
                                icon = R.drawable.call_20px,
                                container = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                        if (whatsAppIcon != null) {
                            CallAction(
                                label = stringResource(R.string.search_contact_whatsapp),
                                onClick = { call.whatsApp(context) },
                            ) {
                                AsyncImage(model = whatsAppIcon, contentDescription = null, modifier = Modifier.size(26.dp))
                            }
                        }
                        CallAction(
                            label = stringResource(R.string.search_contact_copy_number),
                            onClick = { copyToClipboard(context, call.number) },
                        ) {
                            ActionIcon(
                                icon = R.drawable.content_copy_24px,
                                container = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** A 48dp touch target around smaller artwork. */
@Composable
private fun CallAction(
    label: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun ActionIcon(@DrawableRes icon: Int, container: Color, tint: Color) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .background(container, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painter = painterResource(icon), contentDescription = null, modifier = Modifier.size(20.dp), tint = tint)
    }
}
