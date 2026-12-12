package com.xaugustx.ai.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.invisibleToUser
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xaugustx.ai.data.AppTheme

/**
 * Paleta completa de un tema visual. Los textos normales de cada paleta
 * cumplen contraste >= 4.5:1 sobre su fondo (verificado por tests en
 * UnitTests.kt); la presencia se distingue ademas con texto, nunca solo
 * con color. Cambiar de tema es cambiar esta paleta en el CompositionLocal:
 * todas las pantallas se recomponen en vivo, sin reiniciar la app.
 */
data class MsnPalette(
    val dark: Boolean,
    val titleDark: Color,
    val titleMid: Color,
    val titleLight: Color,
    val onTitle: Color,
    val titleSubtitle: Color,
    val primary: Color,
    val primaryDark: Color,
    val onPrimary: Color,
    val paneBackground: Color,
    val card: Color,
    val cardPale: Color,
    val userBubble: Color,
    val userBubbleBorder: Color,
    val warnBackground: Color,
    val warnText: Color,
    val infoBackground: Color,
    val border: Color,
    val borderDark: Color,
    val textMain: Color,
    val textMuted: Color,
    val presenceGreen: Color,
    val presenceGreenDark: Color,
    val presenceGrey: Color,
    val nickAssistant: Color,
    val glossPrimary: List<Color>,
    val glossSecondary: List<Color>,
    val glossDisabled: List<Color>,
    val dangerGloss: List<Color>,
    val glossSecondaryText: Color,
    val glossDisabledText: Color,
    val glossDisabledBorder: Color,
    val borderDanger: Color,
    val avatarGradient: List<Color>,
    val okBackground: Color,
    val sideBackground: Color,
    val inputBackground: Color,
    val secondaryContainer: Color,
    val surfaceVariant: Color,
    val tertiary: Color,
)

object MsnPalettes {

    /** MSN Messenger 2003 / Windows XP Luna claro (historico, por defecto). */
    val Msn2003 = MsnPalette(
        dark = false,
        titleDark = Color(0xFF0B3D91),
        titleMid = Color(0xFF1B5BD6),
        // Ajustado desde #4A90F5 para que el texto blanco de la barra cumpla 4.5:1.
        titleLight = Color(0xFF2B6DE8),
        onTitle = Color.White,
        titleSubtitle = Color.White,
        primary = Color(0xFF1450B4),
        primaryDark = Color(0xFF0B3580),
        onPrimary = Color.White,
        paneBackground = Color(0xFFD7E3F2),
        card = Color.White,
        cardPale = Color(0xFFF4F8FC),
        userBubble = Color(0xFFDCEBFF),
        userBubbleBorder = Color(0xFF8FB4E8),
        warnBackground = Color(0xFFFDECEA),
        warnText = Color(0xFF7A1610),
        infoBackground = Color(0xFFFFF6D6),
        border = Color(0xFF8FA8C8),
        borderDark = Color(0xFF5B7CA6),
        textMain = Color(0xFF16233F),
        textMuted = Color(0xFF3D526E),
        presenceGreen = Color(0xFF2FA84F),
        presenceGreenDark = Color(0xFF176B31),
        presenceGrey = Color(0xFF9AA5B1),
        nickAssistant = Color(0xFF1450B4),
        // Paradas del degradado oscuras a proposito: texto blanco >=4.5:1 en todas.
        glossPrimary = listOf(
            Color(0xFF2B6DE8), Color(0xFF1B5BD6), Color(0xFF1450B4), Color(0xFF2B6DE8)
        ),
        glossSecondary = listOf(
            Color(0xFFFFFFFF), Color(0xFFEDF3FA), Color(0xFFD7E3F2)
        ),
        glossDisabled = listOf(Color(0xFFEFF3F8), Color(0xFFD5DEE9)),
        dangerGloss = listOf(
            Color(0xFFD32F2F), Color(0xFFB71C1C), Color(0xFF9E1B1B)
        ),
        glossSecondaryText = Color(0xFF17365F),
        glossDisabledText = Color(0xFF66788C),
        glossDisabledBorder = Color(0xFFAAB6C4),
        borderDanger = Color(0xFF9E1B1B),
        avatarGradient = listOf(
            Color(0xFF2B6DE8), Color(0xFF1B5BD6), Color(0xFF1450B4)
        ),
        okBackground = Color(0xFFEAF3E4),
        sideBackground = Color(0xFFEAF1F9),
        inputBackground = Color.White,
        secondaryContainer = Color(0xFFE3EEFB),
        surfaceVariant = Color(0xFFE8EEF6),
        tertiary = Color(0xFF8A6D00),
    )

