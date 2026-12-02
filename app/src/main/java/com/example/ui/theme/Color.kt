package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Cohesive Cinema-Dark 3-level matte NLE palette inspired by DaVinci Resolve for iPad & Alight Motion
object StudioColors {
    // Level 1: Deep Canvas Backdrop
    val BgDeep = Color(0xFF090A0D)

    // Level 2: Docked Panels, Top Bar, Vertical Tool Rail, Timeline Shell
    val SurfacePanel = Color(0xFF12141A)

    // Level 3: Elevated Cards & Interactive Pills
    val SurfaceElevated = Color(0xFF1B1F29)
    val SurfaceControl = Color(0xFF222735)
    val SurfaceHover = Color(0xFF2B3142)

    // Crisp 1px Hairline Borders
    val BorderSubtle = Color(0xFF282D3A)
    val BorderStrong = Color(0xFF383F52)

    // High-Contrast Neutral Typography
    val TextPrimary = Color(0xFFECEDF0)
    val TextSecondary = Color(0xFF8E95A6)
    val TextMuted = Color(0xFF636A7A)

    // Refined Warm-Amber Primary Accent for Active Selections & Keyframes
    val AccentAmber = Color(0xFFF5A623)
    val AccentAmberMuted = Color(0x2EF5A623)

    // Subtle Secondary Slate-Cyan Accent (reserved for secondary technical badges & Bezier handles)
    val AccentCyan = Color(0xFF38BDF8)
    val AccentCyanMuted = Color(0x2638BDF8)

    val DangerRed = Color(0xFFEF4444)
    val PlayheadRed = Color(0xFFF5A623)
    val SafeGuideAction = Color(0x5538BDF8)
    val SafeGuideTitle = Color(0x55F5A623)

    // Layer Type Indicators
    val LayerTextDot = Color(0xFFF5A623)
    val LayerShapeDot = Color(0xFF38BDF8)
    val LayerNullDot = Color(0xFFA78BFA)
}
