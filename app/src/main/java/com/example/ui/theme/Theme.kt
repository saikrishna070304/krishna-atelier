package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val AtelierDarkColorScheme = darkColorScheme(
    primary = ChampagneGold,
    surfaceContainer = Color(0xff1a1816),
    surfaceContainerLow = Color(0xff171614),
    surfaceContainerHigh = Color(0xff27231f),
    surfaceContainerHighest = Color(0xff302b25),
    onPrimary = EspressoInk,
    primaryContainer = ChampagneDarkContainer,
    onPrimaryContainer = WarmAlabaster,
    secondary = TerracottaLight,
    onSecondary = EspressoInk,
    secondaryContainer = Color(0xff4B3A25),
    onSecondaryContainer = WarmAlabaster,
    tertiary = SageLight,
    onTertiary = EspressoInk,
    background = ObsidianSurface,
    onBackground = WarmAlabaster,
    surface = EspressoInk,
    onSurface = WarmAlabaster,
    surfaceVariant = CharcoalContainer,
    onSurfaceVariant = OutlineStone,
    outline = OutlineDark,
    error = ErrorCoral,
    onError = EspressoInk,
)

private val AtelierLightColorScheme = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = Color.White,
    primaryContainer = TerracottaContainer,
    onPrimaryContainer = EspressoInk,
    secondary = ChampagneMuted,
    onSecondary = Color.White,
    secondaryContainer = SoftStone,
    onSecondaryContainer = EspressoInk,
    tertiary = SageAccent,
    onTertiary = Color.White,
    background = WarmAlabaster,
    onBackground = EspressoInk,
    surface = LinenSurface,
    onSurface = EspressoInk,
    surfaceVariant = SoftStone,
    onSurfaceVariant = MutedTaupe,
    outline = OutlineStone,
    error = ErrorCrimson,
    onError = Color.White,
)

@Composable
fun AtelierTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    variant:String="Gold",
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        variant=="Black" -> AtelierDarkColorScheme.copy(background=Color.Black,surface=Color(0xff090909),
            surfaceVariant=Color(0xff1b1b1b),primary=ChampagneGold)
        variant=="Merlot" -> AtelierDarkColorScheme.copy(background=Color(0xff190e16),surface=Color(0xff25121e),
            surfaceVariant=Color(0xff411e30),primary=Color(0xffffca9f),primaryContainer=Color(0xff62253d))
        variant=="Midnight" -> AtelierDarkColorScheme.copy(background=Color(0xff0b1020),surface=Color(0xff101b32),
            surfaceVariant=Color(0xff1a2945),primary=Color(0xffbacfff),primaryContainer=Color(0xff28395b))
        darkTheme -> AtelierDarkColorScheme
        else -> AtelierLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AtelierTypography,
        content = content,
    )
}

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    AtelierTheme(
        darkTheme = darkTheme,
        dynamicColor = dynamicColor,
        content = content,
    )
}