    /** Windows Vista Aero oscuro tipo MSN: vidrio azul-negro, cian electrico. */
    val VistaDark = MsnPalette(
        dark = true,
        titleDark = Color(0xFF050A14),
        titleMid = Color(0xFF0A1E3C),
        titleLight = Color(0xFF123A6B),
        onTitle = Color.White,
        titleSubtitle = Color(0xFFCFE8FF),
        primary = Color(0xFF2E9BFF),
        primaryDark = Color(0xFF7FC4FF),
        onPrimary = Color.White,
        paneBackground = Color(0xFF0B1220),
        card = Color(0xFF14253F),
        cardPale = Color(0xFF1B2F4D),
        userBubble = Color(0xFF274B73),
        userBubbleBorder = Color(0xFF5B8CC0),
        warnBackground = Color(0xFF3D1512),
        warnText = Color(0xFFFFD9D2),
        infoBackground = Color(0xFF33300F),
        border = Color(0xFF3D5A85),
        borderDark = Color(0xFF6FA8DC),
        textMain = Color(0xFFEAF3FF),
        textMuted = Color(0xFFB9CFEA),
        presenceGreen = Color(0xFF3DDC68),
        presenceGreenDark = Color(0xFF7EE2A0),
        presenceGrey = Color(0xFFA7B4C4),
        nickAssistant = Color(0xFF7FC4FF),
        glossPrimary = listOf(
            Color(0xFF256FD2), Color(0xFF0B5ED7), Color(0xFF0848A8), Color(0xFF1668CC)
        ),
        glossSecondary = listOf(
            Color(0xFF3A5A87), Color(0xFF2A4468), Color(0xFF1B2F4D)
        ),
        glossDisabled = listOf(Color(0xFF232E42), Color(0xFF1B2536)),
        dangerGloss = listOf(
            Color(0xFFD32F2F), Color(0xFFB71C1C), Color(0xFF9E1B1B)
        ),
        glossSecondaryText = Color(0xFFEAF3FF),
        glossDisabledText = Color(0xFFA8BCD4),
        glossDisabledBorder = Color(0xFF54677F),
        borderDanger = Color(0xFFC62828),
        avatarGradient = listOf(
            Color(0xFF256FD2), Color(0xFF0B5ED7), Color(0xFF083B8C)
        ),
        okBackground = Color(0xFF0F2E1D),
        sideBackground = Color(0xFF0D1830),
        inputBackground = Color(0xFF0F1D33),
        secondaryContainer = Color(0xFF1B2F4D),
        surfaceVariant = Color(0xFF1B2F4D),
        tertiary = Color(0xFFFFD54F),
    )

    fun forTheme(theme: AppTheme): MsnPalette = when (theme) {
        AppTheme.MSN2003 -> Msn2003
        AppTheme.VISTA_DARK -> VistaDark
    }
}

/** Paleta activa del tema elegido; por defecto MSN 2003 historico. */
val LocalMsnPalette = staticCompositionLocalOf { MsnPalettes.Msn2003 }

