package com.chatbotai.mobile.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.chatbotai.mobile.R

/**
 * Width / height of the master artwork (`design/brand/logo.png`, 285 x 441 px).
 * The mark is portrait, so the layout box tracks the artwork instead of being a
 * square with transparent side gutters — that keeps the painted edge aligned with
 * adjacent text in left-aligned layouts.
 */
private const val LogoAspectRatio = 285f / 441f

/**
 * The SiRPS brand mark rendered from the shared logo artwork so the in-app mark
 * always matches the launcher icon at every size and density.
 *
 * [size] is the mark's height; the width follows [LogoAspectRatio].
 */
@Composable
fun NetbotOrb(
    modifier: Modifier = Modifier,
    size: Dp = 126.dp,
) {
    Image(
        painter = painterResource(R.drawable.logo),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier
            .height(size)
            .width(size * LogoAspectRatio),
    )
}
