package de.mm20.launcher2.ui.launcher.search.contacts

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil.compose.AsyncImage
import de.mm20.launcher2.ktx.checkPermission
import de.mm20.launcher2.ktx.getApplicationIconOrNull
import de.mm20.launcher2.ktx.tryStartActivity
import de.mm20.launcher2.search.Contact
import de.mm20.launcher2.search.contact.CustomContactAction
import de.mm20.launcher2.ui.R
import de.mm20.launcher2.ui.launcher.search.command.copyToClipboard

private const val WhatsAppPackage = "com.whatsapp"
private const val WhatsAppChat = ".profile"
private const val WhatsAppVoice = ".voip.call"
private const val WhatsAppVideo = ".video.call"

/** Shortest number WhatsApp can open a chat for when the contact has no WhatsApp entry. */
private const val MinWhatsAppDigits = 6

/** The WhatsApp entry of this contact whose MIME type ends with [suffix], if it can be opened. */
private fun Contact.whatsAppAction(context: Context, suffix: String): CustomContactAction? =
    customActions.firstOrNull { action ->
        if (action.packageName != WhatsAppPackage) return@firstOrNull false
        if (action.mimeType?.endsWith(suffix) != true) return@firstOrNull false
        val activity = context.packageManager
            .resolveActivity(action.intent(), 0)?.activityInfo ?: return@firstOrNull false
        activity.permission == null || context.checkPermission(activity.permission)
    }

private fun CustomContactAction.intent(): Intent =
    Intent(Intent.ACTION_VIEW).setPackage(packageName).setDataAndType(uri, mimeType)

/** True if WhatsApp is installed and has a chat to open for this contact or for [phone]. */
internal fun Contact.hasWhatsAppChat(context: Context, phone: String?): Boolean {
    if (context.packageManager.getApplicationIconOrNull(WhatsAppPackage) == null) return false
    return whatsAppAction(context, WhatsAppChat) != null ||
            phone.orEmpty().count { it.isDigit() } >= MinWhatsAppDigits
}

/**
 * Opens the WhatsApp chat with this contact: the one WhatsApp itself put on the contact, or
 * failing that the chat for [phone]. Returns false if there was nothing to open.
 */
internal fun Contact.openWhatsAppChat(context: Context, phone: String?): Boolean {
    val chat = whatsAppAction(context, WhatsAppChat)
    if (chat != null && context.tryStartActivity(chat.intent())) return true
    val digits = phone.orEmpty().filter { it.isDigit() }
    return digits.length >= MinWhatsAppDigits &&
            context.tryStartActivity(Intent(Intent.ACTION_VIEW, "https://wa.me/$digits".toUri()))
}

@Composable
internal fun ContactCallButton(
    phone: String,
    callOnTap: Boolean,
    onUsed: () -> Unit,
) {
    val context = LocalContext.current
    ContactActionButton(
        icon = R.drawable.call_20px,
        label = stringResource(R.string.menu_dial),
        container = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
        tint = MaterialTheme.colorScheme.primary,
    ) {
        onUsed()
        context.tryStartActivity(
            Intent(if (callOnTap) Intent.ACTION_CALL else Intent.ACTION_DIAL)
                .setData("tel:${Uri.encode(phone)}".toUri())
        )
    }
}

@Composable
internal fun ContactEmailButton(
    email: String,
    onUsed: () -> Unit,
) {
    val context = LocalContext.current
    ContactActionButton(
        icon = R.drawable.mail_24px,
        label = stringResource(R.string.search_action_email),
        container = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
        tint = MaterialTheme.colorScheme.primary,
    ) {
        onUsed()
        context.tryStartActivity(Intent(Intent.ACTION_SENDTO, "mailto:$email".toUri()))
    }
}

