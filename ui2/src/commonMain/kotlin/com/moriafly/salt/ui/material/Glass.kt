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

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isFinite
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.withSave
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.UnplacedAwareModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.node.traverseAncestors
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.moriafly.salt.core.os.OS
import com.moriafly.salt.ui.SaltTheme
import com.moriafly.salt.ui.UnstableSaltUiApi
import com.moriafly.salt.ui.thenIf
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeSourceRetention.ClearWhenUnavailable
import dev.chrisbanes.haze.HazeSourceSelection.All
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.hazeGlass
import dev.chrisbanes.haze.hazeSource
import kotlin.jvm.JvmSynthetic
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Appearance used by [glass].
 */
@UnstableSaltUiApi
@Immutable
sealed interface GlassEffect {
    /**
     * Draws the color for the current theme with its supplied alpha.
     * The default opaque colors match Regular over the default theme backgrounds.
     * An opaque fill cuts out its footprint from the selected source.
     */
    data class Solid(
        val lightColor: Color = GlassStyles.SolidLightColor,
        val darkColor: Color = GlassStyles.SolidDarkColor
    ) : GlassEffect

    /**
     * Blurs the source and applies the default [Regular] palette as a translucent tint.
     */
    data object Blur : GlassEffect

    /**
     * Draws glass with a background and tint selected for the current theme.
     *
     * [lightColor] and [darkColor] fill behind the captured content with their own alpha.
     * The default fills give the underlying background a similar tone whether it is captured
     * or shows through a translucent part of the source.
     * [lightTint] and [darkTint] color the refracted content, including opaque pixels.
     * Use [Color.Transparent] as a tint to disable that theme's coloring.
     */
    data class Regular(
        val lightColor: Color = GlassStyles.RegularLightBackdrop,
        val darkColor: Color = GlassStyles.RegularDarkBackdrop,
        val lightTint: Color = GlassStyles.RegularLightTint,
        val darkTint: Color = GlassStyles.RegularDarkTint
    ) : GlassEffect

    /**
     * Draws glass with a transparent base and a rim highlight.
     * Refraction, blur, and Haze's default chroma adjustment affect the sampled content.
     */
    data object Transparent : GlassEffect
}

/**
 * The default glass appearance for the current composition.
 */
@UnstableSaltUiApi
val LocalGlassEffect = staticCompositionLocalOf<GlassEffect> { GlassEffect.Regular() }

/**
 * Connects explicitly marked source content to glass surfaces.
 * Multiple composables can share the same source.
 */
@UnstableSaltUiApi
@Stable
class GlassSource internal constructor() {
    @get:JvmSynthetic
    internal val hazeState = HazeState()

    @get:JvmSynthetic
    internal val hazeInput = HazeInput.Sources(hazeState)

    internal var exactWindowCutout = false

    private val surfaces = mutableStateListOf<GlassSurface>()
    private val fadingLayers by derivedStateOf(structuralEqualityPolicy()) {
        if (surfaces.none { it.bounds != null && !it.properties.useWindowCoordinates }) {
            return@derivedStateOf emptyMap()
        }

        GlassLayerOpacity.revision
        var layersBySurface: MutableMap<GlassSurface, List<FadingGlassLayer>>? = null
        for (surface in surfaces) {
            val bounds = surface.bounds ?: continue
            if (surface.properties.useWindowCoordinates) continue

            val layers = GlassLayerOpacity.findFadingLayers(bounds.coordinates)
            if (layers.isNotEmpty()) {
                if (layersBySurface == null) {
                    layersBySurface = mutableMapOf()
                }
                layersBySurface[surface] = layers
            }
        }
        layersBySurface.orEmpty()
    }

    @Composable
    internal fun windowCutout(shape: Shape): Modifier = cutout(
        shape = shape,
        useWindowCoordinates = true,
        selection = null
    )

