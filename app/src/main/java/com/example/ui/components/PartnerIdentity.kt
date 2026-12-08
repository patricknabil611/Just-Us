package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.core.motion.JustUsMotion
import com.example.core.motion.LocalReduceMotion
import com.example.ui.theme.LocalPartnerColors
import com.example.ui.theme.PartnerColorId

/**
 * Circular avatar framed with the user's fixed harmonized partner color ring.
 * Displays their Google photo if available, falling back cleanly to a color-tinted initial badge.
 */
@Composable
fun PartnerAvatar(
    name: String,
    photoUrl: String?,
    colorId: PartnerColorId,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    borderWidth: Dp = 2.5.dp,
) {
    val swatch = LocalPartnerColors.current[colorId]
    val reduceMotion = LocalReduceMotion.current
    val animatedAccent by animateColorAsState(
        targetValue = swatch.accent,
        animationSpec = JustUsMotion.fastTween(reduceMotion),
        label = "avatar_accent",
    )
    val animatedContainer by animateColorAsState(
        targetValue = swatch.container,
        animationSpec = JustUsMotion.fastTween(reduceMotion),
        label = "avatar_container",
    )
    val animatedOnContainer by animateColorAsState(
        targetValue = swatch.onContainer,
        animationSpec = JustUsMotion.fastTween(reduceMotion),
        label = "avatar_on_container",
    )

    val initial = name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    val description = stringResource(R.string.cd_user_avatar, name.ifBlank { initial })

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .border(width = borderWidth, color = animatedAccent, shape = CircleShape)
            .padding(borderWidth + 1.dp)
            .clip(CircleShape)
            .background(animatedContainer)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            style = if (size >= 48.dp) {
                MaterialTheme.typography.titleMedium
            } else {
                MaterialTheme.typography.labelLarge
            },
            fontWeight = FontWeight.SemiBold,
            color = animatedOnContainer,
        )

        if (!photoUrl.isNullOrBlank()) {
            val context = LocalContext.current
            val imageRequest = remember(photoUrl, reduceMotion, context) {
                ImageRequest.Builder(context)
                    .data(photoUrl)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .crossfade(!reduceMotion)
                    .build()
            }
            AsyncImage(
                model = imageRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape),
            )
        }
    }
}

/**
 * Harmonized user tag chip used anywhere a partner is attributed (lists, items, pairing pills).
 * Uses the partner's fixed 12-color palette, independent of wallpaper dynamic color.
 */
@Composable
fun UserTagChip(
    name: String,
    colorId: PartnerColorId,
    modifier: Modifier = Modifier,
    photoUrl: String? = null,
) {
    val swatch = LocalPartnerColors.current[colorId]
    val reduceMotion = LocalReduceMotion.current
    val animatedContainer by animateColorAsState(
        targetValue = swatch.container,
        animationSpec = JustUsMotion.fastTween(reduceMotion),
        label = "chip_container",
    )
    val animatedOnContainer by animateColorAsState(
        targetValue = swatch.onContainer,
        animationSpec = JustUsMotion.fastTween(reduceMotion),
        label = "chip_on_container",
    )
    val animatedAccent by animateColorAsState(
        targetValue = swatch.accent,
        animationSpec = JustUsMotion.fastTween(reduceMotion),
        label = "chip_accent",
    )

    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = animatedContainer,
        border = BorderStroke(1.dp, animatedAccent.copy(alpha = 0.28f)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            if (!photoUrl.isNullOrBlank()) {
                PartnerAvatar(
                    name = name,
                    photoUrl = photoUrl,
                    colorId = colorId,
                    size = 22.dp,
                    borderWidth = 1.5.dp,
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(animatedAccent),
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = name,
                style = MaterialTheme.typography.labelLarge,
                color = animatedOnContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Interactive 12-color partner palette picker used during onboarding and in Settings.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PartnerColorPicker(
    selectedColorId: PartnerColorId,
    onColorSelected: (PartnerColorId) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val palette = LocalPartnerColors.current
    val reduceMotion = LocalReduceMotion.current

    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("partner_color_picker"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        palette.swatches.forEach { swatch ->
            val isSelected = swatch.id == selectedColorId
            val colorLabel = stringResource(swatch.id.labelRes)
            val contentDesc = if (isSelected) {
                stringResource(R.string.cd_selected_color, colorLabel)
            } else {
                stringResource(R.string.cd_partner_color_swatch, colorLabel)
            }

            val scale by animateFloatAsState(
                targetValue = if (isSelected) 1.06f else 1f,
                animationSpec = JustUsMotion.responsiveSpring(reduceMotion),
                label = "swatch_scale_${swatch.id.name}",
            )
            val borderWidth by animateDpAsState(
                targetValue = if (isSelected) 2.5.dp else 1.dp,
                animationSpec = JustUsMotion.responsiveSpring(reduceMotion),
                label = "swatch_border_${swatch.id.name}",
            )

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = if (isSelected) swatch.container else MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    width = borderWidth,
                    color = if (isSelected) swatch.accent else MaterialTheme.colorScheme.outlineVariant,
                ),
                modifier = Modifier
                    .scale(scale)
                    .minimumInteractiveComponentSize()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(
                        enabled = enabled,
                        role = Role.RadioButton,
                        onClick = { onColorSelected(swatch.id) },
                    )
                    .semantics {
                        selected = isSelected
                        contentDescription = contentDesc
                    }
                    .testTag("partner_color_option_${swatch.id.name.lowercase()}"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(swatch.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = colorLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isSelected) swatch.onContainer else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}