/** WhatsApp chat, voice and video, then SMS and Copy number, for the contact's first number. */
@Composable
internal fun ContactMessagingActions(
    contact: Contact,
    phone: String,
    onUsed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WhatsAppActions(contact, phone, onUsed)
        ContactActionButton(
            icon = R.drawable.sms_24px,
            label = stringResource(R.string.search_action_message),
            container = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            onUsed()
            context.tryStartActivity(
                Intent(Intent.ACTION_SENDTO, "smsto:${Uri.encode(phone)}".toUri())
            )
        }
        ContactActionButton(
            icon = R.drawable.content_copy_24px,
            label = stringResource(R.string.search_contact_copy_number),
            container = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        ) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            copyToClipboard(context, phone)
        }
    }
}

/**
 * WhatsApp's logo alone, [size] wide, for a row with no room for the whole pill. It opens the chat
 * with the contact, and draws nothing if WhatsApp is not installed or there is no chat to open.
 */
@Composable
internal fun ContactWhatsAppChatButton(
    contact: Contact,
    phone: String,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val logo = remember { context.packageManager.getApplicationIconOrNull(WhatsAppPackage) }
        ?: return
    val chat = remember(contact) { contact.whatsAppAction(context, WhatsAppChat) }
    val digits = remember(phone) { phone.filter { it.isDigit() } }
    if (chat == null && digits.length < MinWhatsAppDigits) return
    val label = stringResource(R.string.search_contact_whatsapp)
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .clickable(role = Role.Button) {
                val opened = chat != null && context.tryStartActivity(chat.intent())
                if (!opened && digits.length >= MinWhatsAppDigits) {
                    context.tryStartActivity(Intent(Intent.ACTION_VIEW, "https://wa.me/$digits".toUri()))
                }
            }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(model = logo, contentDescription = null, modifier = Modifier.size(20.dp))
    }
}

/**
 * One pill holding everything WhatsApp can do for the contact: its logo opens the chat, the icons
 * beside it start a voice or a video call.
 */
@Composable
private fun WhatsAppActions(
    contact: Contact,
    phone: String,
    onUsed: () -> Unit,
) {
    val context = LocalContext.current
    val logo = remember { context.packageManager.getApplicationIconOrNull(WhatsAppPackage) }
        ?: return
    val chat = remember(contact) { contact.whatsAppAction(context, WhatsAppChat) }
    val voice = remember(contact) { contact.whatsAppAction(context, WhatsAppVoice) }
    val video = remember(contact) { contact.whatsAppAction(context, WhatsAppVideo) }
    val digits = remember(phone) { phone.filter { it.isDigit() } }
    if (chat == null && digits.length < MinWhatsAppDigits) return

    val tint = MaterialTheme.colorScheme.onSecondaryContainer
    val container = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
    Row(
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .drawBehind {
                // As tall as the round buttons beside it, inside the 48dp touch row.
                val height = 40.dp.toPx()
                drawRoundRect(
                    color = container,
                    topLeft = Offset(0f, (size.height - height) / 2),
                    size = Size(size.width, height),
                    cornerRadius = CornerRadius(height / 2),
                )
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ActionTarget(
            label = stringResource(R.string.search_contact_whatsapp),
            onClick = {
                onUsed()
                val opened = chat != null && context.tryStartActivity(chat.intent())
                if (!opened && digits.length >= MinWhatsAppDigits) {
                    context.tryStartActivity(
                        Intent(Intent.ACTION_VIEW, "https://wa.me/$digits".toUri())
                    )
                }
            },
        ) {
            AsyncImage(
                model = logo,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
        }
        if (voice != null) {
            ActionTarget(
                label = stringResource(R.string.search_contact_whatsapp_voice),
                onClick = {
                    onUsed()
                    context.tryStartActivity(voice.intent())
                },
            ) {
                Icon(
                    painterResource(R.drawable.call_20px),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        if (video != null) {
            ActionTarget(
                label = stringResource(R.string.search_contact_whatsapp_video),
                onClick = {
                    onUsed()
                    context.tryStartActivity(video.intent())
                },
            ) {
                Icon(
                    painterResource(R.drawable.videocam_24px),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun ContactActionButton(
    @DrawableRes icon: Int,
    label: String,
    container: Color,
    tint: Color,
    onClick: () -> Unit,
) {
    ActionTarget(label = label, onClick = onClick) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .background(container, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** A 48dp touch target around smaller artwork. */
@Composable
private fun ActionTarget(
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