    @Composable
    private fun cutout(
        shape: Shape,
        useWindowCoordinates: Boolean,
        selection: Selection?
    ): Modifier = SurfaceElement(
        source = this,
        shape = shape,
        density = LocalDensity.current,
        layoutDirection = LocalLayoutDirection.current,
        useWindowCoordinates = useWindowCoordinates,
        selection = selection
    )

    internal class Selection(
        private val source: GlassSource,
        private val sourceKeys: Set<Any>?
    ) {
        private var ancestors by mutableStateOf(emptyList<SourceNode>())

        val input = if (sourceKeys != null) {
            source.hazeInput.copy(
                selection = All.where { includes(it.key) },
                retention = ClearWhenUnavailable
            )
        } else {
            source.hazeInput
        }

        @Composable
        fun cutout(shape: Shape): Modifier {
            if (sourceKeys?.isEmpty() == true) {
                return Modifier
            }
            return source.cutout(
                shape = shape,
                useWindowCoordinates = false,
                selection = takeIf { sourceKeys != null }
            )
        }

        fun trackAncestors(): Modifier =
            if (sourceKeys.isNullOrEmpty()) Modifier else SelectionElement(this)

        private fun updateAncestors(node: Modifier.Node) {
            ancestors = buildList {
                node.traverseAncestors(SourceNodeKey) { ancestor ->
                    add(ancestor as SourceNode)
                    true
                }
            }
        }

        fun includes(key: Any?): Boolean = key != null && sourceKeys?.contains(key) == true &&
            ancestors.none {
                it.registration.source === source && it.registration.key == key
            }

        private data class SelectionElement(
            val selection: Selection
        ) : ModifierNodeElement<SelectionNode>() {
            override fun create() = SelectionNode(selection)

            override fun update(node: SelectionNode) = node.update(selection)
        }

        private class SelectionNode(
            private var selection: Selection
        ) : Modifier.Node(),
            LayoutAwareModifierNode {
            override fun onAttach() = selection.updateAncestors(this)

            override fun onPlaced(coordinates: LayoutCoordinates) = selection.updateAncestors(this)

            override fun onDetach() {
                selection.ancestors = emptyList()
            }

            fun update(selection: Selection) {
                this.selection = selection
                if (isAttached) selection.updateAncestors(this)
            }
        }
    }

    private object SourceNodeKey

    private class GlassSurface(
        properties: SurfaceElement
    ) {
        var properties by mutableStateOf(properties)
        var bounds by mutableStateOf<SurfaceBounds?>(null)

        val opaqueCutout = Cutout(this, 1f)
    }

    private data class Cutout(
        val surface: GlassSurface,
        val coverage: Float
    )

    private data class SurfaceBounds(
        val coordinates: LayoutCoordinates,
        val root: LayoutCoordinates,
        val size: IntSize,
        val origin: Offset,
        val topRight: Offset,
        val bottomLeft: Offset,
        val bottomRight: Offset
    ) {
        val widthInRoot = (topRight - origin).getDistance()
        val heightInRoot = (bottomLeft - origin).getDistance()

        // LayoutCoordinates can mutate without changing identity, so retain transformed corners
        // to detect position and transform changes.
        constructor(coordinates: LayoutCoordinates) : this(
            coordinates = coordinates,
            root = coordinates.findRootCoordinates(),
            size = coordinates.size,
            origin = coordinates.localToRoot(Offset.Zero),
            topRight = coordinates.localToRoot(Offset(coordinates.size.width.toFloat(), 0f)),
            bottomLeft = coordinates.localToRoot(Offset(0f, coordinates.size.height.toFloat())),
            bottomRight = coordinates.localToRoot(
                Offset(coordinates.size.width.toFloat(), coordinates.size.height.toFloat())
            )
        )
    }

    internal data class SourceElement(
        val source: GlassSource,
        val key: Any?
    ) : ModifierNodeElement<SourceNode>() {
        override fun create() = SourceNode(this)

        override fun update(node: SourceNode) {
            node.registration = this
        }

        override fun InspectorInfo.inspectableProperties() {
            name = "glassSource"
        }
    }

