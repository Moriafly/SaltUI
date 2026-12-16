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

package com.moriafly.salt.ui.popup

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.moriafly.salt.core.os.OS
import com.moriafly.salt.ui.SaltTheme
import com.moriafly.salt.ui.UnstableSaltUiApi
import com.moriafly.salt.ui.internal.glass.ContinuousRoundedCornerShape
import com.moriafly.salt.ui.material.GlassEffect
import com.moriafly.salt.ui.material.GlassInteractionState
import com.moriafly.salt.ui.material.GlassShadow
import com.moriafly.salt.ui.material.GlassSource
import com.moriafly.salt.ui.material.drawGlassInteraction
import com.moriafly.salt.ui.material.glassInteractionLight
import com.moriafly.salt.ui.material.glassPointerInput
import com.moriafly.salt.ui.material.glassShadow
import com.moriafly.salt.ui.material.interactionTranslation
import com.moriafly.salt.ui.material.rememberGlassInteractionState
import com.moriafly.salt.ui.rememberScrollState
import com.moriafly.salt.ui.thenIf
import com.moriafly.salt.ui.verticalScroll
import kotlin.math.round
import kotlin.math.roundToInt

@OptIn(UnstableSaltUiApi::class)
private val LocalMenuChildCutoutSource = staticCompositionLocalOf<Lazy<GlassSource>> {
    error("LocalMenuChildCutoutSource is not provided")
}

/**
 * Hosts one menu panel in a Compose popup and manages its placement and visibility.
 *
 * The outer popup layout owns the shadow gutter. The caller's modifier belongs to the panel.
 */
@Suppress("ktlint:compose:modifier-not-used-at-root")
@OptIn(UnstableSaltUiApi::class)
@Composable
internal fun PopupMenuPanel(
    expanded: Boolean,
    onDismissRequest: (() -> Unit)?,
    offset: DpOffset,
    properties: PopupProperties,
    style: PopupMenuStyle,
    anchor: PopupMenuAnchor?,
    popupPositionProvider: PopupPositionProvider?,
    scrollable: Boolean,
    modifier: Modifier = Modifier,
    useIntrinsicWidth: Boolean = true,
    dropdownSlideSelection: Boolean = false,
    isSlideSelecting: (() -> Boolean)? = null,
    visible: MutableTransitionState<Boolean> = remember { MutableTransitionState(false) },
    content: @Composable ColumnScope.() -> Unit
) {
    val desktop = OS.isDesktop()
    val pointerPosition = rememberMenuOpeningPosition(anchor, expanded)
    visible.targetState = expanded
    if (expanded || visible.isRetainingMobileWindow(desktop)) {
        val shadowGutter = if (OS.isAndroid()) MenuShadowGutter else 0.dp
        val inset = with(LocalDensity.current) { shadowGutter.roundToPx() }
        var placement by remember { mutableStateOf<MenuPlacement?>(null) }
        val positionProvider = rememberMenuPositionProvider(
            pointerPosition = pointerPosition,
            offset = offset,
            popupPositionProvider = popupPositionProvider,
            properties = properties,
            inset = inset,
            desktop = desktop,
            onPlacement = { placement = it }
        )

        val windowPosition = rememberMenuWindowPosition(
            positionProvider = positionProvider,
            expanded = expanded,
            desktop = desktop
        )
        val activeDismiss = onDismissRequest.takeIf { expanded }
        val dismissOutside = activeDismiss.takeIf { properties.dismissOnClickOutside }
        val effect = style.glassEffect
        val usesRefraction = effect is GlassEffect.Regular || effect == GlassEffect.Transparent
        val useSubmenuCutouts = desktop && popupSharesHostCanvas && usesRefraction &&
            LocalPopupBackdrop.current != null
        val isSubmenu = properties === MenuSubmenuProperties

        val childCutoutSource = remember {
            lazy { GlassSource().apply { exactWindowCutout = true } }
        }
        val parentCutout = Modifier.thenIf(useSubmenuCutouts && isSubmenu) {
            val parentCutoutSource = LocalMenuChildCutoutSource.current.value
            then(parentCutoutSource.windowCutout(DesktopMenuShape))
        }

        Popup(
            onDismissRequest = activeDismiss,
            popupPositionProvider = windowPosition,
            properties = if (expanded) properties else properties.forMenuExit()
        ) {
            MenuWindowContent(
                shadowGutter = shadowGutter,
                dismissFromGutter = dismissOutside.takeIf { inset > 0 }
            ) {
                CompositionLocalProvider(
                    LocalMenuChildCutoutSource provides childCutoutSource
                ) {
                    MenuSurface(
                        modifier = parentCutout
                            .thenIf(useSubmenuCutouts) {
                                then(
                                    GlassSource.SourceElement(
                                        source = childCutoutSource.value,
                                        key = null
                                    )
                                )
                            }
                            .then(modifier),
                        visible = visible,
                        placement = { placement },
                        desktop = desktop,
                        style = style,
                        scrollable = scrollable,
                        useIntrinsicWidth = useIntrinsicWidth,
                        dropdownSlideSelection = dropdownSlideSelection,
                        isSlideSelecting = isSlideSelecting,
                        onDismissOutside = dismissOutside,
                        content = content
                    )
                }
            }
        }
    }
}

