package pt.lume.fotometro

import androidx.compose.ui.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

data class Paleta(
    val fundo: Color,
    val superficie: Color,
    val superficie2: Color,
    val linha: Color,
    val texto: Color,
    val textoMudo: Color,
    val acento: Color,
    val acento2: Color,
    val laranja: Color,
    val verde: Color,
    val vermelho: Color,
    val aviso: Color,
    val sobreAcento: Color
)

val PaletaClara = Paleta(
    fundo = Color(0xFFF2F5FA),
    superficie = Color(0xF5FFFFFF),
    superficie2 = Color(0xFFE6EAF1),
    linha = Color(0x29344866),
    texto = Color(0xFF1D1D1F),
    textoMudo = Color(0xFF5F6672),
    acento = Color(0xFF0071E3),
    acento2 = Color(0xFF1D99F3),
    laranja = Color(0xFFE85D04),
    verde = Color(0xFF1F9D55),
    vermelho = Color(0xFFE5484D),
    aviso = Color(0xFFB45309),
    sobreAcento = Color.White
)

val PaletaEscura = Paleta(
    fundo = Color(0xFF14171C),
    superficie = Color(0xF21E2228),
    superficie2 = Color(0xFF2A2F36),
    linha = Color(0x24FFFFFF),
    texto = Color(0xFFF5F5F7),
    textoMudo = Color(0xFFA7ADB8),
    acento = Color(0xFF3DAAE9),
    acento2 = Color(0xFF1D99F3),
    laranja = Color(0xFFFF8A3C),
    verde = Color(0xFF4CD07D),
    vermelho = Color(0xFFFF6B6B),
    aviso = Color(0xFFFFB37E),
    sobreAcento = Color(0xFF0B0F14)
)

val LocalPaleta = staticCompositionLocalOf { PaletaClara }

@Composable
fun LumeTheme(escuro: Boolean, content: @Composable () -> Unit) {
    val p = if (escuro) PaletaEscura else PaletaClara
    val scheme = if (escuro) darkColorScheme(
        primary = p.acento, onPrimary = p.sobreAcento, background = p.fundo,
        surface = p.superficie, onSurface = p.texto, onBackground = p.texto,
        surfaceVariant = p.superficie2, onSurfaceVariant = p.textoMudo,
        tertiary = p.laranja, error = p.vermelho, outline = p.linha
    ) else lightColorScheme(
        primary = p.acento, onPrimary = p.sobreAcento, background = p.fundo,
        surface = p.superficie, onSurface = p.texto, onBackground = p.texto,
        surfaceVariant = p.superficie2, onSurfaceVariant = p.textoMudo,
        tertiary = p.laranja, error = p.vermelho, outline = p.linha
    )
    CompositionLocalProvider(LocalPaleta provides p) {
        MaterialTheme(colorScheme = scheme, typography = Typography()) {
            content()
        }
    }
}