    internal class SourceNode(
        registration: SourceElement
    ) : Modifier.Node(),
        DrawModifierNode,
        LayoutAwareModifierNode,
        GlobalPositionAwareModifierNode,
        TraversableNode,
        UnplacedAwareModifierNode {
        override val traverseKey: Any = SourceNodeKey
        var registration by mutableStateOf(registration)
        private var coordinates by mutableStateOf<LayoutCoordinates?>(null)
        private val cutouts by derivedStateOf(structuralEqualityPolicy()) {
            val sourceCoordinates = coordinates ?: return@derivedStateOf emptyList()
            val sourceKey = registration.key
            val source = registration.source
            val fadingLayers = source.fadingLayers
            source.surfaces.mapNotNull { surface ->
                val selection = surface.properties.selection
                if (surface.bounds == null || selection?.includes(sourceKey) == false) {
                    return@mapNotNull null
                }

                val coverage = fadingLayers[surface]?.cutoutCoverageOver(sourceCoordinates) ?: 1f
                when (coverage) {
                    1f -> surface.opaqueCutout
                    0f -> null
                    else -> Cutout(surface, coverage)
                }
            }
        }
        private val transform = Matrix()
        private val shapePath = Path()
        private val visiblePath = Path()
        private val fadingCutouts = mutableListOf<FadingCutout>()
        private val sourcePaint = Paint()
        private val cutoutPaint = Paint().apply {
            blendMode = BlendMode.DstOut
        }

        override fun onPlaced(coordinates: LayoutCoordinates) {
            this.coordinates = coordinates
            invalidateDraw()
        }

        override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
            this.coordinates = coordinates
            invalidateDraw()
        }

        override fun onUnplaced() {
            coordinates = null
        }

        override fun onDetach() {
            coordinates = null
        }

        override fun ContentDrawScope.draw() {
            val sourceCoordinates = coordinates
            val activeCutouts = cutouts
            if (sourceCoordinates == null || !sourceCoordinates.isAttached ||
                activeCutouts.isEmpty()
            ) {
                drawContent()
                return
            }

            val root = sourceCoordinates.findRootCoordinates()
            val canvas = drawContext.canvas
            canvas.withSave {
                var fadingCount = 0
                var fadingBounds = Rect.Zero
                for (cutout in activeCutouts) {
                    val fadingCutout = if (cutout.coverage < 1f) {
                        fadingCutouts.getOrNull(fadingCount)
                            ?: FadingCutout().also(fadingCutouts::add)
                    } else {
                        null
                    }
                    val path = fadingCutout?.path ?: shapePath
                    val bounds = buildCutoutPath(
                        surface = cutout.surface,
                        sourceCoordinates = sourceCoordinates,
                        sourceRoot = root,
                        sourceSize = size,
                        path = path
                    ) ?: continue

                    if (fadingCutout == null) {
                        canvas.clipPath(path, ClipOp.Difference)
                        continue
                    }

                    fadingCutout.coverage = cutout.coverage
                    fadingCount++
                    fadingBounds = if (fadingBounds.isEmpty) {
                        bounds
                    } else {
                        Rect(
                            left = minOf(fadingBounds.left, bounds.left),
                            top = minOf(fadingBounds.top, bounds.top),
                            right = maxOf(fadingBounds.right, bounds.right),
                            bottom = maxOf(fadingBounds.bottom, bounds.bottom)
                        )
                    }
                }

                if (fadingBounds.isEmpty) {
                    drawContent()
                } else {
                    drawFadingCutouts(bounds = fadingBounds, count = fadingCount)
                }
            }
        }