private fun MutableTransitionState<Boolean>.isRetainingMobileWindow(desktop: Boolean): Boolean =
    !desktop && (!isIdle || currentState)

@Composable
private fun rememberMenuWindowPosition(
    positionProvider: PopupPositionProvider,
    expanded: Boolean,
    desktop: Boolean
): PopupPositionProvider {
    var lastOpenPosition by remember { mutableStateOf<PopupPositionProvider?>(null) }
    SideEffect {
        if (!desktop && expanded) {
            lastOpenPosition = positionProvider
        }
    }
    return if (expanded) positionProvider else lastOpenPosition ?: positionProvider
}

@Composable
private fun MenuWindowContent(
    shadowGutter: Dp,
    dismissFromGutter: (() -> Unit)?,
    content: @Composable () -> Unit
) {
    Box {
        if (dismissFromGutter != null) {
            MenuShadowDismissRegion(dismissFromGutter)
        }

        Box(modifier = Modifier.padding(shadowGutter)) {
            content()
        }
    }
}

@OptIn(UnstableSaltUiApi::class)
@Composable
private fun rememberMenuOpeningPosition(anchor: PopupMenuAnchor?, expanded: Boolean): Offset? {
    if (!expanded || anchor == null) {
        return null
    }

    val position = remember(anchor) { anchor.pendingPositionInWindow }
    DisposableEffect(anchor) {
        anchor.onMenuOpened()
        onDispose { anchor.onMenuClosed() }
    }
    return position
}

@Composable
private fun rememberMenuPositionProvider(
    pointerPosition: Offset?,
    offset: DpOffset,
    popupPositionProvider: PopupPositionProvider?,
    properties: PopupProperties,
    inset: Int,
    desktop: Boolean,
    onPlacement: (MenuPlacement) -> Unit
): PopupPositionProvider {
    val density = LocalDensity.current
    val offsetPx = with(density) { IntOffset(offset.x.roundToPx(), offset.y.roundToPx()) }
    val clippingEnabled = properties.clippingEnabled
    val positionOrigin = properties.menuPositionOrigin()
    val updatePlacement by rememberUpdatedState(onPlacement)
    return remember(
        pointerPosition,
        offsetPx,
        popupPositionProvider,
        density,
        desktop,
        clippingEnabled,
        positionOrigin,
        inset
    ) {
        val pointerAnchor = pointerPosition?.let { position ->
            val point = IntOffset(position.x.roundToInt(), position.y.roundToInt()) - positionOrigin
            IntRect(point, IntSize.Zero)
        }
        val gap = if (desktop || pointerAnchor == null) 0 else with(density) { 12.dp.roundToPx() }
        val margin = maxOf(inset, with(density) { (if (desktop) 8.dp else 12.dp).roundToPx() })
        createMenuPositionProvider { bounds, windowSize, direction, popupSize ->
            // The provider places the painted panel; Compose positions the larger window.
            val panelSize = IntSize(
                width = (popupSize.width - 2 * inset).coerceAtLeast(0),
                height = (popupSize.height - 2 * inset).coerceAtLeast(0)
            )
            val placementAnchor = pointerAnchor ?: bounds
            val requestedPosition = popupPositionProvider?.calculatePosition(
                bounds,
                windowSize,
                direction,
                panelSize
            ) ?: menuPosition(
                anchor = placementAnchor,
                windowSize = windowSize,
                direction = direction,
                popupSize = panelSize,
                offset = offsetPx,
                gap = gap,
                margin = margin
            )
            val position = if (inset > 0 && clippingEnabled) {
                clampMenuPositionToGutter(
                    position = requestedPosition,
                    windowSize = windowSize,
                    panelSize = panelSize,
                    inset = inset
                )
            } else {
                requestedPosition
            }
            if (!desktop) {
                val panelBounds = IntRect(position, panelSize)
                updatePlacement(MenuPlacement.resolve(anchor = placementAnchor, menu = panelBounds))
            }
            position - IntOffset(inset, inset)
        }
    }
}

