package pt.lume.fotometro

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun EcraInicio(estado: LumeEstado) {
    val p = LocalPaleta.current
    val ctx = LocalContext.current
    var temPermissao by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { temPermissao = it }
    LaunchedEffect(estado.fonte) {
        if (estado.fonte != Fonte.SENSOR && !temPermissao) launcher.launch(Manifest.permission.CAMERA)
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Lume", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = p.texto)
            Text(".", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = p.acento2)
            Spacer(Modifier.weight(1f))
            Text(
                "M · UNIVERSAL",
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = p.textoMudo
            )
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Segmentado(
                listOf("Incidente", "Traseira", "Frontal"),
                estado.fonte.ordinal,
                Modifier.padding(top = 4.dp)
            ) { estado.definirFonte(Fonte.entries[it]) }

            CartaoCombinacao(estado)
            CartaoArco(estado)
            if (estado.fonte == Fonte.SENSOR) CartaoSensor(estado)
            else CartaoCamara(estado, temPermissao) { launcher.launch(Manifest.permission.CAMERA) }
            CartaoFerramentas(estado)
            CartaoRodas(estado)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Botao(
                    "Aplicar", { estado.aplicarSugestao() }, Modifier.weight(1.1f),
                    fundo = p.acento, corTexto = p.sobreAcento
                )
                Botao("Guardar", { estado.guardarMedicao() }, Modifier.weight(0.9f))
                Botao("CSV", {
                    val path = exportarCsv(ctx, estado)
                    Toast.makeText(ctx, "CSV guardado: $path", Toast.LENGTH_LONG).show()
                }, Modifier.weight(0.7f))
            }
            Spacer(Modifier.height(96.dp))
        }
    }
}

private fun modoTexto(e: LumeEstado): String {
    val base = when {
        e.fonte == Fonte.SENSOR && e.pontos.isNotEmpty() -> "MULTIPONTO · MÉDIA DE ${e.pontos.size} PONTOS"
        e.fonte == Fonte.SENSOR -> "INCIDENTE · SENSOR DE LUZ"
        e.pontos.size > 1 -> "MULTIPONTO · MÉDIA DE ${e.pontos.size} PONTOS"
        e.pontos.size == 1 -> "PONTUAL · 1 PONTO"
        e.fonte == Fonte.FRONTAL -> "REFLETIDA · CÂMARA FRONTAL"
        else -> "REFLETIDA · CÂMARA TRASEIRA"
    }
    return base + if (e.bloqueado) " · FIXO" else ""
}

@Composable
private fun CartaoCombinacao(estado: LumeEstado) {
    val p = LocalPaleta.current
    val valido = estado.evValido
    val d = estado.desvioAtual()
    Cartao {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Rotulo(modoTexto(estado), Modifier.weight(1f), cor = p.acento, tamanho = 11)
            Botao(
                if (estado.bloqueado) "Fixo" else "Bloquear",
                { estado.alternarBloqueio() },
                fundo = if (estado.bloqueado) p.laranja else null,
                corTexto = if (estado.bloqueado) p.sobreAcento else p.texto,
                padding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                ValorMono("f/${fmtAbertura(estado.abertura)}", 29, p.texto)
                Rotulo("Abertura", Modifier.padding(top = 3.dp))
            }
            Column(Modifier.weight(1.2f), horizontalAlignment = Alignment.CenterHorizontally) {
                ValorMono(estado.tempo.rotulo, 34, p.laranja)
                Rotulo("Velocidade", Modifier.padding(top = 3.dp))
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                ValorMono(estado.iso.toString(), 29, p.texto)
                Rotulo("ISO", Modifier.padding(top = 3.dp))
            }
        }

        Canvas(Modifier.fillMaxWidth().height(20.dp).padding(top = 6.dp)) {
            val h = size.height
            val barH = 8.dp.toPx()
            val top = (h - barH) / 2
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    listOf(p.vermelho, p.aviso, p.verde, p.aviso, p.vermelho),
                    startX = 0f, endX = size.width
                ),
                topLeft = Offset(0f, top),
                size = Size(size.width, barH),
                cornerRadius = CornerRadius(barH / 2)
            )
            val frac = ((d.coerceIn(-3.0, 3.0) + 3.0) / 6.0).toFloat()
            val x = frac * size.width
            drawRoundRect(
                color = p.texto,
                topLeft = Offset((x - 2.dp.toPx()).coerceIn(0f, size.width - 4.dp.toPx()), 0f),
                size = Size(4.dp.toPx(), h),
                cornerRadius = CornerRadius(2.dp.toPx())
            )
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("−3", "−2", "−1", "0", "+1", "+2", "+3").forEach {
                Text(it, fontSize = 10.sp, color = p.textoMudo, fontFamily = FontFamily.Monospace)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(if (estado.calibrado(estado.fonte)) "Margem ±10% · calibrado" else "Margem ±30% · sem calibrar")
            if (estado.cintilacao) Chip("Luz instável · cintilação", cor = p.aviso)
        }

        val tSug = Exposicao.tempoSugerido(
            if (valido) estado.evCena else 12.0, estado.iso, estado.abertura,
            estado.comp, estado.nd, if (estado.cpl) Exposicao.CPL_PARAGENS else 0.0
        )
        val fora = valido && (tSug > 60.0 || tSug < 1.0 / 16000)
        val veredito = when {
            !valido -> "Sem leitura desta fonte."
            kotlin.math.abs(d) <= 0.2 ->
                "Exposição certa. Marca ISO ${estado.iso} · f/${fmtAbertura(estado.abertura)} · ${estado.tempo.rotulo} na tua câmara, em modo M."
            d > 0 -> "Sobreexposta ${Exposicao.fmt1(d)} pontos. Toca em Aplicar sugestão."
            else -> "Subexposta ${Exposicao.fmt1(-d)} pontos. Toca em Aplicar sugestão."
        } + if (fora) " Fora da escala — mexe no ISO ou na abertura." else ""
        Text(veredito, color = p.textoMudo, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))

        val avisos = estado.avisos()
        avisos.forEach { a ->
            Text(
                a,
                color = p.aviso,
                fontSize = 12.sp,
                modifier = Modifier
                    .padding(top = 6.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(p.aviso.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            )
        }
    }
}

