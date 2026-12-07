package com.island.app.core.model

/**
 * Visual states of the Dynamic Island, mirroring iOS behavior.
 */
enum class IslandState {
    /** Completely hidden (fullscreen video/game, landscape when configured, or disabled). */
    Hidden,

    /** Small resting black pill over the front camera cutout (or invisible if configured). */
    Idle,

    /** Widened pill with left/right compact content (e.g., album art + animated visualizer). */
    Compact,

    /** Split pill: main compact pill + detached circular bubble when two activities run concurrently. */
    Minimal,

    /** Large rounded card with full interactive controls. */
    Expanded
}

/**
 * Which overlay window engine is currently hosting the Island.
 */
enum class OverlayEngineMode {
    None,
    Accessibility,
    FallbackOverlay
}