private fun clampMenuPositionToGutter(
    position: IntOffset,
    windowSize: IntSize,
    panelSize: IntSize,
    inset: Int
): IntOffset {
    val maxX = (windowSize.width - panelSize.width - inset).coerceAtLeast(inset)
    val maxY = (windowSize.height - panelSize.height - inset).coerceAtLeast(inset)
    return IntOffset(position.x.coerceIn(inset, maxX), position.y.coerceIn(inset, maxY))
}

@OptIn(UnstableSaltUiApi::class)
@Composable
private fun MenuSurface(
    visible: MutableTransitionState<Boolean>,
    placement: () -> MenuPlacement?,
    desktop: Boolean,
    style: PopupMenuStyle,
    scrollable: Boolean,
    useIntrinsicWidth: Boolean,
    dropdownSlideSelection: Boolean,
    isSlideSelecting: (() -> Boolean)?,
    onDismissOutside: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val motion = if (desktop) null else rememberMenuPanelMotion(visible, placement)
    val backdrop = LocalPopupBackdrop.current
    val dark = SaltTheme.configs.isDarkTheme
    val maxGlassLuminance = if (dark && backdrop != null) {
        style.darkGlassLuminanceLimit(SaltTheme.colors.text)
    } else {
        null
    }
    val glassInteraction = if (backdrop != null && style.glassEffect !is GlassEffect.Solid) {
        rememberGlassInteractionState()
    } else {
        null
    }
    val sampledMotion = motion?.takeIf { glassInteraction != null && OS.isAndroid() }
    val shape = if (desktop) {
        DesktopMenuShape
    } else {
        val menuRadius = mobileMenuCornerRadius()
        val panelShortSide = if (sampledMotion != null) placement()?.shortSide ?: 0 else 0
        remember(menuRadius, panelShortSide) {
            if (panelShortSide > 0) {
                ContinuousRoundedCornerShape(MenuCornerSize(menuRadius, panelShortSide))
            } else {
                ContinuousRoundedCornerShape(menuRadius)
            }
        }
    }
    val dropdownDrag = if (dropdownSlideSelection && !desktop) {
        remember { MenuDragSelection<DropdownMenuItem>() }
    } else {
        null
    }
    Box(
        modifier = modifier
            .menuSurfaceSize()
            .menuSurfaceInput(
                expanded = visible.targetState,
                shape = shape,
                motion = motion,
                glassInteraction = glassInteraction,
                dropdownDrag = dropdownDrag,
                isSlideSelecting = isSlideSelecting,
                onDismissOutside = onDismissOutside
            ),
        propagateMinConstraints = true
    ) {
        val frame = if (sampledMotion != null) {
            Modifier.graphicsLayer { alpha = sampledMotion.alpha }
        } else {
            Modifier.menuSurfaceFrame(
                desktop = desktop,
                shape = shape,
                motion = motion,
                glassInteraction = glassInteraction
            )
        }
        Box(
            modifier = frame,
            propagateMinConstraints = true
        ) {
            val foregroundMotion = if (sampledMotion != null) {
                Modifier
                    .graphicsLayer { sampledMotion.applyLayer(this, includeOpacity = false) }
                    .drawGlassInteraction(requireNotNull(glassInteraction), MenuDragLimit)
            } else {
                Modifier
            }
            val foreground = foregroundMotion.thenIf(sampledMotion != null) { clip(shape) }
            if (sampledMotion != null) {
                // The shadow follows the visual transform independently of sampling.
                Spacer(
                    Modifier
                        .matchParentSize()
                        .then(foregroundMotion)
                        .glassShadow(
                            shape = shape,
                            shadow = GlassShadow.High
                        )
                )
            }
            MenuSurfaceBackdrop(
                shape = shape,
                style = style,
                backdrop = backdrop,
                dark = dark,
                sampledMotion = sampledMotion,
                glassInteraction = glassInteraction,
                maxGlassLuminance = maxGlassLuminance
            )
            if (glassInteraction != null) {
                MenuSurfaceLight(
                    modifier = Modifier
                        .matchParentSize()
                        .then(foreground),
                    interaction = glassInteraction,
                    shape = shape,
                    dark = dark,
                    rimWidth = if (maxGlassLuminance != null) 1.5.dp else Dp.Unspecified
                )
            }
            MenuSurfaceContent(
                modifier = foreground,
                desktop = desktop,
                expanded = visible.targetState,
                scrollable = scrollable,
                useIntrinsicWidth = useIntrinsicWidth,
                dropdownDrag = dropdownDrag,
                maxGlassLuminance = maxGlassLuminance,
                content = content
            )
        }
    }
}

