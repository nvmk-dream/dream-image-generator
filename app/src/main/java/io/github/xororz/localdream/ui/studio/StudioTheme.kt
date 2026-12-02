package io.github.xororz.localdream.ui.studio

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.github.xororz.localdream.R

val ObsidianBg = Color(0xFF0A0D16)
val ObsidianSurface = Color(0xFF121727)
val ObsidianCard = Color(0xFF0D1426).copy(alpha = 0.62f)
val GlassCardBorder = Color.White.copy(alpha = 0.22f)
val GlassInputBg = Color(0xFF090F1E).copy(alpha = 0.54f)
val GlassBarBg = Color(0xFF0A1020).copy(alpha = 0.72f)
val VioletAccent = Color(0xFF8B5CF6)
val CyanAccent = Color(0xFF06B6D4)
val EmeraldOk = Color(0xFF10B981)
val AmberWarn = Color(0xFFF59E0B)
val RoseError = Color(0xFFF43F5E)

private val StudioColorScheme = darkColorScheme(
    primary = VioletAccent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF2D1E5F),
    onPrimaryContainer = Color(0xFFEDE9FE),
    secondary = CyanAccent,
    onSecondary = Color(0xFF022C36),
    secondaryContainer = Color(0xFF0E3A4A),
    onSecondaryContainer = Color(0xFFCFFAFE),
    tertiary = EmeraldOk,
    background = ObsidianBg,
    onBackground = Color(0xFFF8FAFC),
    surface = ObsidianSurface,
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = Color(0xFF141C32),
    onSurfaceVariant = Color(0xFFCBD5E1),
    outline = Color(0xFF475569),
    error = RoseError,
)

private val StudioTypography = Typography(
    headlineSmall = TextStyle(fontSize = 21.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun DreamStudioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StudioColorScheme,
        typography = StudioTypography,
        content = content,
    )
}

@Composable
fun FeatherStudioBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier.fillMaxSize().background(ObsidianBg)) {
        Image(
            painter = painterResource(id = R.drawable.bg_studio_feather),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color(0x88060913),
                            Color(0x55080D1B),
                            Color(0x99060913),
                        ),
                    ),
                ),
        )
        content()
    }
}

@Composable
fun glassTextFieldColors(): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = GlassInputBg,
    unfocusedContainerColor = GlassInputBg,
    disabledContainerColor = GlassInputBg.copy(alpha = 0.25f),
    focusedBorderColor = CyanAccent,
    unfocusedBorderColor = GlassCardBorder,
    disabledBorderColor = GlassCardBorder.copy(alpha = 0.25f),
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    disabledTextColor = Color(0xFF94A3B8),
    focusedLabelColor = CyanAccent,
    unfocusedLabelColor = Color(0xFFCBD5E1),
    cursorColor = CyanAccent,
)
