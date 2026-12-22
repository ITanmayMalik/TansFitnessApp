package com.alderrhythm.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Phones up to about 360x640dp, and any phone held sideways. Decorative space is dropped here. */
@Composable
internal fun isShortScreen(): Boolean = LocalConfiguration.current.screenHeightDp < 700

/** A phone held sideways: too little height to stack everything, enough width to sit side by side. */
@Composable
internal fun isShortLandscape(): Boolean = LocalConfiguration.current.run {
    screenHeightDp < 480 && screenWidthDp > screenHeightDp
}

/** Sideways with room for two readable columns. Narrow split-screen windows stay stacked. */
@Composable
internal fun isSideBySide(): Boolean = isShortLandscape() && LocalConfiguration.current.screenWidthDp >= 560

/** Widest a page of content grows on foldables and tablets before it is centred. */
@Composable
internal fun maxContentWidth(): Dp = LocalConfiguration.current.run {
    if (screenWidthDp > screenHeightDp) 840.dp else 640.dp
}