@OptIn(UnstableSaltUiApi::class)
@Composable
private fun BoxScope.MenuSurfaceBackdrop(
    shape: ContinuousRoundedCornerShape,
    style: PopupMenuStyle,
    backdrop: PopupBackdrop?,
    dark: Boolean,
    sampledMotion: MenuPanelMotion?,
    glassInteraction: GlassInteractionState?,
    maxGlassLuminance: Float?
) {
    Spacer(
        modifier = Modifier
            .matchParentSize()
            .thenIf(sampledMotion != null && glassInteraction != null) {
                layoutMenuBackdrop(
                    motion = sampledMotion,
                    interaction = glassInteraction
                ).clip(shape)
            }
            .menuMaterial(
                shape = shape,
                style = style,
                backdrop = backdrop,
                isDarkTheme = dark,
                maxGlassLuminance = maxGlassLuminance
            )
    )
}

@OptIn(UnstableSaltUiApi::class)
@Composable
private fun MenuSurfaceLight(
    interaction: GlassInteractionState,
    shape: Shape,
    dark: Boolean,
    rimWidth: Dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .graphicsLayer()
            .glassInteractionLight(
                interaction = interaction,
                shape = shape,
                isDarkTheme = dark,
                rimWidth = rimWidth
            )
    )
}

// Android's cross-window transform can scale the window origin along with the glass.
// Lay out only the sampled material at its visual size and pass translation to the layer.
@OptIn(UnstableSaltUiApi::class)
private fun Modifier.layoutMenuBackdrop(
    motion: MenuPanelMotion,
    interaction: GlassInteractionState
): Modifier = layout { measurable, constraints ->
    if (!constraints.hasFixedWidth || !constraints.hasFixedHeight) {
        val surface = measurable.measure(constraints)
        return@layout layout(
            width = surface.width,
            height = surface.height
        ) {
            surface.place(
                x = 0,
                y = 0
            )
        }
    }

    val panel = IntSize(
        width = constraints.maxWidth,
        height = constraints.maxHeight
    )
    layout(
        width = panel.width,
        height = panel.height
    ) {
        // Read motion during placement to avoid requesting a new native window measure per frame.
        val openingScale = motion.scale
        val pressScale = interaction.scale
        val visualScale = openingScale * pressScale
        val surface = measurable.measure(
            Constraints.fixed(
                width = (panel.width * visualScale).roundToInt(),
                height = (panel.height * visualScale).roundToInt()
            )
        )
        surface.placeWithLayer(
            x = 0,
            y = 0
        ) {
            val panelSize = panel.toSize()
            val openingOffset = motion.scaleOffset(
                size = panelSize,
                scale = openingScale,
                travel = MobileMenuTravel.toPx()
            )
            val pressOrigin = interaction.transformOrigin(panelSize)
            val pressOffset = scaleDisplacement(
                origin = pressOrigin,
                size = panelSize,
                scale = pressScale
            )
            val dragOffset = interactionTranslation(
                interaction = interaction,
                maxTranslation = MenuDragLimit
            )
            val offset = openingOffset + (pressOffset + dragOffset) * openingScale
            // Snap only the backdrop to whole pixels to keep sampled text steady during drags.
            translationX = round(offset.x)
            translationY = round(offset.y)
        }
    }
}

