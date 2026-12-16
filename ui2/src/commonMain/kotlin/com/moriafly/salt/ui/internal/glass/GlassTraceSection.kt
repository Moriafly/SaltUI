// Copyright 2026, Christopher Banes and the Haze project contributors
// SPDX-License-Identifier: Apache-2.0
// Adapted by SaltUI from Haze Glass 2.2.0.

package com.moriafly.salt.ui.internal.glass

@Suppress("ConstPropertyName", "ktlint:standard:property-naming")
internal object GlassTraceSection {
    const val ContainerPlacement = "SaltGlass.containerPlacement"
    const val ContainerRecluster = "SaltGlass.containerRecluster"
    const val ContainerTranslate = "SaltGlass.containerTranslate"
    const val ContainerCluster = "SaltGlass.containerCluster"
    const val ContainerReconcile = "SaltGlass.containerReconcile"
    const val ContainerLayoutOrder = "SaltGlass.containerLayoutOrder"
    const val Prepare = "SaltGlass.prepare"
    const val PrepareBudget = "SaltGlass.prepareBudget"
    const val SelectDelegate = "SaltGlass.selectDelegate"
    const val DelegatePrepare = "SaltGlass.delegatePrepare"
    const val PrepareEffects = "SaltGlass.prepareEffects"
    const val PrepareLayers = "SaltGlass.prepareLayers"
    const val CreateRenderEffect = "SaltGlass.createRenderEffect"
    const val RuntimeDraw = "SaltGlass.runtimeDraw"
    const val Source = "SaltGlass.source"
    const val Blur = "SaltGlass.blur"
    const val Depth = "SaltGlass.depth"
    const val Optical = "SaltGlass.optical"
    const val Detail = "SaltGlass.detail"
    const val Rim = "SaltGlass.rim"
    const val InteractionOptical = "SaltGlass.interactionOptical"
    const val InteractionDetail = "SaltGlass.interactionDetail"
    const val InteractionLighting = "SaltGlass.interactionLighting"
    const val GroupAlpha = "SaltGlass.groupAlpha"
    const val Compose = "SaltGlass.compose"
    const val FallbackDraw = "SaltGlass.fallbackDraw"
    const val FallbackForeground = "SaltGlass.fallbackForeground"

    val all = listOf(
        ContainerPlacement,
        ContainerRecluster,
        ContainerTranslate,
        ContainerCluster,
        ContainerReconcile,
        ContainerLayoutOrder,
        Prepare,
        PrepareBudget,
        SelectDelegate,
        DelegatePrepare,
        PrepareEffects,
        PrepareLayers,
        CreateRenderEffect,
        RuntimeDraw,
        Source,
        Blur,
        Depth,
        Optical,
        Detail,
        Rim,
        InteractionOptical,
        InteractionDetail,
        InteractionLighting,
        GroupAlpha,
        Compose,
        FallbackDraw,
        FallbackForeground,
    )
}
