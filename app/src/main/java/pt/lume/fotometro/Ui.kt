package pt.lume.fotometro

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Cartão de vidro líquido: translúcido, cantos grandes, brilho na borda. */
@Composable
fun Cartao(
    modifier: Modifier = Modifier,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalPaleta.current
    val forma = RoundedCornerShape(30.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(forma)
            .background(
                Brush.linearGradient(
                    listOf(p.superficie, p.superficie.copy(alpha = p.superficie.alpha * 0.82f))
                )
            )
            .border(1.dp, p.linha, forma)
            .padding(padding),
        content = content
    )
}

@Composable
fun Segmentado(
    opcoes: List<String>,
    sel: Int,
    modifier: Modifier = Modifier,
    onChange: (Int) -> Unit
) {
    val p = LocalPaleta.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(p.superficie2)
            .border(1.dp, p.linha, RoundedCornerShape(999.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        opcoes.forEachIndexed { i, rotulo ->
            val on = i == sel
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (on) p.superficie else Color.Transparent)
                    .clickable { onChange(i) }
                    .padding(vertical = 9.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    rotulo,
                    color = if (on) p.texto else p.textoMudo,
                    fontSize = 12.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    lineHeight = 14.sp
                )
            }
        }
    }
}

@Composable
fun Botao(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fundo: Color? = null,
    corTexto: Color? = null,
    ativo: Boolean = true,
    padding: PaddingValues = PaddingValues(vertical = 12.dp, horizontal = 10.dp)
) {
    val p = LocalPaleta.current
    val bg = fundo ?: p.superficie2
    val inter = remember { MutableInteractionSource() }
    val premido by inter.collectIsPressedAsState()
    val escala by animateFloatAsState(if (premido) 0.96f else 1f, label = "press")
    val forma = RoundedCornerShape(999.dp)
    Box(
        modifier = modifier
            .graphicsLayer { scaleX = escala; scaleY = escala }
            .clip(forma)
            .background(if (ativo) bg else p.superficie2)
            .border(1.dp, if (fundo == null) p.linha else Color.Transparent, forma)
            .clickable(interactionSource = inter, indication = null, enabled = ativo, onClick = onClick)
            .padding(padding),
        contentAlignment = Alignment.Center
    ) {
        Text(
            texto,
            color = if (ativo) (corTexto ?: p.texto) else p.textoMudo,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp
        )
    }
}

@Composable
fun Rotulo(texto: String, modifier: Modifier = Modifier, cor: Color? = null, tamanho: Int = 11) {
    val p = LocalPaleta.current
    Text(
        texto.uppercase(),
        modifier = modifier,
        color = cor ?: p.textoMudo,
        fontSize = tamanho.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp
    )
}

@Composable
fun ValorMono(texto: String, tamanho: Int, cor: Color, modifier: Modifier = Modifier) {
    Text(
        texto,
        modifier = modifier,
        color = cor,
        fontSize = tamanho.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        lineHeight = (tamanho * 1.05).sp,
        maxLines = 1
    )
}

@Composable
fun Chip(texto: String, modifier: Modifier = Modifier, cor: Color? = null) {
    val p = LocalPaleta.current
    Text(
        texto,
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(p.superficie2.copy(alpha = 0.75f))
            .border(1.dp, p.linha, RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        color = cor ?: p.textoMudo,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold
    )
}