@Composable
private fun CartaoArco(estado: LumeEstado) {
    val p = LocalPaleta.current
    val valido = estado.evValido
    val ev = if (valido) estado.evCena else Double.NaN
    val lux = if (valido) Exposicao.luxDeEv(ev) else 0.0
    val fc = Exposicao.luxParaFc(lux)
    val frac = if (valido) (log10(maxOf(1.0, lux)) / 5.0).coerceIn(0.0, 1.0).toFloat() else 0f

    Cartao(padding = 10.dp) {
        Canvas(Modifier.fillMaxWidth().height(150.dp)) {
            val w = size.width
            val h = size.height
            val cx = w / 2
            val cy = h * 0.86f
            val r = min(cx - 16.dp.toPx(), cy * 0.86f)
            val sw = 22.dp.toPx()
            drawArc(
                color = p.textoMudo.copy(alpha = 0.18f),
                startAngle = 180f, sweepAngle = 180f, useCenter = false,
                topLeft = Offset(cx - r, cy - r), size = Size(2 * r, 2 * r),
                style = Stroke(width = sw + 2.dp.toPx(), cap = StrokeCap.Round)
            )
            drawArc(
                brush = Brush.horizontalGradient(
                    listOf(Color(0xFF2B3038), Color(0xFF1D99F3), Color(0xFFFFF3D6)),
                    startX = cx - r, endX = cx + r
                ),
                startAngle = 180f, sweepAngle = 180f, useCenter = false,
                topLeft = Offset(cx - r, cy - r), size = Size(2 * r, 2 * r),
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
            val ang = Math.toRadians(180.0 + frac * 180.0)
            val mx = cx + r * cos(ang).toFloat()
            val my = cy + r * sin(ang).toFloat()
            drawCircle(p.laranja, 7.dp.toPx(), Offset(mx, my))
            drawCircle(Color.White, 3.dp.toPx(), Offset(mx, my))

            val tp = android.graphics.Paint().apply {
                color = p.texto.toArgb()
                textSize = 10.sp.toPx()
                textAlign = android.graphics.Paint.Align.CENTER
                isAntiAlias = true
                typeface = android.graphics.Typeface.MONOSPACE
            }
            val marcas = listOf("1" to 0.0, "10" to 1.0, "100" to 2.0, "1K" to 3.0, "10K" to 4.0, "100K" to 5.0)
            marcas.forEach { (txt, dec) ->
                val a = Math.toRadians(180.0 + dec / 5.0 * 180.0)
                val raio = r + 26.dp.toPx()
                tp.textAlign = when {
                    dec <= 0.01 -> android.graphics.Paint.Align.RIGHT
                    dec >= 4.99 -> android.graphics.Paint.Align.LEFT
                    else -> android.graphics.Paint.Align.CENTER
                }
                val lx = (cx + raio * cos(a).toFloat()).coerceIn(8.dp.toPx(), w - 8.dp.toPx())
                val ly = (cy + raio * sin(a).toFloat() + 4.dp.toPx()).coerceIn(12.dp.toPx(), h)
                drawContext.canvas.nativeCanvas.drawText(txt, lx, ly, tp)
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                if (valido) {
                    val principal = when (estado.unidade) {
                        "fc" -> Exposicao.formatarFc(fc)
                        "ev" -> Exposicao.formatarEv(ev)
                        else -> Exposicao.formatarLux(lux)
                    }
                    val unidade = when (estado.unidade) {
                        "fc" -> "FOOT-CANDLES"
                        "ev" -> "EV · ISO 100"
                        else -> "LUX"
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        ValorMono(principal, 20, p.laranja)
                        Text(" $unidade", fontSize = 11.sp, color = p.textoMudo, fontWeight = FontWeight.SemiBold)
                    }
                    val cd = Exposicao.luminancia(ev)
                    Text(
                        "EV ${Exposicao.formatarEv(ev)} · ${Exposicao.formatarFc(fc)} fc · ${Exposicao.formatarLux(lux)} lx" +
                            (if (estado.fonte != Fonte.SENSOR) " · ${Exposicao.formatarFc(cd)} cd/m²" else ""),
                        fontSize = 11.sp, color = p.textoMudo, fontFamily = FontFamily.Monospace
                    )
                } else {
                    Text("A ler…", color = p.textoMudo, fontSize = 13.sp)
                }
            }
            Botao(
                "Unidade",
                { estado.definirUnidade(if (estado.unidade == "lux") "fc" else if (estado.unidade == "fc") "ev" else "lux") },
                padding = PaddingValues(horizontal = 12.dp, vertical = 7.dp)
            )
        }
    }
}

@Composable
private fun CartaoSensor(estado: LumeEstado) {
    val p = LocalPaleta.current
    Cartao {
        if (estado.luxSensor == null) {
            Text("Este telemóvel não tem sensor de luz ambiente (TYPE_LIGHT).", color = p.aviso, fontSize = 13.sp)
        }
        Text("Posição incidente", color = p.texto, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Text(
            "Junto ao assunto, telemóvel apontado à câmara. O sensor vê um cone estreito — não tem a cúpula de um fotómetro dedicado — por isso não faças sombra com o corpo nem o inclines para o chão; uma tampa difusora barata alarga o cone.",
            color = p.textoMudo, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)
        )
        Text(
            "Sem calibração o sensor do telemóvel desvia tipicamente 0,5 a 1 ponto. Calibra em dois pontos, em Calibração.",
            color = p.textoMudo.copy(alpha = 0.85f), fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
private fun CartaoCamara(estado: LumeEstado, temPermissao: Boolean, pedirPermissao: () -> Unit) {
    val p = LocalPaleta.current
    Cartao(padding = 8.dp) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 3f)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF1B1E23))
        ) {
            if (temPermissao) {
                CamaraPrevia(estado.fonte, estado, Modifier.fillMaxSize())
                Box(
                    Modifier
                        .fillMaxSize()
                        .pointerInput(estado.fonte) {
                            detectTapGestures { off ->
                                estado.adicionarPonto(off.x / size.width, off.y / size.height)
                            }
                        }
                )
                Canvas(Modifier.fillMaxSize()) {
                    estado.pontos.forEachIndexed { i, pt ->
                        val c = Offset(pt.x * size.width, pt.y * size.height)
                        drawCircle(p.laranja.copy(alpha = 0.85f), 12.dp.toPx(), c)
                        drawCircle(Color.White, 12.dp.toPx(), c, style = Stroke(width = 1.5.dp.toPx()))
                        val tp = android.graphics.Paint().apply {
                            color = android.graphics.Color.WHITE
                            textSize = 11.sp.toPx()
                            textAlign = android.graphics.Paint.Align.CENTER
                            isAntiAlias = true
                            isFakeBoldText = true
                        }
                        drawContext.canvas.nativeCanvas.drawText(
                            (i + 1).toString(), c.x, c.y + 4.dp.toPx(), tp
                        )
                    }
                }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Botao("Permitir câmara", pedirPermissao)
                }
            }
            Row(
                Modifier.align(Alignment.TopEnd).padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Botao(
                    "Queimadas", { estado.zebraQuentes = !estado.zebraQuentes },
                    fundo = if (estado.zebraQuentes) p.vermelho else Color(0x99000000),
                    corTexto = Color.White,
                    padding = PaddingValues(horizontal = 8.dp, vertical = 5.dp)
                )
                Botao(
                    "Escuras", { estado.zebraEscuras = !estado.zebraEscuras },
                    fundo = if (estado.zebraEscuras) p.acento2 else Color(0x99000000),
                    corTexto = Color.White,
                    padding = PaddingValues(horizontal = 8.dp, vertical = 5.dp)
                )
            }
            Text(
                if (estado.pontos.isEmpty()) "TOCA PARA MULTIPONTO" else "${estado.pontos.size} PONTOS",
                modifier = Modifier
                    .align(Alignment.BottomStart).padding(8.dp)
                    .clip(RoundedCornerShape(99.dp))
                    .background(Color(0x99000000))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                color = Color.White, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold
            )
        }

        if (estado.zebraQuentes || estado.zebraEscuras) {
            Column(Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
                if (estado.zebraQuentes) {
                    Text("Limiar de queimadas: ${(estado.limiarQuente * 100).roundToInt()}%", fontSize = 11.sp, color = p.textoMudo)
                    Slider(
                        value = estado.limiarQuente, onValueChange = { estado.limiarQuente = it },
                        valueRange = 0.6f..1.0f
                    )
                }
                if (estado.zebraEscuras) {
                    Text("Limiar de sombras: ${(estado.limiarEscura * 100).roundToInt()}%", fontSize = 11.sp, color = p.textoMudo)
                    Slider(
                        value = estado.limiarEscura, onValueChange = { estado.limiarEscura = it },
                        valueRange = 0.0f..0.3f
                    )
                }
            }
        }

        if (estado.pontos.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "média ${Exposicao.formatarComSinal(estado.mediaPontos())} EV · contraste ${Exposicao.formatarEv(estado.contrastePontos())} pt",
                    color = p.texto, fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.weight(1f)
                )
                Botao(
                    "Limpar", { estado.limparPontos() },
                    padding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                )
            }
            FaixaZonas(estado)
            val contraste = estado.contrastePontos()
            if (contraste >= 4.0) {
                Text(
                    "Contraste ${Exposicao.formatarEv(contraste)} pontos — bracketing sugerido: −2 · 0 · +2 EV (três fotogramas), ou −4 · −2 · 0 · +2 · +4 para HDR.",
                    color = p.texto, fontSize = 12.sp,
                    modifier = Modifier.fillMaxWidth().padding(6.dp)
                        .clip(RoundedCornerShape(16.dp)).background(p.superficie2.copy(alpha = 0.7f))
                        .padding(10.dp)
                )
            }
        }
    }
}