private fun scaleDisplacement(origin: TransformOrigin, size: Size, scale: Float): Offset =
    Offset(size.width * origin.pivotFractionX, size.height * origin.pivotFractionY) * (1f - scale)

@Composable
private fun Modifier.menuSurfaceSize(): Modifier {
    val windowSize = LocalWindowInfo.current.containerDpSize
    val maxWidth = (windowSize.width - 24.dp).coerceAtLeast(1.dp)
    val maxHeight = (windowSize.height - 24.dp).coerceAtLeast(1.dp)
    return widthIn(max = if (windowSize.width > 0.dp) maxWidth else Dp.Unspecified)
        .heightIn(max = if (windowSize.height > 0.dp) maxHeight else Dp.Unspecified)
}

@OptIn(UnstableSaltUiApi::class)
@Composable
private fun Modifier.menuSurfaceInput(
    expanded: Boolean,
    shape: Shape,
    motion: MenuPanelMotion?,
    glassInteraction: GlassInteractionState?,
    dropdownDrag: MenuDragSelection<DropdownMenuItem>?,
    isSlideSelecting: (() -> Boolean)?,
    onDismissOutside: (() -> Unit)?
): Modifier {
    val direction = LocalLayoutDirection.current
    val currentDismiss by rememberUpdatedState(onDismissOutside)
    val currentSlideSelecting by rememberUpdatedState(isSlideSelecting)
    val followsConsumedMovement = remember(dropdownDrag) {
        {
            dropdownDrag?.isSlideSelecting == true || currentSlideSelecting?.invoke() == true
        }
    }
    return pointerInput(shape, direction, motion) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val panelSize = size.toSize()
            val point = if (motion == null) {
                down.position
            } else {
                motion.hitPoint(down.position, panelSize, MobileMenuTravel.toPx())
            }
            val inside = point != null && point in shape.createOutline(panelSize, direction, this)
            if (!inside) {
                down.consume()
                currentDismiss?.invoke()
            }
        }
    }
        .thenIf(expanded && glassInteraction != null) {
            glassPointerInput(requireNotNull(glassInteraction), followsConsumedMovement)
        }
        .thenIf(!expanded) {
            clearAndSetSemantics { hideFromAccessibility() }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial).changes.forEach {
                                it.consume()
                            }
                        }
                    }
                }
        }
}

private operator fun Outline.contains(point: Offset): Boolean = when (this) {
    is Outline.Rectangle -> point in rect
    is Outline.Rounded -> point in roundRect
    is Outline.Generic -> {
        // Test the filled contour, including its implicit closing edge, as Compose does for clips.
        val touch = Path().apply { addRect(Rect(center = point, radius = 0.005f)) }
        !(path and touch).isEmpty
    }
}

@OptIn(UnstableSaltUiApi::class)
@Composable
private fun Modifier.menuSurfaceFrame(
    desktop: Boolean,
    shape: Shape,
    motion: MenuPanelMotion?,
    glassInteraction: GlassInteractionState?
): Modifier = this
    .thenIf(motion != null) { graphicsLayer { requireNotNull(motion).applyLayer(this) } }
    .thenIf(!desktop && glassInteraction != null) {
        drawGlassInteraction(requireNotNull(glassInteraction), maxTranslation = MenuDragLimit)
    }
    .thenIf(desktop || OS.isAndroid()) {
        glassShadow(
            shape = shape,
            shadow = GlassShadow.High
        )
    }
    .clip(shape)

