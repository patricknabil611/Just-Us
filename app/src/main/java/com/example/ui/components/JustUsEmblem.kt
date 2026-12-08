package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R

/**
 * Brand rendering of the Just Us "Letters in Shapes" icon:
 * "Just" above the blue rounded square "U" and pink circle "S".
 * Automatically switches between light and dark surface variants.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun JustUsEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    leftColor: Color = MaterialTheme.colorScheme.primary,
    rightColor: Color = MaterialTheme.colorScheme.tertiary,
) {
    val isDarkSurface = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val logoRes = if (isDarkSurface) R.drawable.ic_just_us_logo_dark else R.drawable.ic_just_us_logo
    val description = stringResource(R.string.cd_app_emblem)

    Image(
        painter = painterResource(id = logoRes),
        contentDescription = description,
        contentScale = ContentScale.Fit,
        modifier = modifier.size(size),
    )
}
