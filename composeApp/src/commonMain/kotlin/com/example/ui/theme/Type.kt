package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.shared.generated.resources.Res
import com.example.shared.generated.resources.jetbrains_mono
import com.example.shared.generated.resources.plus_jakarta_sans
import org.jetbrains.compose.resources.Font

@Composable
fun rememberPlusJakartaSansFamily(): FontFamily {
    val regular = Font(Res.font.plus_jakarta_sans, FontWeight.Normal)
    val medium = Font(Res.font.plus_jakarta_sans, FontWeight.Medium)
    val semiBold = Font(Res.font.plus_jakarta_sans, FontWeight.SemiBold)
    val bold = Font(Res.font.plus_jakarta_sans, FontWeight.Bold)
    return remember(regular, medium, semiBold, bold) {
        FontFamily(regular, medium, semiBold, bold)
    }
}

@Composable
fun rememberJetBrainsMonoFamily(): FontFamily {
    val regular = Font(Res.font.jetbrains_mono, FontWeight.Normal)
    val medium = Font(Res.font.jetbrains_mono, FontWeight.Medium)
    return remember(regular, medium) {
        FontFamily(regular, medium)
    }
}

@Composable
fun rememberAppTypography(): Typography {
    val plusJakartaSans = rememberPlusJakartaSansFamily()
    return remember(plusJakartaSans) {
        Typography(
            headlineMedium = TextStyle(
                fontFamily = plusJakartaSans,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                lineHeight = 30.sp,
                letterSpacing = (-0.2).sp,
            ),
            headlineSmall = TextStyle(
                fontFamily = plusJakartaSans,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                lineHeight = 26.sp,
            ),
            titleLarge = TextStyle(
                fontFamily = plusJakartaSans,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
                lineHeight = 24.sp,
                letterSpacing = (-0.1).sp,
            ),
            titleMedium = TextStyle(
                fontFamily = plusJakartaSans,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                lineHeight = 22.sp,
                letterSpacing = (-0.05).sp,
            ),
            titleSmall = TextStyle(
                fontFamily = plusJakartaSans,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            ),
            bodyLarge = TextStyle(
                fontFamily = plusJakartaSans,
                fontWeight = FontWeight.Normal,
                fontSize = 15.sp,
                lineHeight = 22.sp,
            ),
            bodyMedium = TextStyle(
                fontFamily = plusJakartaSans,
                fontWeight = FontWeight.Normal,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            ),
            bodySmall = TextStyle(
                fontFamily = plusJakartaSans,
                fontWeight = FontWeight.Normal,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            ),
            labelLarge = TextStyle(
                fontFamily = plusJakartaSans,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.1.sp,
            ),
            labelMedium = TextStyle(
                fontFamily = plusJakartaSans,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                letterSpacing = 0.15.sp,
            ),
            labelSmall = TextStyle(
                fontFamily = plusJakartaSans,
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                letterSpacing = 0.2.sp,
            ),
        )
    }
}

val LocalMonoTextStyle = staticCompositionLocalOf {
    TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    )
}

val MonoTextStyle: TextStyle
    @Composable
    get() = LocalMonoTextStyle.current
