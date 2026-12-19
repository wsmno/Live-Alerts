package com.coloros.fluidcloud.core

/**
 * The 5 exact ColorOS Fluid Cloud capsule states.
 */
enum class CapsuleState {
    /** No active alerts or user tucked the capsule away. */
    HIDDEN,

    /** Single active alert fused symmetrically over the camera cutout. */
    COMPACT_SINGLE,

    /** Two simultaneous alerts: centered primary capsule + detached circular secondary bubble. */
    COMPACT_SPLIT,

    /** Morphed down from the punch-hole into a Liquid Acrylic frosted glass card. */
    EXPANDED_CARD,

    /** Visible over the lock screen via TYPE_ACCESSIBILITY_OVERLAY. */
    LOCKSCREEN_CAPSULE
}