        private fun ContentDrawScope.drawFadingCutouts(
            bounds: Rect,
            count: Int
        ) {
            val canvas = drawContext.canvas
            // Align the two draws at integer bounds to keep the split clear of the cutout.
            val layerBounds = Rect(
                left = floor(bounds.left),
                top = floor(bounds.top),
                right = ceil(bounds.right),
                bottom = ceil(bounds.bottom)
            )
            canvas.withSave {
                canvas.clipRect(layerBounds, ClipOp.Difference)
                drawContent()
            }
            canvas.withSaveLayer(layerBounds, sourcePaint) {
                canvas.clipRect(layerBounds)
                drawContent()
                for (index in 0 until count) {
                    val cutout = fadingCutouts[index]
                    cutoutPaint.alpha = cutout.coverage
                    canvas.drawPath(cutout.path, cutoutPaint)
                }
            }
        }

        private fun buildCutoutPath(
            surface: GlassSurface,
            sourceCoordinates: LayoutCoordinates,
            sourceRoot: LayoutCoordinates,
            sourceSize: Size,
            path: Path
        ): Rect? {
            val properties = surface.properties

            val bounds = surface.bounds ?: return null
            val surfaceCoordinates = bounds.coordinates
            val surfaceSize = bounds.size.toSize()
            if (!surfaceCoordinates.isAttached || surfaceSize.isEmpty()) {
                return null
            }

            val rootWidth = bounds.widthInRoot
            val rootHeight = bounds.heightInRoot
            val exact = properties.useWindowCoordinates && registration.source.exactWindowCutout
            val edgeOverlap = if (exact) 0f else CutoutEdgeOverlapPx
            if (minOf(rootWidth, rootHeight) <= edgeOverlap * 2f ||
                !maxOf(rootWidth, rootHeight).isFinite()
            ) {
                return null
            }
            val insetX = edgeOverlap / rootWidth
            val insetY = edgeOverlap / rootHeight

            transform.reset()
            val visibleBounds = when {
                bounds.root === sourceRoot -> {
                    sourceCoordinates.transformFrom(surfaceCoordinates, transform)
                    sourceCoordinates.localBoundingBoxOf(
                        sourceCoordinates = surfaceCoordinates,
                        clipBounds = true
                    )
                }

                properties.useWindowCoordinates &&
                    sourceCoordinates.transformFromWindow(surfaceCoordinates) -> {
                    Rect(
                        offset = Offset.Zero,
                        size = sourceSize
                    )
                }

                else -> return null
            }
            if (visibleBounds.isEmpty) {
                return null
            }
            transform.translate(insetX * surfaceSize.width, insetY * surfaceSize.height)
            transform.scale(x = 1f - 2f * insetX, y = 1f - 2f * insetY)

            val outline = properties.shape.createOutline(
                size = surfaceSize,
                layoutDirection = properties.layoutDirection,
                density = properties.density
            )
            path.reset()
            path.fillType = PathFillType.NonZero
            path.addOutline(outline)
            path.transform(transform)

            val shapeBounds = path.getBounds()
            val fullyVisible = shapeBounds.left >= visibleBounds.left &&
                shapeBounds.top >= visibleBounds.top &&
                shapeBounds.right <= visibleBounds.right &&
                shapeBounds.bottom <= visibleBounds.bottom
            if (exact || fullyVisible) {
                return shapeBounds
            }

            visiblePath.reset()
            visiblePath.addRect(visibleBounds)
            if (!path.op(path, visiblePath, PathOperation.Intersect)) {
                return null
            }
            return path.getBounds()
        }

        // Same-canvas popups have their own layout roots but use the same window coordinates.
        private fun LayoutCoordinates.transformFromWindow(coordinates: LayoutCoordinates): Boolean {
            val origin = windowToLocal(coordinates.localToWindow(Offset.Zero))
            val horizontal = windowToLocal(coordinates.localToWindow(Offset(1f, 0f))) - origin
            val vertical = windowToLocal(coordinates.localToWindow(Offset(0f, 1f))) - origin
            if (!origin.isFinite || !horizontal.isFinite || !vertical.isFinite) {
                return false
            }

            transform[0, 0] = horizontal.x
            transform[0, 1] = horizontal.y
            transform[1, 0] = vertical.x
            transform[1, 1] = vertical.y
            transform[3, 0] = origin.x
            transform[3, 1] = origin.y
            return true
        }