fun msnColorScheme(palette: MsnPalette) =
    if (palette.dark) {
        darkColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            primaryContainer = palette.secondaryContainer,
            onPrimaryContainer = palette.textMain,
            secondary = palette.primary,
            onSecondary = palette.onPrimary,
            secondaryContainer = palette.secondaryContainer,
            onSecondaryContainer = palette.textMain,
            tertiary = palette.tertiary,
            background = palette.paneBackground,
            onBackground = palette.textMain,
            surface = palette.card,
            onSurface = palette.textMain,
            surfaceVariant = palette.surfaceVariant,
            onSurfaceVariant = palette.textMuted,
            outline = palette.borderDark,
            outlineVariant = palette.border,
            error = Color(0xFFFF8A80),
            onError = Color(0xFF3D1512),
            errorContainer = palette.warnBackground,
            onErrorContainer = palette.warnText,
        )
    } else {
        lightColorScheme(
            primary = palette.primary,
            onPrimary = palette.onPrimary,
            primaryContainer = palette.userBubble,
            onPrimaryContainer = palette.textMain,
            secondary = Color(0xFF2E6DB4),
            onSecondary = palette.onPrimary,
            secondaryContainer = palette.secondaryContainer,
            onSecondaryContainer = palette.textMain,
            tertiary = palette.tertiary,
            background = palette.paneBackground,
            onBackground = palette.textMain,
            surface = palette.card,
            onSurface = palette.textMain,
            surfaceVariant = palette.surfaceVariant,
            onSurfaceVariant = palette.textMuted,
            outline = palette.borderDark,
            outlineVariant = palette.border,
            error = Color(0xFFB3261E),
            onError = Color.White,
            errorContainer = palette.warnBackground,
            onErrorContainer = palette.warnText,
        )
    }

fun msnTypography(): Typography {
    val sans = FontFamily.SansSerif
    val base = Typography()
    return Typography(
        titleLarge = base.titleLarge.copy(fontFamily = sans, fontWeight = FontWeight.Bold),
        titleMedium = base.titleMedium.copy(fontFamily = sans, fontWeight = FontWeight.Bold),
        titleSmall = base.titleSmall.copy(fontFamily = sans, fontWeight = FontWeight.Bold),
        bodyLarge = base.bodyLarge.copy(fontFamily = sans),
        bodyMedium = base.bodyMedium.copy(fontFamily = sans, fontSize = 15.sp),
        bodySmall = base.bodySmall.copy(fontFamily = sans),
        labelLarge = base.labelLarge.copy(fontFamily = sans, fontWeight = FontWeight.SemiBold),
        labelMedium = base.labelMedium.copy(fontFamily = sans, fontWeight = FontWeight.SemiBold),
    )
}

/** Radios pequenos estilo ventana XP/Vista (4-8 dp). */
fun msnShapes() = Shapes(
    extraSmall = RoundedCornerShape(3.dp),
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(6.dp),
    large = RoundedCornerShape(8.dp),
    extraLarge = RoundedCornerShape(8.dp),
)

/**
 * Punto de presencia estilo MSN: verde = modelo local listo para conversar,
 * gris = cargando o sin modelo. El significado nunca va solo en el color:
 * quien lo usa muestra ademas el texto de estado correspondiente.
 */
@Composable
fun MsnPresenceDot(ready: Boolean, description: String, modifier: Modifier = Modifier) {
    val palette = LocalMsnPalette.current
    Box(
        modifier
            .size(14.dp)
            .clip(CircleShape)
            .background(if (ready) palette.presenceGreen else palette.presenceGrey)
            .border(2.dp, Color.White, CircleShape)
            .semantics { contentDescription = description }
    )
}

/** Avatar epoca con emoticono y punto de presencia en la esquina inferior. */
@Composable
fun MsnAvatar(presenceReady: Boolean, presenceDescription: String, modifier: Modifier = Modifier) {
    val palette = LocalMsnPalette.current
    val shape = RoundedCornerShape(6.dp)
    Box(modifier.size(48.dp)) {
        Box(
            Modifier
                .matchParentSize()
                .clip(shape)
                .background(Brush.verticalGradient(palette.avatarGradient))
                .border(1.dp, palette.primaryDark, shape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                ":-)",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                style = TextStyle(shadow = Shadow(palette.primary, offset = androidx.compose.ui.geometry.Offset(1f, 1f), blurRadius = 2f))
            )
        }
        MsnPresenceDot(
            ready = presenceReady,
            description = presenceDescription,
            modifier = Modifier.align(Alignment.BottomEnd)
        )
    }
}

