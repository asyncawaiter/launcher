package de.mm20.launcher2.ui.launcher.scaffold.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import de.mm20.launcher2.ui.launcher.scaffold.LauncherScaffoldState
import de.mm20.launcher2.ui.launcher.widgets.clock.ClockWidget

internal object ClockHomeComponent : ScaffoldComponent() {

    override val drawBackground: Boolean = false

    override val hasIme: Boolean = true

    // ClockWidget / JotBoard is inset below the status bar and search bar, so scrolling inside it
    // never passes behind the top bar and must not trigger the status bar scrim or raised bar pill.
    override val elevatesChromeOnScroll: Boolean = false

    private val _isAtTop = mutableStateOf<Boolean?>(true)
    override var isAtTop: State<Boolean?> = _isAtTop
    override var isAtBottom: State<Boolean?> = mutableStateOf(true)

    @Composable
    override fun Component(
        modifier: Modifier,
        insets: PaddingValues,
        state: LauncherScaffoldState,
    ) {
        ClockWidget(
            modifier = modifier
                .padding(insets)
                .pointerInput(Unit) {},
            fillScreenHeight = true,
            onScrollAtTopChanged = { _isAtTop.value = it },
        )
    }
}