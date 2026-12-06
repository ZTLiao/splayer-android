package com.splayer.android.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.ImageRequest
import com.splayer.android.data.model.ThemeMode
import com.splayer.android.di.AppContainer

// 铜管/唱针暖色：作为第二强调，平衡封面派生的冷色主色，避免满屏单一幽紫。
private val CopperDark = Color(0xFFD99A6C)
private val CopperLight = Color(0xFF9C5A2E)

/** 音乐化字体：标题略紧、字重更明确，像唱片内页排版。 */
private val MusicTypography = Typography().copy(
    headlineLarge = TextStyle(fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontWeight = FontWeight.Medium),
    labelLarge = TextStyle(fontWeight = FontWeight.Medium, letterSpacing = 0.1.sp)
)

@Composable
fun SPlayerTheme(container: AppContainer, content: @Composable () -> Unit) {
    val settings by container.settings.settings.collectAsState()
    val snapshot by container.player.snapshot.collectAsState()
    val context = LocalContext.current
    val dark = when (settings.themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.AUTO -> isSystemInDarkTheme()
    }
    var seed by remember { mutableStateOf(Color(0xFF7C4DFF)) }
    LaunchedEffect(snapshot.song?.cover, settings.coverColor, dark) {
        val cover = snapshot.song?.cover ?: return@LaunchedEffect
        if (!settings.coverColor) return@LaunchedEffect
        runCatching {
            val result = context.imageLoader.execute(
                ImageRequest.Builder(context).data(cover).allowHardware(false).size(200).build()
            )
            val bitmap = result.drawable?.toBitmap() ?: return@LaunchedEffect
            val palette = Palette.from(bitmap).generate()
            val color = palette.getVibrantColor(palette.getMutedColor(0xFF7C4DFF.toInt()))
            seed = Color(color)
        }
    }
    val onSeed = if (seed.luminance() > 0.55f) Color(0xFF141218) else Color.White
    val copper = if (dark) CopperDark else CopperLight
    val onCopper = if (copper.luminance() > 0.55f) Color(0xFF141218) else Color.White
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 && settings.dynamicColor -> {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        dark -> darkColorScheme(
            primary = seed,
            onPrimary = onSeed,
            // 次级色带一点铜管暖味，像灯光打在唱机上
            secondary = seed.copy(alpha = 0.78f),
            onSecondary = onSeed,
            tertiary = copper,
            onTertiary = onCopper,
            // 背景微暖而非纯黑，像暗房里的黑胶，避免死板的灰
            background = Color(0xFF0C0A10),
            surface = Color(0xFF16141B),
            surfaceContainer = Color(0xFF1E1B24),
            surfaceContainerHigh = Color(0xFF27232E),
            surfaceContainerLowest = Color(0xFF09080C),
            outlineVariant = Color(0xFF3A3540)
        )
        else -> lightColorScheme(
            primary = seed,
            onPrimary = onSeed,
            secondary = seed.copy(alpha = 0.82f),
            onSecondary = onSeed,
            tertiary = copper,
            onTertiary = onCopper,
            // 浅色底带一点纸张暖调，像唱片封套的内页
            background = Color(0xFFFAF8FC),
            surface = Color(0xFFFFFFFF),
            surfaceContainer = Color(0xFFF2EFF6),
            surfaceContainerHigh = Color(0xFFEBE7F1),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            outlineVariant = Color(0xFFDDD8E4)
        )
    }
    MaterialTheme(colorScheme = scheme, typography = MusicTypography, content = content)
}
