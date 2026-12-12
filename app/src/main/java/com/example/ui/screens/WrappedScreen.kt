package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.analytics.CreativeAward
import com.example.analytics.WrappedDeck
import com.example.analytics.WrappedSlide
import com.example.data.model.AppPreferences
import com.example.ui.components.ConfidencePill
import com.example.ui.components.DemoModeBanner
import com.example.ui.components.EditorialSectionHeader
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MonthSelectorBar
import com.example.ui.theme.ElectricMint
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ReplayAccents
import kotlinx.coroutines.launch
import java.time.YearMonth

@Composable
fun WrappedScreen(
    monthlyDeck: WrappedDeck,
    yearlyDeck: WrappedDeck,
    selectedYearMonth: YearMonth,
    selectedYear: Int,
    preferences: AppPreferences,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectYear: (Int) -> Unit,
    onSaveSlidePng: (WrappedSlide, String) -> Unit,
    onShareSlidePng: (WrappedSlide, String) -> Unit,
    onExitDemoMode: () -> Unit,
    onEnableDemoMode: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isYearlyMode by rememberSaveable { mutableStateOf(false) }
    val activeDeck = if (isYearlyMode) yearlyDeck else monthlyDeck
    val scope = rememberCoroutineScope()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("wrapped_screen_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            EditorialSectionHeader(
                eyebrow = "EDITORIAL STORIES",
                title = "Wrapped",
                accentColor = ElectricMint
            )
        }

        if (preferences.isDemoMode) {
            item { DemoModeBanner(onSwitchToReal = onExitDemoMode) }
        }

        // Monthly vs Yearly toggle
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilterChip(
                    selected = !isYearlyMode,
                    onClick = { isYearlyMode = false },
                    label = { Text("Monthly Story", style = MaterialTheme.typography.titleSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricMint,
                        selectedLabelColor = MaterialTheme.colorScheme.background
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wrapped_monthly_toggle")
                )
                FilterChip(
                    selected = isYearlyMode,
                    onClick = { isYearlyMode = true },
                    label = { Text("Yearly Wrapped", style = MaterialTheme.typography.titleSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricViolet,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wrapped_yearly_toggle")
                )
            }
        }

        // Period selector
        item {
            if (!isYearlyMode) {
                MonthSelectorBar(
                    yearMonth = selectedYearMonth,
                    onPrevious = onPreviousMonth,
                    onNext = onNextMonth
                )
            } else {
                YearSelectorBar(
                    year = selectedYear,
                    onPrevious = { onSelectYear(selectedYear - 1) },
                    onNext = { onSelectYear(selectedYear + 1) }
                )
            }
        }

        if (activeDeck.slides.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No Story Available for ${activeDeck.periodLabel}",
                    description = "Import your Spotify Extended Streaming History JSON files or turn on Demo Mode to experience all 12 animated Wrapped story slides and 9 creative awards.",
                    primaryLabel = "Import History in Settings",
                    onPrimaryClick = onOpenSettings,
                    secondaryLabel = if (!preferences.isDemoMode) "Preview Demo Wrapped" else null,
                    onSecondaryClick = if (!preferences.isDemoMode) onEnableDemoMode else null
                )
            }
            return@LazyColumn
        }

        // Interactive 12-Slide Story Deck
        item {
            val pagerState = rememberPagerState(
                initialPage = 0,
                pageCount = { activeDeck.slides.size }
            )
            val currentSlide = activeDeck.slides[pagerState.currentPage.coerceIn(0, activeDeck.slides.lastIndex)]

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Top story progress bar segments
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    activeDeck.slides.forEachIndexed { idx, _ ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (idx <= pagerState.currentPage) {
                                        ReplayAccents.byIndex(currentSlide.accentIndex)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    }
                                )
                                .clickable {
                                    scope.launch { pagerState.animateScrollToPage(idx) }
                                }
                        )
                    }
                }

                // Story card pager with animated transitions
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(490.dp)
                        .testTag("wrapped_story_pager")
                ) { page ->
                    val slide = activeDeck.slides[page]
                    WrappedStoryCard(
                        slide = slide,
                        periodLabel = activeDeck.periodLabel,
                        onPrev = {
                            if (page > 0) scope.launch { pagerState.animateScrollToPage(page - 1) }
                        },
                        onNext = {
                            if (page < activeDeck.slides.lastIndex) {
                                scope.launch { pagerState.animateScrollToPage(page + 1) }
                            }
                        }
                    )
                }

                // Slide controls + Export PNG & Share Sheet
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { onSaveSlidePng(currentSlide, activeDeck.periodLabel) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("wrapped_save_png_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ElectricMint.copy(alpha = 0.65f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Save PNG",
                            tint = ElectricMint,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Save PNG", color = ElectricMint)
                    }

                    Button(
                        onClick = { onShareSlidePng(currentSlide, activeDeck.periodLabel) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("wrapped_share_slide_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricMint,
                            contentColor = MaterialTheme.colorScheme.background
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share slide",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Share Slide")
                    }
                }

                // Slide counter + Prev/Next helper buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (pagerState.currentPage > 0) {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                            }
                        },
                        enabled = pagerState.currentPage > 0
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous slide")
                    }
                    Text(
                        text = "SLIDE ${pagerState.currentPage + 1} OF ${activeDeck.slides.size} • SWIPE TO EXPLORE",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(
                        onClick = {
                            if (pagerState.currentPage < activeDeck.slides.lastIndex) {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                            }
                        },
                        enabled = pagerState.currentPage < activeDeck.slides.lastIndex
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next slide")
                    }
                }
            }
        }

        // 9 Creative Awards Showcase
        item {
            EditorialSectionHeader(
                eyebrow = "CREATIVE HONOURS",
                title = "${activeDeck.awards.size} Personal Awards",
                accentColor = ElectricViolet
            )
        }

        items(activeDeck.awards, key = { it.id }) { award ->
            CreativeAwardCard(award = award)
        }

        // Non-official disclaimer
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Text(
                    text = "Generated locally on your device by REPLAY. Independent personal analytics—not official Spotify Wrapped statistics and not affiliated with Spotify.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        item { Spacer(Modifier.height(14.dp)) }
    }
}