@Composable
private fun FaixaZonas(estado: LumeEstado) {
    val p = LocalPaleta.current
    val zonas = estado.pontos.map { estado.zonaDoPonto(it) }.toSet()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Exposicao.ZONAS.forEachIndexed { i, nome ->
            val on = (i + 1) in zonas
            val cinza = 30 + i * 26
            Box(
                Modifier.weight(1f).height(26.dp).clip(RoundedCornerShape(7.dp))
                    .background(Color(cinza, cinza, cinza))
                    .border(if (on) 2.dp else 0.dp, if (on) p.laranja else Color.Transparent, RoundedCornerShape(7.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(nome, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = if (i < 4) Color.White else Color(0xFF1D1D1F))
            }
        }
    }
}

@Composable
private fun CartaoFerramentas(estado: LumeEstado) {
    val p = LocalPaleta.current
    val chaves = listOf("hist", "kelvin", "nd", "ratio", "cine")
    val cabecalhos = listOf("Histograma", "Kelvin", "ND · Longa", "Rácios", "Cinema")
    Cartao {
        Segmentado(cabecalhos, chaves.indexOf(estado.ferramenta).coerceAtLeast(0)) {
            estado.ferramenta = chaves[it]
        }
        when (estado.ferramenta) {
            "hist" -> AbaHistograma(estado)
            "kelvin" -> AbaKelvin(estado)
            "nd" -> AbaNd(estado)
            "ratio" -> AbaRacios(estado)
            "cine" -> AbaCinema(estado)
        }
    }
}

@Composable
private fun AbaHistograma(estado: LumeEstado) {
    val p = LocalPaleta.current
    val a = estado.analise
    val hist = if (estado.fonte == Fonte.SENSOR || a == null) null else a.hist
    Column(Modifier.padding(top = 12.dp)) {
        if (hist == null) {
            Text(
                "Abre a câmara (Traseira ou Frontal) para o histograma ao vivo da pré-visualização.",
                color = p.textoMudo, fontSize = 12.sp
            )
            return@Column
        }
        val max = hist.max().coerceAtLeast(1)
        Row(
            Modifier.fillMaxWidth().height(64.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            hist.forEachIndexed { i, v ->
                val frac = v.toFloat() / max
                val cor = if ((i >= 30 && hist[31] > max / 4) || (i <= 1 && hist[0] > max / 4)) p.vermelho else p.acento2
                Box(
                    Modifier.weight(1f).height((2f + frac * 62f).dp)
                        .clip(RoundedCornerShape(2.dp)).background(cor)
                )
            }
        }
        val corteLuz = hist.takeLast(2).sum() > hist.sum() / 5
        val corteSombra = hist.take(2).sum() > hist.sum() / 5
        Text(
            when {
                corteLuz -> "Corte nas luzes: o histograma encosta à direita."
                corteSombra -> "Sombras fechadas: o histograma encosta à esquerda."
                else -> "Sem corte: a cena cabe na gama da pré-visualização."
            },
            color = if (corteLuz || corteSombra) p.aviso else p.textoMudo,
            fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)
        )
    }
}

@Composable
private fun AbaKelvin(estado: LumeEstado) {
    val p = LocalPaleta.current
    val k = if (estado.fonte == Fonte.SENSOR) null else estado.analise?.kelvin
    Column(Modifier.padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            ValorMono(if (k != null) String.format("%,d", k).replace(',', ' ') else "—", 30, p.texto)
            Text(" K", fontSize = 14.sp, color = p.textoMudo, modifier = Modifier.padding(bottom = 4.dp))
        }
        Spacer(Modifier.height(8.dp))
        Canvas(Modifier.fillMaxWidth().height(20.dp)) {
            val barH = 12.dp.toPx()
            val top = (size.height - barH) / 2
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(Color(0xFFFF8A3C), Color(0xFFFFC46B), Color(0xFFFFF3D6), Color(0xFFEAF2FF), Color(0xFF9FC8FF))),
                topLeft = Offset(0f, top), size = Size(size.width, barH), cornerRadius = CornerRadius(barH / 2)
            )
            if (k != null) {
                val frac = ((k - 2500) / 6500.0).coerceIn(0.0, 1.0).toFloat()
                drawRoundRect(
                    color = p.texto,
                    topLeft = Offset((frac * size.width - 2.dp.toPx()).coerceIn(0f, size.width - 4.dp.toPx()), 0f),
                    size = Size(4.dp.toPx(), size.height), cornerRadius = CornerRadius(2.dp.toPx())
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("2 500", "3 200 tungsténio", "5 600 dia", "7 500 sombra").forEach {
                Text(it, fontSize = 9.sp, color = p.textoMudo, fontFamily = FontFamily.Monospace)
            }
        }
        val preset = when {
            k == null -> null
            k < 3400 -> "Tungsténio"
            k < 4700 -> "Fluorescente"
            k < 6000 -> "Luz do dia"
            k < 7000 -> "Nublado"
            else -> "Sombra"
        }
        Text(
            if (preset != null) "Na câmara: balanço de brancos ≈ $k K — preset $preset (ou K manual)." else "Abre a câmara para estimar a temperatura de cor.",
            color = p.texto, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)
        )
        Text(
            "Estimativa dos ganhos de balanço de brancos da pré-visualização — não é medição de laboratório.",
            color = p.textoMudo, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp)
        )
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Rotulo("Igualar a")
            listOf(5600 to "Dia", 3200 to "Tungsténio").forEach { (alvo, nome) ->
                val on = estado.gelAlvo == alvo
                Botao(
                    nome, { estado.definirGelAlvo(alvo) },
                    fundo = if (on) p.acento else null,
                    corTexto = if (on) p.sobreAcento else p.texto,
                    padding = PaddingValues(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
        if (k != null) {
            val m = Exposicao.mireds(estado.gelAlvo, k)
            Text(
                "Gelatina sugerida: ${Exposicao.sugestaoGelatina(estado.gelAlvo, k)} · ${if (m >= 0) "+" else "−"}${kotlin.math.abs(m)} mired",
                color = p.texto, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun AbaNd(estado: LumeEstado) {
    val p = LocalPaleta.current
    var restante by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(restante) {
        val r = restante ?: return@LaunchedEffect
        if (r <= 0) { restante = null; return@LaunchedEffect }
        delay(1000)
        restante = r - 1
    }
    val ev = if (estado.evValido) estado.evCena else 12.0
    val cplEv = if (estado.cpl) Exposicao.CPL_PARAGENS else 0.0
    val base = Exposicao.tempoSugerido(ev, estado.iso, estado.abertura, estado.comp, 0, cplEv)
    val final = Exposicao.tempoComNd(base, estado.nd)
    Column(Modifier.padding(top = 12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(p.superficie2).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                ValorMono(Exposicao.formatarTempo(base), 20, p.texto)
                Rotulo("Sem filtro")
            }
            Text("→", color = p.acento2, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(p.superficie2).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                ValorMono(Exposicao.formatarTempo(final), 20, p.laranja)
                Rotulo(if (estado.nd > 0) "Com ND · −${estado.nd} pt" else "Sem ND escolhido")
            }
        }
        Text(
            when {
                estado.nd == 0 -> "Escolhe um ND na zona do polegar (ND64 para água sedosa, ND1000 para nuvens em movimento)."
                final > 30 -> "Modo Bulb: ${Exposicao.formatarTempo(final)} — a maioria das câmaras só temporiza até aos 30 s; usa o temporizador do Lume e liga a redução de ruído de longa exposição."
                final > 1 -> "Tripé obrigatório a ${Exposicao.formatarTempo(final)}. Espelho levantado e disparador remoto evitam vibração."
                else -> "Ainda dá para segurar com cuidado, mas o efeito de longa exposição pede ND mais forte."
            },
            color = p.textoMudo, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp)
        )
        if (final > 30) {
            val ativo = restante != null
            Botao(
                if (ativo) "Temporizador: ${Exposicao.formatarTempo(restante!!.toDouble())}" else "Iniciar temporizador Bulb (${Exposicao.formatarTempo(final)})",
                { restante = if (ativo) null else final.roundToInt() },
                Modifier.fillMaxWidth().padding(top = 8.dp),
                fundo = if (ativo) p.laranja else p.acento,
                corTexto = p.sobreAcento
            )
        }
    }
}

@Composable
private fun AbaCinema(estado: LumeEstado) {
    val p = LocalPaleta.current
    val fpsLista = listOf(24, 25, 30, 50, 60)
    val angulos = listOf(90, 144, 180, 270, 360)
    val fi = fpsLista.indexOf(estado.fps).coerceAtLeast(0)
    val ai = angulos.indexOf(estado.angulo).coerceAtLeast(0)
    val precisa = 360.0 * estado.fps / estado.angulo
    Column(Modifier.padding(top = 12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Ciclo("Fotogramas / s", "${estado.fps} fps", Modifier.weight(1f),
                { estado.definirFps(fpsLista[(fi - 1).coerceAtLeast(0)]) },
                { estado.definirFps(fpsLista[(fi + 1).coerceAtMost(fpsLista.lastIndex)]) })
            Ciclo("Ângulo de obturador", "${estado.angulo}°", Modifier.weight(1f),
                { estado.definirAngulo(angulos[(ai - 1).coerceAtLeast(0)]) },
                { estado.definirAngulo(angulos[(ai + 1).coerceAtMost(angulos.lastIndex)]) })
        }
        val tCine = Exposicao.tempoCinema(estado.fps, estado.angulo)
        val rotulo = TEMPOS.minByOrNull { kotlin.math.abs(Exposicao.log2(it.segundos / tCine)) }?.rotulo ?: Exposicao.formatarTempo(tCine)
        val ev = if (estado.evValido) estado.evCena else 12.0
        val ndNeed = Exposicao.ndParaCinema(estado.fps, estado.angulo, ev, estado.iso, estado.abertura)
        Text(
            "${estado.fps} fps a ${estado.angulo}° → $rotulo" + (if (estado.angulo == 180) " (regra dos 180° = 1/${2 * estado.fps})" else ""),
            color = p.texto, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 10.dp)
        )
        Text(
            when {
                ndNeed > 0.5 -> "Para manteres f/${fmtAbertura(estado.abertura)} nesta luz precisas de cerca de ND de ${Exposicao.formatarEv(ndNeed)} pontos."
                ndNeed < -0.5 -> "Luz a menos para f/${fmtAbertura(estado.abertura)}: abre a lente ou sobe o ISO ${Exposicao.formatarEv(-ndNeed)} pontos."
                else -> "A abertura atual já acerta nesta velocidade."
            },
            color = p.textoMudo, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
private fun AbaRacios(estado: LumeEstado) {
    val p = LocalPaleta.current
    val incidentes = estado.medicoes.filter { it.fonte.startsWith("Sensor") }
    Column(Modifier.padding(top = 12.dp)) {
        if (incidentes.size < 2) {
            Text(
                "Guarda duas leituras incidentes (luz principal e preenchimento) na mesma cena para calcular o rácio.",
                color = p.textoMudo, fontSize = 12.sp
            )
            return@Column
        }
        fun nome(m: Medicao) = "${Exposicao.formatarEv(m.ev)} EV · ${android.text.format.DateFormat.format("dd/MM HH:mm", m.data)}"
        var iA by remember { mutableStateOf(incidentes.indexOfFirst { it.id == estado.racioA }.coerceAtLeast(0)) }
        var iB by remember { mutableStateOf(incidentes.indexOfFirst { it.id == estado.racioB }.coerceAtLeast(if (incidentes.size > 1) 1 else 0)) }
        val a = incidentes[iA.coerceIn(0, incidentes.lastIndex)]
        val b = incidentes[iB.coerceIn(0, incidentes.lastIndex)]
        LaunchedEffect(a.id, b.id) { estado.racioA = a.id; estado.racioB = b.id }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Rotulo("Principal")
                Botao(nome(a), { iA = (iA + 1) % incidentes.size }, Modifier.fillMaxWidth().padding(top = 4.dp), padding = PaddingValues(8.dp))
            }
            Column(Modifier.weight(1f)) {
                Rotulo("Preenchimento")
                Botao(nome(b), { iB = (iB + 1) % incidentes.size }, Modifier.fillMaxWidth().padding(top = 4.dp), padding = PaddingValues(8.dp))
            }
        }
        val stops = Exposicao.paragensRaio(a.ev, b.ev)
        val pct = Exposicao.percentagemPreenchimento(a.ev, b.ev)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ValorMono(estado.racioTexto() ?: "—", 22, p.laranja)
            Column(Modifier.weight(1f)) {
                Text("preenchimento a −${Exposicao.fmt1(stops)} pt · $pct%", color = p.textoMudo, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                Box(Modifier.fillMaxWidth().padding(top = 4.dp).height(8.dp).clip(RoundedCornerShape(4.dp)).background(p.superficie2)) {
                    Box(Modifier.fillMaxWidth(pct / 100f).height(8.dp).background(p.laranja))
                }
            }
        }
        Text(
            when {
                stops < 0.5 -> "Plano e sem modelação — bom para produto, mau para retrato."
                stops < 1.5 -> "Suave: sombras abertas, ar natural."
                stops < 2.5 -> "Retrato clássico: modelação clara sem perder a sombra."
                stops < 3.5 -> "Dramático: sombra profunda do lado oposto."
                else -> "Quase só principal: para palco e contraluz duro."
            },
            color = p.textoMudo, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun CartaoRodas(estado: LumeEstado) {
    val p = LocalPaleta.current
    Cartao(padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Rotulo("Ajustar · polegar", Modifier.weight(1f), cor = p.acento)
            Rotulo("Desliza para rodar · toca no vizinho", cor = p.textoMudo, tamanho = 9)
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Roda("ap", "Abertura", estado, p)
            Roda("sh", "Velocidade", estado, p)
            Roda("iso", "ISO", estado, p)
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val ci = COMPENSACOES.indexOfFirst { kotlin.math.abs(it - estado.comp) < 0.001 }.coerceAtLeast(0)
            Ciclo("Compensação", rotuloCompensacao(estado.comp), Modifier.weight(1f),
                { estado.mudarComp(COMPENSACOES[(ci - 1).coerceAtLeast(0)]) },
                { estado.mudarComp(COMPENSACOES[(ci + 1).coerceAtMost(COMPENSACOES.lastIndex)]) })
            Ciclo("Filtro", if (estado.cpl) "CPL −1½" else "Sem CPL", Modifier.weight(1f),
                { estado.mudarCpl(!estado.cpl) }, { estado.mudarCpl(!estado.cpl) })
            val ni = NDS.indexOfFirst { it.first == estado.nd }.coerceAtLeast(0)
            Ciclo("ND", NDS[ni].second.substringBefore(" ·"), Modifier.weight(1f),
                { estado.mudarNd(NDS[(ni - 1).coerceAtLeast(0)].first) },
                { estado.mudarNd(NDS[(ni + 1).coerceAtMost(NDS.lastIndex)].first) })
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Roda(
    chave: String,
    nome: String,
    estado: LumeEstado,
    p: Paleta
) {
    val travado = estado.locks[chave] == true
    val haptic = LocalHapticFeedback.current
    val itens: List<String>
    val posAtual: Int
    val posParaEstado: (Int) -> Int
    when (chave) {
        "ap" -> {
            itens = ABERTURAS.reversed().map { "f/${fmtAbertura(it)}" }
            posAtual = ABERTURAS.lastIndex - estado.apIdx
            posParaEstado = { ABERTURAS.lastIndex - it }
        }
        "sh" -> {
            val t = estado.tempos
            itens = t.reversed().map { it.rotulo }
            posAtual = t.lastIndex - estado.shIdx
            posParaEstado = { t.lastIndex - it }
        }
        else -> {
            itens = estado.isos.map { it.toString() }
            posAtual = estado.isoIdx
            posParaEstado = { it }
        }
    }
    Column(
        Modifier.weight(1f).padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(nome, color = p.laranja, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Box(
                Modifier.padding(start = 4.dp).clip(RoundedCornerShape(8.dp))
                    .background(if (travado) p.laranja else Color.Transparent)
                    .pointerInput(chave) { detectTapGestures { estado.locks[chave] = !(estado.locks[chave] == true) } }
                    .padding(4.dp)
            ) {
                Icon(
                    Icons.Default.Lock, contentDescription = "Fixar $nome",
                    tint = if (travado) p.sobreAcento else p.textoMudo,
                    modifier = Modifier.width(13.dp).height(13.dp)
                )
            }
        }
        val lista = rememberLazyListState(initialFirstVisibleItemIndex = posAtual)
        val snap = rememberSnapFlingBehavior(lazyListState = lista)
        val alturaItem = 42.dp
        val itemPx = with(LocalDensity.current) { alturaItem.toPx() }
        var programado by remember { mutableStateOf(false) }
        LaunchedEffect(posAtual) {
            if (!lista.isScrollInProgress &&
                (lista.firstVisibleItemIndex != posAtual || lista.firstVisibleItemScrollOffset != 0)
            ) {
                programado = true
                lista.animateScrollToItem(posAtual)
                programado = false
            }
        }
        LaunchedEffect(lista) {
            snapshotFlow {
                Triple(lista.firstVisibleItemIndex, lista.firstVisibleItemScrollOffset, lista.isScrollInProgress)
            }.collect { (first, off, aRolar) ->
                if (!programado && !aRolar) {
                    val pos = if (off > itemPx / 2) (first + 1).coerceAtMost(itens.lastIndex) else first
                    if (pos != posAtual) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        estado.definirIndice(chave, posParaEstado(pos))
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(126.dp)) {
            Box(
                Modifier.align(Alignment.Center).fillMaxWidth().height(alturaItem)
                    .clip(RoundedCornerShape(13.dp)).background(p.superficie2)
                    .border(1.dp, p.linha, RoundedCornerShape(13.dp))
            )
            LazyColumn(
                state = lista,
                flingBehavior = snap,
                userScrollEnabled = !travado,
                contentPadding = PaddingValues(vertical = alturaItem),
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = if (travado) 0.5f else 1f }
            ) {
                itemsIndexed(itens) { i, rot ->
                    val atual = i == posAtual
                    Box(
                        Modifier.fillMaxWidth().height(alturaItem)
                            .clickable(enabled = !travado) {
                                if (i != posAtual) estado.definirIndice(chave, posParaEstado(i))
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            rot,
                            color = if (atual) p.texto else p.textoMudo,
                            fontSize = if (atual) 19.sp else 15.sp,
                            fontWeight = if (atual) FontWeight.Bold else FontWeight.Normal,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Ciclo(
    rotulo: String,
    valor: String,
    modifier: Modifier = Modifier,
    anterior: () -> Unit,
    proximo: () -> Unit
) {
    val p = LocalPaleta.current
    Column(modifier) {
        Rotulo(rotulo, tamanho = 10)
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp).clip(RoundedCornerShape(12.dp)).background(p.superficie2),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.pointerInput(valor) { detectTapGestures { anterior() } }.padding(horizontal = 8.dp, vertical = 8.dp)
            ) { Text("◀", fontSize = 10.sp, color = p.textoMudo) }
            Text(
                valor, modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                color = p.texto, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.Monospace
            )
            Box(
                Modifier.pointerInput(valor) { detectTapGestures { proximo() } }.padding(horizontal = 8.dp, vertical = 8.dp)
            ) { Text("▶", fontSize = 10.sp, color = p.textoMudo) }
        }
    }
}