@Composable
private fun MenuSurfaceContent(
    desktop: Boolean,
    expanded: Boolean,
    scrollable: Boolean,
    useIntrinsicWidth: Boolean,
    dropdownDrag: MenuDragSelection<DropdownMenuItem>?,
    maxGlassLuminance: Float?,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val glassFeedbackColor = remember(maxGlassLuminance) {
        maxGlassLuminance?.let(::menuGlassFeedbackColor) ?: Color.Unspecified
    }
    val scrollState = rememberScrollState()
    val padding = if (desktop) DesktopMenuContentPadding else MobileMenuContentPadding
    val dragModifier = if (dropdownDrag != null) {
        Modifier
            .onGloballyPositioned { dropdownDrag.coordinates = it }
            .menuDragSelection(
                selection = dropdownDrag,
                enabled = expanded,
                canSlide = { scrollState.maxValue == 0 },
                entryEnabled = { true },
                onActivate = { it.onClick() }
            )
    } else {
        Modifier
    }
    Column(
        modifier = modifier
            .thenIf(useIntrinsicWidth) { width(IntrinsicSize.Max) }
            .padding(padding)
            .thenIf(scrollable) {
                verticalScroll(scrollState, enabled = expanded && scrollState.maxValue > 0)
            }
            .then(dragModifier)
    ) {
        CompositionLocalProvider(
            LocalDropdownDragSelection provides dropdownDrag,
            LocalMenuGlassFeedbackColor provides glassFeedbackColor
        ) {
            content()
        }
    }
}

@Composable
private fun rememberMenuPanelMotion(
    visible: MutableTransitionState<Boolean>,
    placement: () -> MenuPlacement?
): MenuPanelMotion {
    val transition = rememberTransition(visible, label = "Popup menu")
    val progress = transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                spring(dampingRatio = 0.72f, stiffness = 700f, visibilityThreshold = 0.008f)
            } else {
                tween(105, easing = FastOutLinearInEasing)
            }
        },
        label = "Panel motion"
    ) { if (it) 1f else 0f }
    val opacity = transition.animateFloat(
        transitionSpec = {
            if (targetState) {
                tween(120, easing = LinearOutSlowInEasing)
            } else {
                tween(90, easing = FastOutLinearInEasing)
            }
        },
        label = "Panel opacity"
    ) { if (it) 1f else 0f }
    val currentPlacement by rememberUpdatedState(placement)
    return remember(progress, opacity) {
        MenuPanelMotion(progress, opacity) { currentPlacement() }
    }
}

private class MenuPanelMotion(
    private val progress: State<Float>,
    private val opacity: State<Float>,
    private val placement: () -> MenuPlacement?
) {
    val scale: Float get() = menuScale(progress.value)
    val alpha: Float get() = if (placement() != null) opacity.value else 0f

    fun hitPoint(point: Offset, panelSize: Size, travel: Float): Offset? {
        val position = placement() ?: return null
        if (opacity.value <= 0f) {
            return null
        }
        val fraction = progress.value
        val pivot = Offset(panelSize.width * position.pivot.x, panelSize.height * position.pivot.y)
        val shift = position.shift(fraction, travel)
        return pivot + (point - shift - pivot) / menuScale(fraction)
    }

    fun scaleOffset(size: Size, scale: Float, travel: Float): Offset {
        val position = placement() ?: return Offset.Zero
        val origin = TransformOrigin(position.pivot.x, position.pivot.y)
        return scaleDisplacement(origin, size, scale) + position.shift(progress.value, travel)
    }

    fun applyLayer(layer: GraphicsLayerScope, includeOpacity: Boolean = true) = with(layer) {
        val position = placement()
        if (position == null) {
            if (includeOpacity) alpha = 0f
        } else {
            val fraction = progress.value
            val scale = menuScale(fraction)
            val shift = position.shift(fraction, MobileMenuTravel.toPx())
            transformOrigin = TransformOrigin(position.pivot.x, position.pivot.y)
            scaleX = scale
            scaleY = scale
            translationX = shift.x
            translationY = shift.y
            if (includeOpacity) alpha = opacity.value
        }
    }
}

