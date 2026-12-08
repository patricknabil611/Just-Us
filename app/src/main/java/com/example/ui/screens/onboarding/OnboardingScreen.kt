package com.example.ui.screens.onboarding

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.motion.JustUsMotion
import com.example.core.motion.LocalReduceMotion
import com.example.data.model.UserProfile
import com.example.ui.components.JustUsEmblem
import com.example.ui.components.PartnerAvatar
import com.example.ui.components.PartnerColorPicker
import com.example.ui.components.UserTagChip
import com.example.ui.theme.PartnerColorId
import kotlinx.coroutines.launch

private data class OnboardingPage(
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
    val icon: ImageVector,
    val useEmblem: Boolean = false,
)

private val PartnerOnboardingPages = listOf(
    OnboardingPage(
        titleRes = R.string.onboarding_page1_title,
        bodyRes = R.string.onboarding_page1_body,
        icon = Icons.Rounded.Checklist,
        useEmblem = true,
    ),
    OnboardingPage(
        titleRes = R.string.onboarding_page2_title,
        bodyRes = R.string.onboarding_page2_body,
        icon = Icons.Outlined.Lock,
    ),
    OnboardingPage(
        titleRes = R.string.onboarding_page3_title,
        bodyRes = R.string.onboarding_page3_body,
        icon = Icons.Outlined.NotificationsActive,
    ),
)

private val SoloOnboardingPages = listOf(
    OnboardingPage(
        titleRes = R.string.onboarding_solo_page1_title,
        bodyRes = R.string.onboarding_solo_page1_body,
        icon = Icons.Rounded.Checklist,
        useEmblem = true,
    ),
    OnboardingPage(
        titleRes = R.string.onboarding_solo_page2_title,
        bodyRes = R.string.onboarding_solo_page2_body,
        icon = Icons.Outlined.Share,
    ),
    OnboardingPage(
        titleRes = R.string.onboarding_solo_page3_title,
        bodyRes = R.string.onboarding_solo_page3_body,
        icon = Icons.Outlined.NotificationsActive,
    ),
)

/**
 * First-sign-in onboarding flow:
 * 1. Three animated story pages adapted to Partner mode or Solo mode,
 *    with an animated pill page indicator.
 * 2. Fixed 12-color user color picker with live avatar & tag chip preview.
 */
@Composable
fun OnboardingScreen(
    userProfile: UserProfile,
    isSaving: Boolean,
    errorMessage: String?,
    onComplete: (PartnerColorId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val pages = if (userProfile.isSoloMode()) SoloOnboardingPages else PartnerOnboardingPages
    val pagerState = rememberPagerState(pageCount = { pages.size })
    var showColorStep by remember { mutableStateOf(false) }
    var selectedColor by remember(userProfile.userColorId) {
        mutableStateOf(userProfile.resolvedColorId())
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("onboarding_screen"),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = showColorStep,
            transitionSpec = {
                val forward = targetState
                JustUsMotion.sharedAxisXEnter(forward, isRtl, reduceMotion) togetherWith
                    JustUsMotion.sharedAxisXExit(forward, isRtl, reduceMotion)
            },
            label = "onboarding_step_transition",
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp),
        ) { isColorPickerStep ->
            if (!isColorPickerStep) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Top Skip button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = { showColorStep = true },
                            modifier = Modifier.testTag("onboarding_skip_button"),
                        ) {
                            Text(text = stringResource(R.string.onboarding_skip))
                        }
                    }

                    // 3 Animated Story Pages
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .testTag("onboarding_pager"),
                    ) { pageIndex ->
                        val page = pages[pageIndex]
                        OnboardingStoryCard(page = page)
                    }

                    // Animated Pill Page Indicator
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(vertical = 20.dp)
                            .testTag("onboarding_page_indicator"),
                    ) {
                        repeat(pages.size) { index ->
                            val isSelected = pagerState.currentPage == index
                            val width by animateDpAsState(
                                targetValue = if (isSelected) 28.dp else 8.dp,
                                animationSpec = JustUsMotion.responsiveSpring(reduceMotion),
                                label = "indicator_width_$index",
                            )
                            val color by animateColorAsState(
                                targetValue = if (isSelected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                animationSpec = JustUsMotion.fastTween(reduceMotion),
                                label = "indicator_color_$index",
                            )
                            Box(
                                modifier = Modifier
                                    .height(8.dp)
                                    .width(width)
                                    .clip(CircleShape)
                                    .background(color),
                            )
                        }
                    }

                    // Bottom Next / Back navigation controls
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (pagerState.currentPage > 0) {
                            FilledTonalButton(
                                onClick = {
                                    scope.launch {
                                        if (reduceMotion) {
                                            pagerState.scrollToPage(pagerState.currentPage - 1)
                                        } else {
                                            pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .height(52.dp)
                                    .testTag("onboarding_back_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(text = stringResource(R.string.onboarding_back))
                            }
                        } else {
                            Spacer(modifier = Modifier.width(1.dp))
                        }

                        Button(
                            onClick = {
                                if (pagerState.currentPage < pages.lastIndex) {
                                    scope.launch {
                                        if (reduceMotion) {
                                            pagerState.scrollToPage(pagerState.currentPage + 1)
                                        } else {
                                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                        }
                                    }
                                } else {
                                    showColorStep = true
                                }
                            },
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("onboarding_next_button"),
                        ) {
                            Text(text = stringResource(R.string.onboarding_next))
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            } else {
                // Step 2: Pick your user color from the 12-color palette
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                ) {
                    TextButton(
                        onClick = { showColorStep = false },
                        enabled = !isSaving,
                        modifier = Modifier.testTag("onboarding_color_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.onboarding_back))
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = stringResource(R.string.onboarding_color_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.onboarding_color_subtitle),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )

                        Spacer(modifier = Modifier.height(20.dp))

                        // Live tag & avatar preview with real signed-in first name
                        val previewName = userProfile.firstName
                            .ifBlank { stringResource(R.string.greeting_fallback_name) }
                        Surface(
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = stringResource(R.string.onboarding_color_preview_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    PartnerAvatar(
                                        name = previewName,
                                        photoUrl = userProfile.photoUrl,
                                        colorId = selectedColor,
                                        size = 54.dp,
                                    )
                                    UserTagChip(
                                        name = previewName,
                                        photoUrl = userProfile.photoUrl,
                                        colorId = selectedColor,
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))

                        PartnerColorPicker(
                            selectedColorId = selectedColor,
                            onColorSelected = { selectedColor = it },
                            enabled = !isSaving,
                        )

                        if (errorMessage != null) {
                            Spacer(modifier = Modifier.height(16.dp))
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = errorMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(20.dp))
                    }

                    Button(
                        onClick = { onComplete(selectedColor) },
                        enabled = !isSaving,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("onboarding_finish_button"),
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.5.dp,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(text = stringResource(R.string.onboarding_saving))
                        } else {
                            Text(
                                text = stringResource(R.string.onboarding_get_started),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingStoryCard(page: OnboardingPage) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (page.useEmblem) {
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    tonalElevation = 2.dp,
                    modifier = Modifier.size(104.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (page.useEmblem) {
                            JustUsEmblem(size = 64.dp)
                        } else {
                            Icon(
                                imageVector = page.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(44.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))

                Text(
                    text = stringResource(page.titleRes),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = stringResource(page.bodyRes),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
