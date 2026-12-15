package org.samillimed.app.ui.book

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.samillimed.app.data.branding.Brand
import org.samillimed.app.ui.branding.LogoPlate
import org.samillimed.app.ui.theme.NotebookHand
import org.samillimed.app.ui.theme.NotebookMono
import kotlin.math.max
import kotlin.math.min

private val Cream = Color(0xFFF6EBCB)

/**
 * The closed book. It is the first thing you see: a cloth cover with the spiral on the left and a
 * "tap to open" line. Tapping swings the cover open onto whatever comes next (the sign-in page, or
 * the contents). It plays on a fresh launch only, so turning the phone does not close the book.
 */
@Composable
fun BookCoverHost(
    playCover: Boolean,
    onOpened: () -> Unit,
    content: @Composable () -> Unit,
) {
    var opened by rememberSaveable { mutableStateOf(!playCover) }
    var gone by rememberSaveable { mutableStateOf(!playCover) }
    val progress = remember { Animatable(if (opened) 1f else 0f) }
    val context = LocalContext.current

    LaunchedEffect(opened) {
        if (opened && !gone) {
            if (animationsOff(context)) {
                progress.snapTo(1f)
            } else {
                progress.animateTo(1f, tween(750, easing = FastOutSlowInEasing))
            }
            gone = true
            onOpened()
        }
    }

    Box(Modifier.fillMaxSize()) {
        content()
        if (!gone) {
            CoverFace(progress = progress.value, canTap = !opened, onTap = { opened = true })
        }
    }
}

@Composable
private fun CoverFace(progress: Float, canTap: Boolean, onTap: () -> Unit) {
    val density = LocalDensity.current.density
    val context = LocalContext.current
    val cloth = bookCloth()
    val source = remember { MutableInteractionSource() }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                transformOrigin = TransformOrigin(0f, 0.5f)
                cameraDistance = 18f * density
                rotationY = -100f * progress
                alpha = if (progress > 0.8f) ((1f - progress) / 0.2f).coerceIn(0f, 1f) else 1f
            }
            .background(cloth)
            .clickable(
                interactionSource = source,
                indication = null,
                enabled = canTap,
                onClickLabel = "Open the book",
                role = Role.Button,
                onClick = onTap,
            ),
    ) {
        // Cloth shading, gold border, binding with rings and the elastic band.
        Canvas(Modifier.fillMaxSize()) {
            drawRect(
                Brush.radialGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.38f)),
                    center = Offset(size.width * 0.58f, size.height * 0.45f),
                    radius = max(size.width, size.height) * 0.85f,
                ),
            )
            val binding = 44.dp.toPx()
            drawRect(Color.Black.copy(alpha = 0.28f), Offset.Zero, Size(binding, size.height))
            val band = 14.dp.toPx()
            drawRect(
                Color.Black.copy(alpha = 0.45f),
                Offset(size.width - 46.dp.toPx(), 0f),
                Size(band, size.height),
            )
            val step = 30.dp.toPx()
            var y = step / 2f
            while (y < size.height) {
                drawCircle(Color.Black.copy(alpha = 0.55f), 4.dp.toPx(), Offset(binding * 0.62f, y))
                drawRoundRect(
                    Color.Black.copy(alpha = 0.35f),
                    topLeft = Offset(binding * 0.1f, y - 2.dp.toPx()),
                    size = Size(binding * 1.05f, 6.dp.toPx()),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                )
                drawRoundRect(
                    Color(0xFFD9DED8),
                    topLeft = Offset(binding * 0.1f, y - 3.dp.toPx()),
                    size = Size(binding * 1.05f, 5.dp.toPx()),
                    cornerRadius = CornerRadius(2.5.dp.toPx()),
                )
                y += step
            }
        }

        Column(
            Modifier
                .align(Alignment.Center)
                .padding(start = 44.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (Brand.logo != null) {
                LogoPlate(size = 96.dp)
                Spacer(Modifier.height(18.dp))
            }
            Text(
                if (Brand.name.isNotBlank()) Brand.name else "SamilliMed",
                style = TextStyle(
                    fontFamily = NotebookHand,
                    fontWeight = FontWeight.Bold,
                    fontSize = if (Brand.name.length > 18) 40.sp else 54.sp,
                    lineHeight = if (Brand.name.length > 18) 44.sp else 58.sp,
                    color = Cream,
                    textAlign = TextAlign.Center,
                ),
            )
            if (Brand.name.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "POWERED BY SAMILLIMED",
                    style = TextStyle(
                        fontFamily = NotebookMono,
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp,
                        letterSpacing = 1.5.sp,
                        color = Cream.copy(alpha = 0.6f),
                        textAlign = TextAlign.Center,
                    ),
                )
            }
        }

        val pulse: Float = if (animationsOff(context)) {
            1f
        } else {
            val t = rememberInfiniteTransition(label = "tap")
            t.animateFloat(
                initialValue = 0.45f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Reverse),
                label = "tapPulse",
            ).value
        }
        Text(
            "TAP TO OPEN",
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 44.dp, bottom = 40.dp)
                .alpha(pulse),
            style = TextStyle(
                fontFamily = NotebookMono,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                letterSpacing = 2.sp,
                color = Cream.copy(alpha = 0.85f),
            ),
        )
    }
}