        private class FadingCutout {
            val path = Path()
            var coverage = 0f
        }

        private companion object {
            // Keep source pixels under the antialiased edge, measured in root pixels.
            @Suppress("ConstPropertyName")
            private const val CutoutEdgeOverlapPx = 2.5f
        }
    }

    private data class SurfaceElement(
        val source: GlassSource,
        val shape: Shape,
        val density: Density,
        val layoutDirection: LayoutDirection,
        val useWindowCoordinates: Boolean,
        val selection: Selection?
    ) : ModifierNodeElement<SurfaceNode>() {
        override fun create(): SurfaceNode =
            if (useWindowCoordinates) WindowSurfaceNode(this) else SurfaceNode(this)

        override fun update(node: SurfaceNode) {
            node.update(this)
        }

        override fun InspectorInfo.inspectableProperties() {
            name = "glass"
        }
    }

    private open class SurfaceNode(
        properties: SurfaceElement
    ) : Modifier.Node(),
        LayoutAwareModifierNode,
        GlobalPositionAwareModifierNode,
        UnplacedAwareModifierNode {
        private val surface = GlassSurface(properties)
        private var layerObserver: AutoCloseable? = null
        protected val hasBounds: Boolean get() = surface.bounds != null

        override fun onAttach() {
            surface.properties.source.surfaces.add(surface)
        }

        override fun onPlaced(coordinates: LayoutCoordinates) {
            if (layerObserver == null && !surface.properties.useWindowCoordinates) {
                layerObserver = GlassLayerOpacity.observe()
            }
            // Global positioning refreshes the transformed bounds after placement.
            if (surface.bounds?.coordinates !== coordinates) {
                updateBounds(coordinates)
            }
        }

        override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
            updateBounds(coordinates)
        }

        protected open fun updateBounds(coordinates: LayoutCoordinates) {
            surface.bounds = SurfaceBounds(coordinates)
        }

        override fun onUnplaced() {
            layerObserver?.close()
            layerObserver = null
            surface.bounds = null
        }

        override fun onDetach() {
            onUnplaced()
            surface.properties.source.surfaces.remove(surface)
        }

        fun update(properties: SurfaceElement) {
            val previousSource = surface.properties.source
            if (isAttached && previousSource !== properties.source) {
                previousSource.surfaces.remove(surface)
                properties.source.surfaces.add(surface)
            }
            surface.properties = properties
        }
    }

    private class WindowSurfaceNode(
        properties: SurfaceElement
    ) : SurfaceNode(properties),
        DrawModifierNode {
        override fun updateBounds(coordinates: LayoutCoordinates) {
            if (hasBounds) {
                super.updateBounds(coordinates)
            }
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            // The popup can be placed before it draws. Until then, keep the host intact.
            if (!hasBounds) {
                val coordinates = requireLayoutCoordinates()
                Snapshot.global { super.updateBounds(coordinates) }
            }
        }
    }
}

/**
 * Remembers a source that can be shared between source content and glass surfaces.
 */
@UnstableSaltUiApi
@Composable
fun rememberGlassSource(): GlassSource = remember { GlassSource() }

/**
 * Marks this content as input for glass surfaces using the same [source].
 *
 * One [source] can mark multiple composables, each captured separately. Place the source content
 * behind its glass surfaces so automatic clipping matches the intended stacking order.
 *
 * @param key An optional layer identifier for explicit selection by [glass]. Non-null keys must be
 * stable and unique among active layers of this [source]. A null key leaves the layer unnamed.
 */
