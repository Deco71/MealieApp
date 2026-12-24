package com.decoapps.mealieapp.wear.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.wear.compose.foundation.pager.HorizontalPager
import androidx.wear.compose.foundation.pager.rememberPagerState
import androidx.wear.compose.material3.AnimatedPage
import androidx.wear.compose.material3.HorizontalPagerScaffold
import com.decoapps.mealieapp.wear.ui.common.SwipeBackBox

/** The two first-level screens, side by side. The order is what [HomePageStore] remembers: new ones go last. */
enum class HomePage { MEAL_PLAN, SHOPPING }

/**
 * Meal plan and shopping list, swiped sideways. It opens on [startPage], the
 * one used last: at the shop every look at the wrist finds the list again.
 * A swipe right on the first page leaves the app.
 */
@Composable
fun HomeScreen(
    startPage: HomePage,
    onPageShown: (HomePage) -> Unit,
    onExit: () -> Unit,
    page: @Composable (HomePage, isCurrent: Boolean) -> Unit,
) {
    val pages = HomePage.entries
    val pagerState = rememberPagerState(initialPage = startPage.ordinal) { pages.size }
    LaunchedEffect(pagerState) { snapshotFlow { pagerState.settledPage }.collect { onPageShown(pages[it]) } }

    SwipeBackBox(enabled = { pagerState.currentPage == 0 }, onBack = onExit) {
        HorizontalPagerScaffold(pagerState = pagerState) {
            HorizontalPager(state = pagerState) { index ->
                AnimatedPage(index, pagerState) { page(pages[index], pagerState.currentPage == index) }
            }
        }
    }
}
