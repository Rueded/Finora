package com.example.aiexpensetracker.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Pure Carbon Obsidian & Platinum Flagship Palette (Zero Purple Cast)
val DarkBackground = Color(0xFF09090B)
val DarkSurface = Color(0xFF121215)
val DarkSurfaceVariant = Color(0xFF1A1A1F)
val DarkSurfaceElevated = Color(0xFF232329)
val DarkPrimary = Color(0xFFE8EAEF)            // Crisp Platinum
val DarkOnPrimary = Color(0xFF09090B)
val DarkPrimaryContainer = Color(0xFF22242A)
val DarkOnPrimaryContainer = Color(0xFFF3F4F6)
val DarkSecondary = Color(0xFF5FA8D3)          // Calm Steel Blue
val DarkOnSecondary = Color(0xFF07131C)
val DarkSecondaryContainer = Color(0xFF14212B)
val DarkOnSecondaryContainer = Color(0xFFD6EAF7)
val DarkTertiary = Color(0xFFD4B475)           // Restrained Champagne Titanium
val DarkOnTertiary = Color(0xFF141008)
val DarkTertiaryContainer = Color(0xFF211C13)
val DarkOnTertiaryContainer = Color(0xFFF3E2BC)
val DarkOnBackground = Color(0xFFF4F4F6)
val DarkOnSurface = Color(0xFFF4F4F6)
val DarkOnSurfaceVariant = Color(0xFF8E929E)
val DarkOutline = Color(0xFF32323B)
val DarkOutlineVariant = Color(0xFF24242B)
val DarkError = Color(0xFFE27873)
val DarkOnError = Color(0xFF1A0808)
val DarkErrorContainer = Color(0xFF2A1717)
val DarkOnErrorContainer = Color(0xFFF7D5D3)

// Clean Editorial Light Palette (Zero Purple Cast)
val LightBackground = Color(0xFFF7F7F8)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFEEEEF1)
val LightSurfaceElevated = Color(0xFFE4E5EA)
val LightPrimary = Color(0xFF181A20)           // Architectural Ink
val LightOnPrimary = Color(0xFFFFFFFF)
val LightPrimaryContainer = Color(0xFFE6E8ED)
val LightOnPrimaryContainer = Color(0xFF14161B)
val LightSecondary = Color(0xFF2E6F9E)         // Steel Blue
val LightOnSecondary = Color(0xFFFFFFFF)
val LightSecondaryContainer = Color(0xFFE6F0F7)
val LightOnSecondaryContainer = Color(0xFF102A3D)
val LightTertiary = Color(0xFF9E7B34)
val LightOnTertiary = Color(0xFFFFFFFF)
val LightTertiaryContainer = Color(0xFFF6EFE0)
val LightOnTertiaryContainer = Color(0xFF3D2E0E)
val LightOnBackground = Color(0xFF111216)
val LightOnSurface = Color(0xFF111216)
val LightOnSurfaceVariant = Color(0xFF636670)
val LightOutline = Color(0xFFD4D6DC)
val LightOutlineVariant = Color(0xFFE6E7EC)
val LightError = Color(0xFFC53B35)
val LightOnError = Color(0xFFFFFFFF)
val LightErrorContainer = Color(0xFFFBEDEC)
val LightOnErrorContainer = Color(0xFF5C1512)

@Immutable
data class FinoraSemanticColors(
    val isDark: Boolean,
    val income: Color,
    val incomeContainer: Color,
    val expense: Color,
    val expenseContainer: Color,
    val transfer: Color,
    val transferContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val champagne: Color,
    val champagneContainer: Color,
    val accentSteel: Color,
    val surfaceElevated: Color,
    val hairline: Color
)

val DarkFinoraSemantics = FinoraSemanticColors(
    isDark = true,
    income = Color(0xFF4CC38A),
    incomeContainer = Color(0xFF12231B),
    expense = Color(0xFFE27873),
    expenseContainer = Color(0xFF261616),
    transfer = Color(0xFF6BAAD8),
    transferContainer = Color(0xFF13202B),
    warning = Color(0xFFD9A75A),
    warningContainer = Color(0xFF241D11),
    champagne = Color(0xFFD4B475),
    champagneContainer = Color(0xFF1F1A11),
    accentSteel = Color(0xFF5FA8D3),
    surfaceElevated = DarkSurfaceElevated,
    hairline = DarkOutlineVariant
)

val LightFinoraSemantics = FinoraSemanticColors(
    isDark = false,
    income = Color(0xFF187A4B),
    incomeContainer = Color(0xFFE6F4EC),
    expense = Color(0xFFBD3C36),
    expenseContainer = Color(0xFFFBEDEC),
    transfer = Color(0xFF2E6F9E),
    transferContainer = Color(0xFFE6F0F7),
    warning = Color(0xFFB57B1B),
    warningContainer = Color(0xFFFCF3E3),
    champagne = Color(0xFF9E7B34),
    champagneContainer = Color(0xFFF6EFE0),
    accentSteel = Color(0xFF2E6F9E),
    surfaceElevated = LightSurfaceElevated,
    hairline = LightOutlineVariant
)

val LocalFinoraColors = staticCompositionLocalOf { DarkFinoraSemantics }

@Composable
fun incomeColor(): Color = LocalFinoraColors.current.income

@Composable
fun expenseColor(): Color = LocalFinoraColors.current.expense

@Composable
fun transferColor(): Color = LocalFinoraColors.current.transfer