@UnstableSaltUiApi
fun Modifier.glassSource(
    source: GlassSource,
    key: Any? = null
): Modifier = this
    // Keep the clip outside hazeSource so Haze records the complete content.
    .then(
        GlassSource.SourceElement(
            source = source,
            key = key
        )
    )
    // Isolate clip-only redraws from unchanged source content.
    .graphicsLayer()
    .hazeSource(
        state = source.hazeState,
        key = key
    )

@Deprecated("Binary compatibility with the unkeyed overload", level = DeprecationLevel.HIDDEN)
@UnstableSaltUiApi
fun Modifier.glassSource(source: GlassSource): Modifier = glassSource(
    source = source,
    key = null
)

/**
 * Draws glass using content explicitly marked with [glassSource] and the same [source].
 * Unmarked content behind translucent source pixels can remain visible, but is not blurred.
 * [effect] selects a solid color, blur, regular glass or glass without an added color. It defaults
 * to [SaltTheme.glassEffect]. Its colors and glass appearance follow the light or dark
 * [SaltTheme.configs]. [interactionState] can be shared with other content to follow the surface.
 * Add click handling separately.
 *
 * Effects that sample source content clip it beneath the surface in the same Compose hierarchy
 * while retaining it as input. An opaque [GlassEffect.Solid] fill clips the selected source
 * without sampling it. A translucent Solid fill draws over the source.
 * Sources should be drawn before their glass surfaces.
 * On Android below 13, transparent glass leaves the original source visible during fallback.
 * The cutout fades with graphics layer opacity driven by Compose state.
 * Ancestor clipping is tracked using rectangular layout bounds.
 * The content and source cutout follow the pressed material as it scales and moves, while the
 * content's hit region remains at its original layout position. The press ends when another
 * gesture, such as scrolling, claims the pointer movement, unless this surface claims the drag
 * first using [consumeDrag].
 *
 * @param sourceKeys Keys of the layers to sample and clip. Selection ignores key order and skips
 * layers that contain this surface. An empty set selects no layers. Null uses automatic selection.
 * @param consumeDrag Whether to claim a drag that starts on this surface once the pointer moves
 * past gesture slop. The glass keeps tracking that pointer until release or cancellation.
 * @param shadow Drop shadow preset drawn outside the glass shape. Defaults to [GlassShadow.Medium].
 * @param refreshPolicy Controls background refresh independently of [effect]. Solid fills ignore it.
 */
@UnstableSaltUiApi
@Composable
fun Modifier.glass(
    source: GlassSource,
    shape: RoundedCornerShape = CircleShape,
    effect: GlassEffect = SaltTheme.glassEffect,
    interactionState: GlassInteractionState = rememberGlassInteractionState(),
    sourceKeys: Set<Any>? = null,
    consumeDrag: Boolean = false,
    shadow: GlassShadow = GlassShadow.Medium,
    refreshPolicy: GlassRefreshPolicy = GlassRefreshPolicy.Realtime
): Modifier = this
    .glassPointerInput(
        interaction = interactionState,
        consumeDrag = consumeDrag
    )
    // Move the material, shadow, and automatically tracked source cutout together.
    .graphicsLayer {
        scaleX = interactionState.scale
        scaleY = interactionState.scale
        transformOrigin = interactionState.transformOrigin(size)
        translationX = interactionState.translation.x
        translationY = interactionState.translation.y
    }
    .glassShadow(shape = shape, shadow = shadow)
    // The glass cutout, when needed, observes the material's transform here.
    .glassMaterial(
        source = source,
        sourceKeys = sourceKeys,
        shape = shape,
        effect = effect,
        refreshPolicy = refreshPolicy,
        interactionState = interactionState
    )
    // Undo the material transform for the content's hit testing.
    .graphicsLayer {
        val inverseScale = 1f / interactionState.scale
        scaleX = inverseScale
        scaleY = inverseScale
        transformOrigin = interactionState.transformOrigin(size)
        translationX = -interactionState.translation.x * inverseScale
        translationY = -interactionState.translation.y * inverseScale
    }
    // Reapply the transform to content drawing without changing its hit region.
    .drawGlassInteraction(interactionState)

