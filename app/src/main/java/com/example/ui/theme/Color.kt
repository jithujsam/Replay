package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Reference Brand Palette (#6A68DF, #EFB995, #FEFEFE, #2E2C2D)
val IndigoPrimary = Color(0xFF6A68DF)
val IndigoDeep = Color(0xFF5351C7)
val LavenderTint = Color(0xFFEEEDFC)

val PeachAccent = Color(0xFFEFB995)
val PeachDeep = Color(0xFFC97843)
val PeachTint = Color(0xFFFFF3EA)

val PureSurface = Color(0xFFFEFEFE)
val SoftCanvas = Color(0xFFF5F5FA)
val SoftSurfaceVariant = Color(0xFFF0EFF7)
val SoftElevated = Color(0xFFFFFFFF)
val SoftHairline = Color(0xFFE8E7F2)

val CharcoalInk = Color(0xFF2E2C2D)
val MutedSlate = Color(0xFF777482)
val DimSlate = Color(0xFFA09DB0)

// Iridescent Aura Orb & Live Status Accents
val OrbBlush = Color(0xFFE77CA8)
val OrbPlum = Color(0xFF7B246D)
val LiveEmerald = Color(0xFF16B364)
val LiveEmeraldTint = Color(0xFFE6F8EF)

// Semantic Tokens Mapped to the Light Indigo-Peach Design System
val ObsidianBg = SoftCanvas
val CharcoalSurface = PureSurface
val GraphiteSurface = SoftSurfaceVariant
val ElevatedSurface = SoftElevated
val HairlineOutline = SoftHairline

val ElectricMint = IndigoPrimary
val ElectricMintDim = LavenderTint
val ElectricViolet = Color(0xFF8B5CF6)
val ElectricVioletDim = Color(0xFFF3EEFF)
val SolarTangerine = PeachDeep
val SolarTangerineDim = PeachTint
val CobaltPulse = Color(0xFF4C80F1)
val CobaltPulseDim = Color(0xFFEBF1FF)

val WarmChalk = CharcoalInk
val ErrorCoral = Color(0xFFD9465F)
val ErrorCoralDim = Color(0xFFFDECEF)

object ReplayAccents {
    fun byIndex(index: Int): Color = when (((index % 4) + 4) % 4) {
        0 -> IndigoPrimary
        1 -> PeachDeep
        2 -> ElectricViolet
        else -> CobaltPulse
    }

    fun containerByIndex(index: Int): Color = when (((index % 4) + 4) % 4) {
        0 -> LavenderTint
        1 -> PeachTint
        2 -> ElectricVioletDim
        else -> CobaltPulseDim
    }
}