/**
 * Barra de titulo de ventana estilo ventana MSN (XP Luna en claro, Aero
 * oscuro en Vista): degradado con brillo a la izquierda. Los glifos _,
 * cuadrado y X son SOLO visuales: no clicables ni enfocables.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun MsnTitleBar(
    title: String,
    subtitle: String?,
    presenceReady: Boolean,
    presenceLabel: String,
    modifier: Modifier = Modifier,
    onMenuClick: (() -> Unit)? = null,
) {
    val palette = LocalMsnPalette.current
    Box(
        modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(
                    listOf(palette.titleDark, palette.titleMid, palette.titleLight)
                )
            )
            .padding(start = 12.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onMenuClick != null) {
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.White.copy(alpha = 0.18f))
                        .border(1.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(6.dp))
                        .clickable(role = Role.Button) { onMenuClick() }
                        .semantics { contentDescription = "Abrir menu lateral" },
                    contentAlignment = Alignment.Center
                ) {
                    Text("☰", color = palette.onTitle, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                }
                Box(Modifier.size(8.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = palette.onTitle,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(shadow = Shadow(palette.titleDark, offset = androidx.compose.ui.geometry.Offset(1f, 1f), blurRadius = 2f))
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        color = palette.titleSubtitle,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            MsnPresenceDot(ready = presenceReady, description = presenceLabel)
            Text(
                presenceLabel,
                color = palette.onTitle,
                fontSize = 11.sp,
                modifier = Modifier.padding(start = 5.dp, end = 10.dp)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.semantics { invisibleToUser() }
            ) {
                listOf("–", "□", "×").forEach { glyph ->
                    Box(
                        Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color.White.copy(alpha = 0.18f))
                            .border(1.dp, Color.White.copy(alpha = 0.65f), RoundedCornerShape(3.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(glyph, color = palette.onTitle, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/**
 * Boton glosado estilo ventana (Luna claro / Aero oscuro segun paleta):
 * degradado vertical con brillo arriba, borde y 48 dp tactiles minimos.
 */
@Composable
fun MsnGlossButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = true,
    danger: Boolean = false,
) {
    val palette = LocalMsnPalette.current
    val shape = RoundedCornerShape(5.dp)
    val brush = when {
        !enabled -> Brush.verticalGradient(palette.glossDisabled)
        danger -> Brush.verticalGradient(palette.dangerGloss)
        primary -> Brush.verticalGradient(palette.glossPrimary)
        else -> Brush.verticalGradient(palette.glossSecondary)
    }
    val borderColor = when {
        !enabled -> palette.glossDisabledBorder
        danger -> palette.borderDanger
        primary -> palette.primaryDark
        else -> palette.borderDark
    }
    val textColor = when {
        !enabled -> palette.glossDisabledText
        danger || primary -> palette.onPrimary
        else -> palette.glossSecondaryText
    }
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(brush)
            .border(1.dp, borderColor, shape)
            .clickable(enabled = enabled, role = Role.Button) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text,
            color = textColor,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        )
    }
}

/** Superficie estilo ventana: fondo de la paleta, borde y esquinas pequenas. */
@Composable
fun MsnCard(
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val palette = LocalMsnPalette.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(4.dp),
        color = containerColor ?: palette.card,
        border = BorderStroke(1.dp, palette.border),
        shadowElevation = 1.dp,
    ) {
        content()
    }
}

data class MsnTabItem(val label: String, val glyph: String)

/** Barra inferior estilo taskbar (conservada; la navegacion actual es el menu lateral). */
@Composable
fun MsnTaskBar(
    items: List<MsnTabItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMsnPalette.current
    val shape = RoundedCornerShape(4.dp)
    Row(
        modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(
                    listOf(palette.titleDark, palette.titleMid, palette.titleLight)
                )
            )
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { index, item ->
            val isSelected = index == selectedIndex
            val brush = if (isSelected) {
                Brush.verticalGradient(palette.glossPrimary)
            } else {
                Brush.verticalGradient(listOf(palette.titleMid, palette.titleDark))
            }
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(shape)
                    .background(brush)
                    .border(
                        1.dp,
                        if (isSelected) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.30f),
                        shape
                    )
                    .clickable(role = Role.Tab) { onSelect(index) }
                    .semantics { selected = isSelected },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        item.glyph,
                        color = palette.onTitle,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                    Text(
                        item.label,
                        color = palette.onTitle,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