@Deprecated("Binary compatibility before glass refresh policies", level = DeprecationLevel.HIDDEN)
@UnstableSaltUiApi
@Composable
fun Modifier.glass(
    source: GlassSource,
    shape: RoundedCornerShape = CircleShape,
    effect: GlassEffect = SaltTheme.glassEffect,
    interactionState: GlassInteractionState = rememberGlassInteractionState(),
    sourceKeys: Set<Any>? = null,
    consumeDrag: Boolean = false,
    shadow: GlassShadow = GlassShadow.Medium
): Modifier = glass(
    source = source,
    shape = shape,
    effect = effect,
    interactionState = interactionState,
    sourceKeys = sourceKeys,
    consumeDrag = consumeDrag,
    shadow = shadow,
    refreshPolicy = GlassRefreshPolicy.Realtime
)

@Deprecated("Binary compatibility before glass shadows", level = DeprecationLevel.HIDDEN)
@UnstableSaltUiApi
@Composable
fun Modifier.glass(
    source: GlassSource,
    shape: RoundedCornerShape = CircleShape,
    effect: GlassEffect = SaltTheme.glassEffect,
    interactionState: GlassInteractionState = rememberGlassInteractionState(),
    sourceKeys: Set<Any>? = null,
    consumeDrag: Boolean = false
): Modifier = glass(
    source = source,
    shape = shape,
    effect = effect,
    interactionState = interactionState,
    sourceKeys = sourceKeys,
    consumeDrag = consumeDrag,
    shadow = GlassShadow.Medium
)

@Deprecated("Binary compatibility with the keyed overload", level = DeprecationLevel.HIDDEN)
@UnstableSaltUiApi
@Composable
fun Modifier.glass(
    source: GlassSource,
    shape: RoundedCornerShape = CircleShape,
    effect: GlassEffect = SaltTheme.glassEffect,
    interactionState: GlassInteractionState = rememberGlassInteractionState(),
    sourceKeys: Set<Any>? = null
): Modifier = glass(
    source = source,
    shape = shape,
    effect = effect,
    interactionState = interactionState,
    sourceKeys = sourceKeys,
    consumeDrag = false
)

@Deprecated("Binary compatibility with the unkeyed overload", level = DeprecationLevel.HIDDEN)
@UnstableSaltUiApi
@Composable
fun Modifier.glass(
    source: GlassSource,
    shape: RoundedCornerShape = CircleShape,
    effect: GlassEffect = SaltTheme.glassEffect,
    interactionState: GlassInteractionState = rememberGlassInteractionState()
): Modifier = glass(
    source = source,
    shape = shape,
    effect = effect,
    interactionState = interactionState,
    sourceKeys = null
)

