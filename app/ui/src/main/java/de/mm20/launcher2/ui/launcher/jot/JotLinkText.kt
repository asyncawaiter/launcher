package de.mm20.launcher2.ui.launcher.jot

import android.content.Intent
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.core.net.toUri
import de.mm20.launcher2.ktx.tryStartActivity

/** [text] with every web address in it opening the browser. */
@Composable
internal fun rememberLinkedText(text: String, linkColor: Color): AnnotatedString {
    val context = LocalContext.current
    return remember(text, linkColor, context) {
        val styles = TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
        buildAnnotatedString {
            append(text)
            JotNotes.links(text).forEach { link ->
                val annotation = LinkAnnotation.Url(link.url, styles) {
                    context.tryStartActivity(
                        Intent(Intent.ACTION_VIEW, link.url.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
                addLink(annotation, link.start, link.end)
            }
        }
    }
}

/**
 * A borderless text field whose web addresses can be tapped while it is not being typed in.
 * Tapping anywhere else puts the cursor there.
 */
@Composable
internal fun JotLinkTextField(
    state: TextFieldState,
    placeholder: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier,
    focusRequested: Boolean = false,
    onFocusTaken: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val text = state.text.toString()
    var editing by remember(state) { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val linked = rememberLinkedText(text, scheme.primary)
    val showsField = editing || !linked.hasLinkAnnotations(0, linked.length)

    LaunchedEffect(focusRequested) {
        if (!focusRequested) return@LaunchedEffect
        // The read-only text cannot take focus; the field that replaces it does so by itself.
        if (showsField) focusRequester.requestFocus() else editing = true
        onFocusTaken()
    }

    Box(modifier = modifier) {
        if (showsField) {
            var hadFocus by remember { mutableStateOf(false) }
            if (text.isEmpty()) {
                Text(text = placeholder, style = style, color = scheme.onSurfaceVariant)
            }
            BasicTextField(
                state = state,
                modifier = fieldModifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onFocusChanged {
                        if (it.isFocused) {
                            hadFocus = true
                            editing = true
                        } else if (hadFocus) {
                            editing = false
                        }
                    },
                textStyle = style,
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            // Only already true here when this replaces the read-only text below.
            LaunchedEffect(Unit) { if (editing) focusRequester.requestFocus() }
        } else {
            var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
            Text(
                text = linked,
                style = style,
                onTextLayout = { layout = it },
                modifier = fieldModifier
                    .fillMaxWidth()
                    .pointerInput(state) {
                        detectTapGestures { position ->
                            layout?.getOffsetForPosition(position)?.let { offset ->
                                state.edit { selection = TextRange(offset.coerceIn(0, length)) }
                            }
                            editing = true
                        }
                    }
                    .semantics {
                        onClick(label = "Edit") {
                            editing = true
                            true
                        }
                    },
            )
        }
    }
}
