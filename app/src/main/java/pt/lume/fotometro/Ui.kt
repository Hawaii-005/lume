package pt.lume.fotometro

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Cartao(
    modifier: Modifier = Modifier,
    padding: Dp = 14.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalPaleta.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = p.superficie,
        border = BorderStroke(1.dp, p.linha)
    ) {
        Column(Modifier.padding(padding), content = content)
    }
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
            .clip(RoundedCornerShape(16.dp))
            .background(p.superficie2)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        opcoes.forEachIndexed { i, rotulo ->
            val on = i == sel
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(13.dp))
                    .background(if (on) p.superficie else Color.Transparent)
                    .clickable { onChange(i) }
                    .padding(vertical = 9.dp, horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    rotulo,
                    color = if (on) p.texto else p.textoMudo,
                    fontSize = 12.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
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
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = if (ativo) bg else p.superficie2,
        border = if (fundo == null) BorderStroke(1.dp, p.linha) else null,
        onClick = onClick,
        enabled = ativo
    ) {
        Box(Modifier.padding(padding), contentAlignment = Alignment.Center) {
            Text(
                texto,
                color = if (ativo) (corTexto ?: p.texto) else p.textoMudo,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )
        }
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
fun RowScope.Peso(conteudo: @Composable () -> Unit) {
    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { conteudo() }
}