@OptIn(UnstableSaltUiApi::class)
@Composable
private fun Modifier.glassMaterial(
    source: GlassSource,
    sourceKeys: Set<Any>?,
    shape: RoundedCornerShape,
    effect: GlassEffect,
    refreshPolicy: GlassRefreshPolicy,
    interactionState: GlassInteractionState
): Modifier {
    val isDarkTheme = SaltTheme.configs.isDarkTheme
    val keys = sourceKeys?.toSet()
    return composed {
        val selection = remember(source, keys) {
            GlassSource.Selection(
                source = source,
                sourceKeys = keys
            )
        }
        when (effect) {
            is GlassEffect.Solid -> {
                val color = if (isDarkTheme) effect.darkColor else effect.lightColor
                this
                    .thenIf(color.alpha == 1f) {
                        then(selection.trackAncestors())
                            .then(selection.cutout(shape))
                    }
                    .background(
                        color = color,
                        shape = shape
                    )
                    .glassRimHighlight(
                        shape = shape,
                        isDarkTheme = isDarkTheme
                    )
            }
            GlassEffect.Blur -> {
                val os = OS.current
                val surface = if (os is OS.Android && os.versionSdk < OS.Android.ANDROID_12) {
                    background(
                        color = SaltTheme.colors.subBackground,
                        shape = shape
                    )
                } else {
                    val style = remember { GlassStyles.blur() }
                    val backdropColor = if (isDarkTheme) {
                        GlassStyles.RegularDarkBackdrop
                    } else {
                        GlassStyles.RegularLightBackdrop
                    }
                    then(selection.trackAncestors())
                        .then(selection.cutout(shape))
                        .clip(shape)
                        .sampleGlass(
                            refreshPolicy = refreshPolicy,
                            selection = selection,
                            shape = shape,
                            style = style
                        ) {
                            hazeBlur(input = selection.input, style = style)
                        }
                        // Cover both sampled and uncovered pixels with the same tint.
                        .background(backdropColor)
                }
                surface.glassRimHighlight(
                    shape = shape,
                    isDarkTheme = isDarkTheme
                )
            }
            is GlassEffect.Regular -> {
                val backgroundColor = if (isDarkTheme) effect.darkColor else effect.lightColor
                val tintColor = if (isDarkTheme) effect.darkTint else effect.lightTint
                val rim = if (isDarkTheme) {
                    val density = LocalDensity.current
                    val direction = LocalLayoutDirection.current
                    remember(shape, density, direction) { DarkGlassRim(shape, density, direction) }
                } else {
                    null
                }
                val glassStyle = remember(shape, effect, isDarkTheme, rim) {
                    GlassStyles.regularSurface(isDarkTheme).then {
                        shape(shape)
                        backgroundColor(backgroundColor)
                        tint(tintColor)
                        if (rim?.replacesHighlight == true) {
                            rimHighlight(intensity = 0f, width = 0.dp, sides = 0f)
                        }
                    }
                }
                val surface = if (rim == null) this else darkGlassRim(rim)
                surface.refractiveGlass(
                    selection = selection,
                    refreshPolicy = refreshPolicy,
                    shape = shape,
                    glassStyle = glassStyle,
                    isBackgroundFullyTransparent = backgroundColor.alpha == 0f,
                    interactionState = interactionState,
                    isDarkTheme = isDarkTheme
                )
            }
            GlassEffect.Transparent -> {
                val glassStyle = remember(shape, isDarkTheme) {
                    GlassStyles.transparent(isDarkTheme).then {
                        shape(shape)
                        backgroundColor(Color.Transparent)
                    }
                }
                refractiveGlass(
                    selection = selection,
                    refreshPolicy = refreshPolicy,
                    shape = shape,
                    glassStyle = glassStyle,
                    isBackgroundFullyTransparent = true,
                    interactionState = interactionState,
                    isDarkTheme = isDarkTheme
                )
            }
        }
    }
}

@OptIn(UnstableSaltUiApi::class)
@Composable
private fun Modifier.refractiveGlass(
    selection: GlassSource.Selection,
    refreshPolicy: GlassRefreshPolicy,
    shape: RoundedCornerShape,
    glassStyle: GlassStyle,
    isBackgroundFullyTransparent: Boolean,
    interactionState: GlassInteractionState,
    isDarkTheme: Boolean
): Modifier {
    val os = OS.current
    // Older Android renderers can fall back to a transparent material without replaying the source.
    val keepSourceVisible = isBackgroundFullyTransparent &&
        os is OS.Android &&
        os.versionSdk < OS.Android.ANDROID_13
    return this
        .then(selection.trackAncestors())
        .thenIf(!keepSourceVisible) {
            then(selection.cutout(shape))
        }
        // Inherit Haze's performance mode; full resolution can cost more to render.
        .sampleGlass(
            refreshPolicy = refreshPolicy,
            selection = selection,
            shape = shape,
            style = glassStyle
        ) {
            hazeGlass(input = selection.input, style = glassStyle)
        }
        .glassInteractionLight(
            interaction = interactionState,
            shape = shape,
            isDarkTheme = isDarkTheme
        )
}
