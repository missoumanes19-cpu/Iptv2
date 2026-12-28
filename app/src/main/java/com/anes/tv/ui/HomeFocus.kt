package com.anes.tv.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import kotlinx.coroutines.delay

/** The section (live, movies or series) used last; live when the app starts. */
internal object LastSection {
    var value = HomeSection.LIVE
}

/** Puts the remote highlight on this element whenever [active] becomes true. Touch screens ignore it. */
@Composable
internal fun Modifier.homeFocus(active: Boolean = true): Modifier {
    val requester = remember { FocusRequester() }
    LaunchedEffect(active) {
        if (active) {
            delay(300)
            runCatching { requester.requestFocus() }
        }
    }
    return focusRequester(requester)
}
