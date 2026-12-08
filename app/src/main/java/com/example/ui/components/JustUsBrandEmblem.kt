package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.example.R

/**
 * Reusable Just Us "Letters in Shapes" brand icon used on the App Lock screen,
 * recents privacy curtain, Settings About card, and Release Notes sheet.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun JustUsBrandEmblem(
    modifier: Modifier = Modifier,
    gapFactor: Float = 1f,
) {
    val isDarkSurface = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val logoRes = if (isDarkSurface) R.drawable.ic_just_us_logo_dark else R.drawable.ic_just_us_logo
    val emblemDescription = stringResource(R.string.cd_app_emblem)

    Image(
        painter = painterResource(id = logoRes),
        contentDescription = emblemDescription,
        contentScale = ContentScale.Fit,
        modifier = modifier,
    )
}
