package com.decoapps.mealieapp.mobile.ui.mealplan

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.decoapps.mealieapp.shared.api.model.MealPlanEntry
import com.decoapps.mealieapp.shared.api.model.PlanEntryType
import com.decoapps.mealieapp.shared.api.model.RecipeSummary
import kotlinx.datetime.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/** Where a meal can be planned: a day, or a whole week when [endDate] is set. */
data class PlanSlot(val date: LocalDate, val endDate: LocalDate? = null)

val MealPlanEntry.slot get() = PlanSlot(date, endDate)

/** Where a meal is let go: the slot, and the [index] among the slot's other meals of the same type. */
data class PlanDrop(val slot: PlanSlot, val index: Int)

/** What a row of the planner's list belongs to: a slot, a meal type unless it is the slot's title, maybe a meal. */
data class PlanRow(val slot: PlanSlot, val type: PlanEntryType? = null, val entry: MealPlanEntry? = null)

/** A meal held by a long press and carried to another place. */
@Stable
class PlanDragState(val list: LazyListState) {
    var entry by mutableStateOf<MealPlanEntry?>(null)
        private set

    /** Where the meal would go if let go now. */
    var target by mutableStateOf<PlanDrop?>(null)
        private set

    /** Where the meal was picked up. */
    private var home: PlanDrop? = null

    val leavesHome get() = target != null && target != home

    /** By the row's key, in the order of the list. */
    internal var rows: Map<Any, PlanRow> = emptyMap()

    /** From the top of the list. */
    var finger by mutableFloatStateOf(0f)
        private set
    private var start = 0f

    /** False until the finger really moves: holding a meal near an edge must not scroll the list. */
    private var moved by mutableStateOf(false)

    internal fun pickUp(y: Float): Boolean {
        val item = itemsWithRow().firstOrNull { y >= it.top && y < it.top + it.size } ?: return false
        val picked = rows[item.key]?.entry ?: return false
        entry = picked
        home = placeOf(picked)
        finger = y
        start = y
        moved = false
        aim()
        return true
    }

    internal fun moveTo(y: Float, slop: Float) {
        finger = y
        if (abs(y - start) > slop) moved = true
        aim()
    }

    /** Lets go: the meal and its new place, or null when it stays where it was. */
    internal fun drop(): Pair<MealPlanEntry, PlanDrop>? {
        val result = entry?.let { entry -> target?.takeIf { moved && leavesHome }?.let { entry to it } }
        cancel()
        return result
    }

    internal fun cancel() {
        entry = null
        target = null
    }

    /** How far the finger is into the [zone] at the top (down to -1) or at the bottom (up to 1); 0 between them. */
    private fun depth(zone: Float): Float {
        val height = list.layoutInfo.viewportSize.height
        return when {
            entry == null || !moved -> 0f
            finger < zone -> ((finger - zone) / zone).coerceAtLeast(-1f)
            finger > height - zone -> ((finger - height + zone) / zone).coerceAtMost(1f)
            else -> 0f
        }
    }

    /** -1 or 1 while the list has to scroll up or down, otherwise 0. */
    internal fun edge(zone: Float) = sign(depth(zone))

    /** Scrolls until the end of the list, faster the nearer the finger is to the edge. */
    internal suspend fun scrollAtEdge(zone: Float, maxPerSecond: Float) {
        var last = withFrameNanos { it }
        do {
            val now = withFrameNanos { it }
            val scrolled = list.scrollBy(depth(zone) * maxPerSecond * (now - last) / 1_000_000_000f)
            last = now
            aim()
        } while (scrolled != 0f)
    }

    /** Top and bottom on screen of the day or week the meal would move to; null while it stays in its own. */
    internal fun targetBounds(): Pair<Float, Float>? {
        val aimed = target?.slot?.takeIf { it != home?.slot } ?: return null
        val items = itemsWithRow().filter { rows[it.key]?.slot == aimed }
        return if (items.isEmpty()) null else items.first().top to items.last().let { it.top + it.size }
    }

    /** Where the meal would go between others of its type: the edge of the one below, or else of the one above. */
    internal fun insertionLine(gap: Float): Float? {
        val (slot, index) = target?.takeIf { leavesHome } ?: return null
        val others = othersIn(slot)
        val items = itemsWithRow()
        fun item(at: Int) = others.getOrNull(at)?.let { other -> items.firstOrNull { rows[it.key]?.entry?.id == other.id } }
        return item(index)?.let { it.top - gap / 2 } ?: item(index - 1)?.let { it.top + it.size + gap / 2 }
    }

    /** The gaps between rows, and the space under the last one, belong to the row above. */
    private fun aim() {
        val items = itemsWithRow()
        val row = items.lastOrNull { it.top <= finger }?.let { rows[it.key] }
        target = when {
            row == null -> null
            // Over another meal type of its own day: the type does not change, so nothing does.
            row.slot == home?.slot && row.type != entry?.entryType -> home
            // Over a meal of its own group: takes its place, from whichever side it comes.
            row.slot == home?.slot -> row.entry?.let(::placeOf) ?: PlanDrop(row.slot, 0)
            else -> PlanDrop(row.slot, indexIn(row.slot, items))
        }
    }

