/*
 * SaltUI
 * Copyright (C) 2026 Moriafly
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.moriafly.salt.ui.material

import androidx.compose.ui.geometry.MutableRect
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.withSave
import androidx.compose.ui.graphics.withSaveLayer
import kotlin.math.ceil
import kotlin.math.floor

/**
 * A source owns its paths and layer plan. Opacity can animate without changing the partition.
 * Only the outward-rounded bounds affect the plan, never the path or its coverage.
 */
internal class FadingGlassCutouts {
    private class Cutout {
        val path = Path()
        var coverage = 0f
        var bounds = Rect.Zero
    }

    private val cutouts = mutableListOf<Cutout>()
    private val sourcePaint = Paint()
    private val cutoutPaint = Paint().apply { blendMode = BlendMode.DstOut }
    private var count = 0
    private var plannedCount = 0
    private var boundsChanged = false
    private var combinedBounds = Rect.Zero
    private var splitLayers = emptyList<Rect>()

    fun clear() {
        count = 0
    }

    // A clipped or detached surface leaves this slot available to the next path.
    fun nextPath(): Path {
        if (count == cutouts.size) {
            cutouts.add(Cutout())
        }
        return cutouts[count].path
    }

    fun add(
        pathBounds: Rect,
        coverage: Float
    ) {
        if (pathBounds.isEmpty || !pathBounds.isFinite) {
            return
        }

        val cutout = cutouts[count]
        count++
        cutout.coverage = coverage
        val left = floor(pathBounds.left)
        val top = floor(pathBounds.top)
        val right = ceil(pathBounds.right)
        val bottom = ceil(pathBounds.bottom)
        val previous = cutout.bounds
        if (previous.left != left || previous.top != top ||
            previous.right != right || previous.bottom != bottom
        ) {
            cutout.bounds = Rect(left, top, right, bottom)
            boundsChanged = true
        }
    }

    private fun updateLayers() {
        val sameCount = count == plannedCount
        if (sameCount && !boundsChanged) {
            return
        }

        val wasSplit = sameCount && splitLayers.isNotEmpty()
        combinedBounds = calculateCombinedBounds()
        splitLayers = if (count == 1) emptyList() else partitionCutouts(wasSplit)
        boundsChanged = false
        plannedCount = count
    }

    private fun calculateCombinedBounds(): Rect {
        val first = cutouts[0].bounds
        if (count == 1) {
            return first
        }

        var left = first.left
        var top = first.top
        var right = first.right
        var bottom = first.bottom
        for (index in 1 until count) {
            val bounds = cutouts[index].bounds
            left = minOf(left, bounds.left)
            top = minOf(top, bounds.top)
            right = maxOf(right, bounds.right)
            bottom = maxOf(bottom, bounds.bottom)
        }
        return Rect(left, top, right, bottom)
    }

    private fun partitionCutouts(wasSplit: Boolean): List<Rect> {
        // A lower threshold for an existing split avoids toggling as the cutouts move.
        val area = combinedBounds.area
        val requiredSaving = if (wasSplit) {
            maxOf(KEEP_SPLIT_PIXELS, area * KEEP_SPLIT_FRACTION)
        } else {
            maxOf(START_SPLIT_PIXELS, area * START_SPLIT_FRACTION)
        }
        if (area <= requiredSaving) {
            return emptyList()
        }

        // The common two-surface transition needs no sorting or search.
        if (count == 2) {
            val first = cutouts[0].bounds
            val second = cutouts[1].bounds
            val separated = first.right < second.left || second.right < first.left ||
                first.bottom < second.top || second.bottom < first.top
            val saving = area - first.area - second.area
            return if (separated && saving >= requiredSaving) {
                listOf(first, second)
            } else {
                emptyList()
            }
        }

        val cutoutBounds = List(count) { cutouts[it].bounds }
        return CutoutPartition(cutoutBounds).split(
            bounds = combinedBounds,
            requiredSaving = requiredSaving
        )
    }

    inline fun draw(
        canvas: Canvas,
        canSplit: () -> Boolean,
        drawSource: () -> Unit
    ) {
        if (count == 0) {
            plannedCount = 0
            drawSource()
            return
        }

        updateLayers()
        val split = splitLayers.isNotEmpty() && canSplit()

        // Exclude all regions together so translucent pixels outside are composited once.
        canvas.withSave {
            forEachLayer(split) { layer ->
                canvas.clipRect(layer, ClipOp.Difference)
            }
            drawSource()
        }
        forEachLayer(split) { layer ->
            canvas.withSaveLayer(layer, sourcePaint) {
                canvas.clipRect(layer)
                drawSource()
                erase(
                    canvas = canvas,
                    region = if (split) layer else null
                )
            }
        }
    }

    private inline fun forEachLayer(
        split: Boolean,
        visit: (Rect) -> Unit
    ) {
        val layerCount = if (split) splitLayers.size else 1
        for (index in 0 until layerCount) {
            visit(if (split) splitLayers[index] else combinedBounds)
        }
    }

    private fun erase(
        canvas: Canvas,
        region: Rect?
    ) {
        for (index in 0 until count) {
            val cutout = cutouts[index]
            if (region == null || region.overlaps(cutout.bounds)) {
                cutoutPaint.alpha = cutout.coverage
                canvas.drawPath(cutout.path, cutoutPaint)
            }
        }
    }

    private companion object {
        const val START_SPLIT_PIXELS = 400_000f
        const val START_SPLIT_FRACTION = 0.25f
        const val KEEP_SPLIT_PIXELS = 300_000f
        const val KEEP_SPLIT_FRACTION = 0.20f
    }
}

