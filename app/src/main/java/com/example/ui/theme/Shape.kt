package com.example.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Material 3 Expressive Shape scale for DocMind AI.
 * Provides intentional shape variation across components:
 * - extraSmall: status badges, tags, metadata chips
 * - small: filter chips, text input fields
 * - medium: document list items, citation cards, message surfaces
 * - large: dialogs, bottom sheets, feature containers
 * - extraLarge: search bars, prominent primary action buttons
 * - full: circular buttons, icon containers
 */
val Shapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

val CircleContainerShape = CircleShape
