package com.kanka.os.core.designsystem

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF8FA8FF), onPrimary = Color(0xFF0B1B5C),
    primaryContainer = Color(0xFF2A3F9E),
    background = Color(0xFF0B0D12), surface = Color(0xFF0B0D12),
    surfaceContainer = Color(0xFF1A1E27), surfaceContainerHigh = Color(0xFF222733),
    onSurface = Color(0xFFE6E8EE), onBackground = Color(0xFFE6E8EE),
)
private val LightScheme = lightColorScheme(
    primary = Color(0xFF3A57D6),
    background = Color(0xFFF2F3F7), surface = Color(0xFFF2F3F7),
    surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFE8EAF0),
)

val KankaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp), large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

private val KankaTypography = Typography(
    headlineLarge = TextStyle(fontSize = 34.sp, lineHeight = 40.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold),
)

@Composable
fun KankaTheme(dynamic: Boolean = true, dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val scheme = when {
        dynamic && Build.VERSION.SDK_INT >= 31 ->
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> DarkScheme
        else -> LightScheme
    }
    MaterialTheme(colorScheme = scheme, typography = KankaTypography, shapes = KankaShapes, content = content)
}