private val Rect.area: Float get() = width * height

/**
 * Try every clear horizontal and vertical cut. Each side can independently split again,
 * including across the other axis. This bounds source replays to four layers plus the exterior.
 * A cut must leave a gap after pixel alignment, so touching and overlapping paths stay together.
 */
private class CutoutPartition(
    cutoutBounds: List<Rect>
) {
    private val byLeft = cutoutBounds.sortedBy { it.left }
    private val byTop = cutoutBounds.sortedBy { it.top }
    private val childSweep = Sweep(
        byLeft = byLeft,
        byTop = byTop
    )

    // Each side of the first cut can stay whole or be split once more.
    private class SidePlan(
        val first: Rect,
        val second: Rect? = null
    ) {
        val cost = if (second == null) first.area else first.area + second.area + REPLAY_PIXELS

        // A tie with an unsplit layer should never trigger an extra replay.
        val largestSplitArea = if (second == null) 0f else maxOf(first.area, second.area)
    }

    fun split(
        bounds: Rect,
        requiredSaving: Float
    ): List<Rect> {
        // The threshold covers the first replay. Each side pays for its own extra replay.
        val maxCost = bounds.area - requiredSaving
        var bestCost = Float.POSITIVE_INFINITY
        var bestLayers = emptyList<Rect>()
        forEachFirstSplit(bounds) { first, second ->
            val firstPlan = planSide(first)
            val secondPlan = planSide(second)
            val cost = firstPlan.cost + secondPlan.cost
            if (cost <= maxCost && cost < bestCost) {
                bestCost = cost
                bestLayers = listOfNotNull(
                    firstPlan.first,
                    firstPlan.second,
                    secondPlan.first,
                    secondPlan.second
                )
            }
        }
        return bestLayers
    }

    private inline fun forEachFirstSplit(
        bounds: Rect,
        visit: (Rect, Rect) -> Unit
    ) {
        // Limit quadratic lookahead to small sets. For larger sets refine only the
        // best first cut, keeping the search linear after sorting.
        if (byLeft.size > MAX_LOOKAHEAD_CUTOUTS) {
            val plan = planSide(bounds)
            val second = plan.second ?: return
            visit(plan.first, second)
            return
        }

        val firstSweep = Sweep(
            byLeft = byLeft,
            byTop = byTop
        )
        firstSweep.forEachSplit(bounds) { first, second ->
            visit(first.toRect(), second.toRect())
        }
    }

    private fun planSide(bounds: Rect): SidePlan {
        var best = SidePlan(bounds)
        if (bounds.area <= REPLAY_PIXELS) {
            return best
        }

        // Equal savings are common in a grid. Prefer a balanced cut so that both
        // sides can still be refined when only one first cut will be considered.
        childSweep.forEachSplit(bounds) { first, second ->
            val firstArea = first.width * first.height
            val secondArea = second.width * second.height
            val cost = firstArea + secondArea + REPLAY_PIXELS
            val moreBalanced = cost == best.cost &&
                maxOf(firstArea, secondArea) < best.largestSplitArea
            if (cost < best.cost || moreBalanced) {
                best = SidePlan(
                    first = first.toRect(),
                    second = second.toRect()
                )
            }
        }
        return best
    }

    // Both sort orders remain valid inside every subregion. Each sweep reuses its
    // scratch bounds, so callers must copy any rectangles they keep after the visit.
    private class Sweep(
        private val byLeft: List<Rect>,
        private val byTop: List<Rect>
    ) {
        private val prefix = MutableRect(0f, 0f, 0f, 0f)
        private val suffix = Array(byLeft.size) { MutableRect(0f, 0f, 0f, 0f) }
        private val inside = ArrayList<Rect>(byLeft.size)

        inline fun forEachSplit(
            bounds: Rect,
            visit: (MutableRect, MutableRect) -> Unit
        ) {
            for (axis in 0..1) {
                val verticalCut = axis == 0
                val ordered = if (verticalCut) byLeft else byTop
                inside.clear()
                ordered.filterTo(inside) { bounds.overlaps(it) }
                if (inside.size < 2) {
                    continue
                }

                // Precompute the far side of every gap, then grow the near side in order.
                suffix[inside.lastIndex].setTo(inside.last())
                for (index in inside.lastIndex - 1 downTo 1) {
                    suffix[index].include(
                        rect = inside[index],
                        previous = suffix[index + 1]
                    )
                }
                prefix.setTo(inside.first())
                for (index in 1 until inside.size) {
                    val other = suffix[index]
                    val separated = if (verticalCut) {
                        prefix.right < other.left
                    } else {
                        prefix.bottom < other.top
                    }
                    if (separated) {
                        visit(prefix, other)
                    }
                    prefix.include(inside[index])
                }
            }
        }

        private fun MutableRect.setTo(rect: Rect) {
            set(rect.left, rect.top, rect.right, rect.bottom)
        }

        private fun MutableRect.include(
            rect: Rect,
            previous: MutableRect = this
        ) {
            set(
                minOf(rect.left, previous.left),
                minOf(rect.top, previous.top),
                maxOf(rect.right, previous.right),
                maxOf(rect.bottom, previous.bottom)
            )
        }
    }

    private companion object {
        // Approximate area needed to offset an extra source replay in Android benchmarks.
        const val REPLAY_PIXELS = 200_000f
        const val MAX_LOOKAHEAD_CUTOUTS = 16
    }
}