    private fun placeOf(meal: MealPlanEntry) = PlanDrop(
        meal.slot,
        rows.values.mapNotNull { it.entry }.filter { it.slot == meal.slot && it.entryType == meal.entryType }.indexOfFirst { it.id == meal.id },
    )

    /** On another day the meal goes above the first one whose middle is under the finger. */
    private fun indexIn(slot: PlanSlot, items: List<LazyListItemInfo>): Int {
        val others = othersIn(slot).map { it.id }
        val shown = items.mapNotNull { item -> others.indexOf(rows[item.key]?.entry?.id).takeIf { it >= 0 }?.let { it to item } }
        return shown.firstOrNull { (_, item) -> item.top + item.size / 2 > finger }?.first
            ?: shown.lastOrNull()?.let { (index, _) -> index + 1 }
            ?: others.size
    }

    /** The meals of the same type already planned in [slot]. */
    private fun othersIn(slot: PlanSlot): List<MealPlanEntry> {
        val carried = entry ?: return emptyList()
        return rows.values.mapNotNull { it.entry }.filter { it.id != carried.id && it.slot == slot && it.entryType == carried.entryType }
    }

    private fun itemsWithRow() = list.layoutInfo.visibleItemsInfo.filter { it.key in rows }

    private val LazyListItemInfo.top get() = (offset - list.layoutInfo.viewportStartOffset).toFloat()
}

/**
 * Long press on a meal, then drag it among the others or to another day. Goes on the list and not on the
 * cards: the card may scroll away, and stop existing, while it is being carried.
 */
@Composable
fun Modifier.planDrag(state: PlanDragState, rows: Map<Any, PlanRow>, onDrop: (MealPlanEntry, PlanDrop) -> Unit): Modifier {
    SideEffect { state.rows = rows }
    val drop by rememberUpdatedState(onDrop)
    val haptics = LocalHapticFeedback.current
    val color = MaterialTheme.colorScheme.primary

    LaunchedEffect(state.target) {
        if (state.leavesHome) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }
    return pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val press = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
            if (!state.pickUp(press.position.y)) return@awaitEachGesture
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            try {
                while (true) {
                    // Before the cards and the list see it: letting go must not open the recipe.
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == press.id } ?: break
                    change.consume()
                    if (!change.pressed) {
                        state.drop()?.let { (entry, place) -> drop(entry, place) }
                        break
                    }
                    state.moveTo(change.position.y, viewConfiguration.touchSlop)
                }
            } finally {
                state.cancel()
            }
        }
    }.drawBehind {
        val side = 8.dp.toPx()
        state.insertionLine(gap = side)?.let { y ->
            drawLine(color, Offset(2 * side, y), Offset(size.width - 2 * side, y), 4.dp.toPx(), StrokeCap.Round)
        }
        val (top, bottom) = state.targetBounds() ?: return@drawBehind
        val place = Offset(side, top)
        val size = Size(size.width - 2 * side, bottom - top + side)
        val corner = CornerRadius(16.dp.toPx())
        drawRoundRect(color, place, size, corner, alpha = 0.12f)
        drawRoundRect(color, place, size, corner, style = Stroke(2.dp.toPx()))
    }
}

/** The meal being carried, just above the finger, and the day it would go to: the finger may hide its title. */
@Composable
fun CarriedMeal(state: PlanDragState, imageUrl: (RecipeSummary) -> String?, modifier: Modifier = Modifier) {
    val entry = state.entry ?: return
    val zone = with(LocalDensity.current) { 72.dp.toPx() }
    val edge by remember(state, zone) { derivedStateOf { state.edge(zone) } }
    LaunchedEffect(state, edge) {
        if (edge != 0f) state.scrollAtEdge(zone, maxPerSecond = zone * 10)
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        shadowElevation = 6.dp,
        modifier = modifier
            .offset { IntOffset(0, (state.finger - (CARRIED_HEIGHT + 12.dp).toPx()).coerceAtLeast(0f).roundToInt()) }
            .height(CARRIED_HEIGHT)
            // The real card is still in the list: screen readers must not find two.
            .clearAndSetSemantics { },
    ) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            MealThumb(entry, entry.recipe?.let(imageUrl), Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)))
            Column(Modifier.padding(horizontal = 12.dp)) {
                Text(
                    entry.recipe?.name ?: entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    (state.target?.slot ?: entry.slot).title(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.inversePrimary,
                    maxLines = 1,
                )
            }
        }
    }
}

private val CARRIED_HEIGHT = 64.dp

@Composable
private fun PlanSlot.title() = if (endDate == null) date.dayTitle() else rangeText(date, endDate)
