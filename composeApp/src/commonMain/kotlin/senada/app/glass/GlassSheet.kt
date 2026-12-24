package senada.app.glass

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlassSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    scrimColor: Color = BottomSheetDefaults.ScrimColor,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(topStart = GlassStyle.sheetCorner, topEnd = GlassStyle.sheetCorner)
    // Read the insets here, in the app window. Inside the sheet's own window they are not known
    // for the first frames (the status bar height briefly lands in the bottom padding), so the
    // sheet changed height while it slid up and visibly jumped, like it opened and shut.
    val systemPadding = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
        .asPaddingValues()
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        shape = shape,
        containerColor = Color.Transparent,
        contentColor = Color.White,
        tonalElevation = 0.dp,
        scrimColor = scrimColor,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
    ) {
        // A separate sheet window makes the refracted tab content overlap the menu text.
        CompositionLocalProvider(LocalLiquidState provides null) {
            GlassPanel(shape, Modifier.fillMaxWidth(), GlassKind.Sheet) {
                Column(Modifier.fillMaxWidth().padding(systemPadding).consumeWindowInsets(systemPadding)) {
                    GlassSheetHandle(sheetState, onDismissRequest, Modifier.align(Alignment.CenterHorizontally))
                    content()
                }
            }
        }
    }
}

/**
 * Slides the sheet down, then runs [then]. A sheet that closes itself from its content must use
 * this: removing it from composition directly makes it vanish in a single frame, which reads as a
 * flicker on the phone.
 */
@OptIn(ExperimentalMaterial3Api::class)
internal suspend fun SheetState.hideThen(then: () -> Unit) {
    try {
        hide()
    } finally {
        then()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GlassSheetHandle(sheetState: SheetState, onDismissRequest: () -> Unit, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    BottomSheetDefaults.DragHandle(
        color = GlassStyle.sheetHandleColor,
        modifier = modifier.semantics {
            dismiss {
                scope.launch {
                    sheetState.hide()
                    if (!sheetState.isVisible) onDismissRequest()
                }
                true
            }
            if (sheetState.currentValue == SheetValue.PartiallyExpanded && sheetState.hasExpandedState) {
                expand {
                    scope.launch { sheetState.expand() }
                    true
                }
            } else if (sheetState.currentValue == SheetValue.Expanded && sheetState.hasPartiallyExpandedState) {
                collapse {
                    scope.launch { sheetState.partialExpand() }
                    true
                }
            }
        },
    )
}