@Composable
private fun YearSelectorBar(
    year: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onPrevious) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous year")
            }
            Text("$year Full Year", style = MaterialTheme.typography.headlineSmall)
            IconButton(onClick = onNext) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next year")
            }
        }
    }
}

@Composable
private fun WrappedStoryCard(
    slide: WrappedSlide,
    periodLabel: String,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    val accent = ReplayAccents.byIndex(slide.accentIndex)
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(26.dp)),
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.55f))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Generated ambient backdrop art
            Image(
                painter = painterResource(id = R.drawable.img_wrapped_backdrop_1797086522683),
                contentDescription = "Wrapped story backdrop",
                contentScale = ContentScale.Crop,
                alpha = 0.34f,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                                accent.copy(alpha = 0.14f),
                                MaterialTheme.colorScheme.background.copy(alpha = 0.92f)
                            )
                        )
                    )
            )

            // Tap zones for quick story advance/rewind
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(0.32f)
                        .fillMaxSize()
                        .clickable(onClick = onPrev)
                )
                Box(
                    modifier = Modifier
                        .weight(0.68f)
                        .fillMaxSize()
                        .clickable(onClick = onNext)
                )
            }

            // Story editorial content
            AnimatedContent(
                targetState = slide,
                label = "wrapped_slide_content"
            ) { s ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(22.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "REPLAY",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            ConfidencePill(text = periodLabel.uppercase(), color = accent)
                        }
                        Spacer(Modifier.height(18.dp))
                        Text(
                            text = s.eyebrow,
                            style = MaterialTheme.typography.labelMedium,
                            color = accent
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = s.headline,
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = s.heroStat,
                            style = MaterialTheme.typography.displayMedium,
                            color = accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = s.subheadline,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Body list or stat highlights
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (s.rankedList.isNotEmpty()) {
                            s.rankedList.take(5).forEach { row ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "#${row.rank}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = accent,
                                            modifier = Modifier.width(30.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = row.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = row.subtitle,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = row.metric,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = accent
                                        )
                                    }
                                }
                            }
                        } else if (s.highlights.isNotEmpty()) {
                            s.highlights.take(4).forEach { (k, v) ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.86f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(k, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(v, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                        }

                        if (!s.ruleFootnote.isNullOrBlank()) {
                            Text(
                                text = s.ruleFootnote,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CreativeAwardCard(award: CreativeAward) {
    val accent = ReplayAccents.byIndex(award.accentIndex)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wrapped_award_${award.id}"),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.EmojiEvents,
                    contentDescription = award.awardName,
                    tint = accent,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = award.awardName.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = accent
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = award.winnerTitle,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (award.winnerSubtitle.isNotBlank()) {
                    Text(
                        text = award.winnerSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = award.explanation,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            ConfidencePill(text = award.statBadge, color = accent)
        }
    }
}