internal val DesktopMenuContentPadding = 4.dp
private val DesktopMenuShape = ContinuousRoundedCornerShape(10.dp)
private val MobileMenuTravel = 4.dp
private val MenuShadowGutter = 12.dp
private val MenuDragLimit = 3.dp

@Composable
private fun BoxScope.MenuShadowDismissRegion(onDismissRequest: () -> Unit) {
    val dismiss by rememberUpdatedState(onDismissRequest)
    Spacer(
        Modifier
            .matchParentSize()
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    dismiss()
                }
            }
    )
}

internal expect fun PopupProperties.forMenuExit(): PopupProperties

@Composable
internal expect fun PopupProperties.menuPositionOrigin(): IntOffset

internal fun createMenuPositionProvider(
    calculate: (IntRect, IntSize, LayoutDirection, IntSize) -> IntOffset
): PopupPositionProvider = object : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset = calculate(anchorBounds, windowSize, layoutDirection, popupContentSize)
}

private fun menuPosition(
    anchor: IntRect,
    windowSize: IntSize,
    direction: LayoutDirection,
    popupSize: IntSize,
    offset: IntOffset,
    gap: Int,
    margin: Int
): IntOffset {
    val right = (windowSize.width - popupSize.width - margin).coerceAtLeast(margin)
    val bottom = (windowSize.height - popupSize.height - margin).coerceAtLeast(margin)
    val start = anchor.left + offset.x
    val end = anchor.right - popupSize.width - offset.x
    val horizontal = if (direction ==
        LayoutDirection.Ltr
    ) {
        listOf(start, end)
    } else {
        listOf(end, start)
    }
    val x =
        horizontal.firstOrNull { it in margin..right } ?: horizontal.first().coerceIn(margin, right)
    val below = anchor.bottom + offset.y + gap
    val above = anchor.top - offset.y - gap - popupSize.height
    val spaceBelow = windowSize.height - margin - below
    val spaceAbove = above + popupSize.height - margin
    val y = when {
        below in margin..bottom -> below
        above in margin..bottom -> above
        spaceBelow >= spaceAbove -> below.coerceIn(margin, bottom)
        else -> above.coerceIn(margin, bottom)
    }
    return IntOffset(x, y)
}

private fun menuScale(progress: Float): Float = 0.91f + 0.09f * progress

// The sampled layer is measured at its animated size; the other layers scale after drawing.
private data class MenuCornerSize(
    val radius: Dp,
    val panelShortSide: Int
) : CornerSize {
    override fun toPx(shapeSize: Size, density: Density): Float =
        with(density) { radius.toPx() } * (shapeSize.minDimension / panelShortSide)
}

private data class MenuPlacement(
    val shortSide: Int,
    val pivot: Offset,
    val approach: Offset
) {
    fun shift(progress: Float, distance: Float): Offset = approach * (distance * (1f - progress))

    companion object {
        fun resolve(anchor: IntRect, menu: IntRect): MenuPlacement = MenuPlacement(
            shortSide = minOf(menu.width, menu.height),
            pivot = Offset(
                axisPivot(anchor.left, anchor.right, menu.left, menu.right),
                axisPivot(anchor.top, anchor.bottom, menu.top, menu.bottom)
            ),
            approach = when {
                menu.top >= anchor.bottom -> Offset(0f, -1f)
                menu.bottom <= anchor.top -> Offset(0f, 1f)
                menu.left >= anchor.right -> Offset(-1f, 0f)
                menu.right <= anchor.left -> Offset(1f, 0f)
                else -> Offset(0f, -1f)
            }
        )

        private fun axisPivot(
            anchorStart: Int,
            anchorEnd: Int,
            start: Int,
            end: Int
        ): Float = when {
            start == end || start >= anchorEnd -> 0f
            end <= anchorStart -> 1f
            else -> ((maxOf(anchorStart, start) + minOf(anchorEnd, end)) / 2f - start) /
                (end - start)
        }
    }
}
