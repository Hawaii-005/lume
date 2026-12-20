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
    val gradienteFundo: List<Color>,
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
    fundo = Color(0xFFF6F1FB),
    gradienteFundo = listOf(Color(0xFFFFE4F6), Color(0xFFDCEBFF), Color(0xFFD9FBEA)),
    superficie = Color(0xB8FFFFFF),
    superficie2 = Color(0xFFE6EAF3),
    linha = Color(0xD9FFFFFF),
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
    fundo = Color(0xFF12141F),
    gradienteFundo = listOf(Color(0xFF1E1B2E), Color(0xFF0F172A), Color(0xFF0C1A1A)),
    superficie = Color(0xB31E2232),
    superficie2 = Color(0xFF2A2F40),
    linha = Color(0x40FFFFFF),
    texto = Color(0xFFF5F5F7),
    textoMudo = Color(0xFFA7ADB8),
    acento = Color(0xFF2E9BFF),
    acento2 = Color(0xFF3DAAE9),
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
