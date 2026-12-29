package com.anes.tv.ui

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import com.anes.tv.R
import com.anes.tv.i18n.tr
import com.anes.tv.data.Store
import androidx.compose.ui.platform.LocalContext

val LocalOpenMatches = staticCompositionLocalOf<() -> Unit> { {} }

/** Round icon-only button: a football with a clock. */
@Composable
internal fun MatchesButton(tint: Color) {
    val lang = Store(LocalContext.current).language
    TvCard(LocalOpenMatches.current, Modifier.size(46.dp), shape = CircleShape) {
        AppIcon(
            ImageVector.vectorResource(R.drawable.ic_matches),
            tr(lang, "المباريات", "Matchs", "Matches"),
            Modifier.align(Alignment.Center).size(26.dp),
            tint = tint,
        )
    }
}
