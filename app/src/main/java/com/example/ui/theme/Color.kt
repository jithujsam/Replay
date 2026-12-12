package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Editorial Nocturne Core Surfaces
val ObsidianBg = Color(0xFF0B0C0E)
val CharcoalSurface = Color(0xFF14161A)
val GraphiteSurface = Color(0xFF1D2026)
val ElevatedSurface = Color(0xFF252932)
val HairlineOutline = Color(0xFF2B303B)

// Vibrant Editorial Accents (Spotify-inspired energy without brand imitation)
val ElectricMint = Color(0xFF22E57A)
val ElectricMintDim = Color(0xFF0F3D25)
val ElectricViolet = Color(0xFFA855F7)
val ElectricVioletDim = Color(0xFF321B4D)
val SolarTangerine = Color(0xFFFF7A2F)
val SolarTangerineDim = Color(0xFF472310)
val CobaltPulse = Color(0xFF38BDF8)
val CobaltPulseDim = Color(0xFF103247)

// Ink & Text Tokens
val WarmChalk = Color(0xFFF4F4F6)
val MutedSlate = Color(0xFF9CA3AF)
val DimSlate = Color(0xFF6B7280)
val ErrorCoral = Color(0xFFFF5A6E)
val ErrorCoralDim = Color(0xFF45141B)

object ReplayAccents {
    fun byIndex(index: Int): Color = when (((index % 4) + 4) % 4) {
        0 -> ElectricMint
        1 -> ElectricViolet
        2 -> SolarTangerine
        else -> CobaltPulse
    }

    fun containerByIndex(index: Int): Color = when (((index % 4) + 4) % 4) {
        0 -> ElectricMintDim
        1 -> ElectricVioletDim
        2 -> SolarTangerineDim
        else -> CobaltPulseDim
    }
}
