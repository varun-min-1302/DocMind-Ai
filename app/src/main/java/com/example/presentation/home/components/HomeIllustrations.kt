package com.example.presentation.home.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SwissArchival

/**
 * Minimalist Swiss Archival line-art vector illustrations.
 * Adapts automatically between Light Warm Alabaster and Dark Warm Charcoal modes.
 */
@Composable
fun HeroDocumentIllustration(
    modifier: Modifier = Modifier
) {
    val swiss = SwissArchival.palette
    Box(
        modifier = modifier.size(width = 96.dp, height = 108.dp),
        contentAlignment = Alignment.Center
    ) {
        // Back paper sheet
        Box(
            modifier = Modifier
                .size(width = 64.dp, height = 84.dp)
                .offset(x = (-6).dp, y = (-4).dp)
                .rotate(-5f)
                .clip(RoundedCornerShape(8.dp))
                .background(swiss.paperRecessed)
                .border(1.dp, swiss.hairline, RoundedCornerShape(8.dp))
        )

        // Foreground archival sheet with lines
        Box(
            modifier = Modifier
                .size(width = 68.dp, height = 88.dp)
                .offset(x = 4.dp, y = 2.dp)
                .rotate(3f)
                .clip(RoundedCornerShape(8.dp))
                .background(swiss.paper)
                .border(1.dp, swiss.hairline, RoundedCornerShape(8.dp))
                .padding(10.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(swiss.accent)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(swiss.hairline)
                )
                Spacer(modifier = Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.85f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(swiss.hairline)
                )
                Spacer(modifier = Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.62f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(swiss.hairline)
                )
            }
        }
    }
}

@Composable
fun EmptyVaultIllustration(
    modifier: Modifier = Modifier
) {
    val swiss = SwissArchival.palette
    Box(
        modifier = modifier.size(width = 112.dp, height = 78.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f + 6.dp.toPx()

            // Subtle architectural paper stack behind folder
            drawRoundRect(
                color = swiss.paperRecessed,
                topLeft = Offset(cx - 26.dp.toPx(), cy - 26.dp.toPx()),
                size = Size(52.dp.toPx(), 40.dp.toPx()),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )
            drawRoundRect(
                color = swiss.hairline,
                topLeft = Offset(cx - 26.dp.toPx(), cy - 26.dp.toPx()),
                size = Size(52.dp.toPx(), 40.dp.toPx()),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                style = Stroke(width = 1.dp.toPx())
            )

            // Crisp folder silhouette
            val folderPath = Path().apply {
                val left = cx - 32.dp.toPx()
                val top = cy - 16.dp.toPx()
                val right = cx + 32.dp.toPx()
                val bottom = cy + 20.dp.toPx()
                moveTo(left + 4.dp.toPx(), top)
                lineTo(cx - 8.dp.toPx(), top)
                lineTo(cx - 2.dp.toPx(), top + 6.dp.toPx())
                lineTo(right - 4.dp.toPx(), top + 6.dp.toPx())
                lineTo(right, top + 10.dp.toPx())
                lineTo(right, bottom - 4.dp.toPx())
                lineTo(right - 4.dp.toPx(), bottom)
                lineTo(left + 4.dp.toPx(), bottom)
                lineTo(left, bottom - 4.dp.toPx())
                lineTo(left, top + 4.dp.toPx())
                close()
            }
            drawPath(folderPath, color = swiss.paper)
            drawPath(
                folderPath,
                color = swiss.ink,
                style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
            )

            // Signature accent bookmark tab
            drawCircle(
                color = swiss.accent,
                radius = 4.dp.toPx(),
                center = Offset(cx + 18.dp.toPx(), cy + 8.dp.toPx())
            )
        }

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-10).dp, y = 2.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(swiss.paper)
                .border(1.dp, swiss.hairline, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Description,
                contentDescription = null,
                tint = swiss.inkSecondary,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}
