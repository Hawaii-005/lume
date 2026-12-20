package pt.lume.fotometro

import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun EcraMedicoes(estado: LumeEstado) {
    val p = LocalPaleta.current
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Medições salvas",
                fontSize = 26.sp, fontWeight = FontWeight.Bold, color = p.texto,
                modifier = Modifier.weight(1f)
            )
            Botao("Exportar CSV", {
                val path = exportarCsv(ctx, estado)
                Toast.makeText(ctx, "CSV guardado: $path", Toast.LENGTH_LONG).show()
            }, padding = PaddingValues(horizontal = 12.dp, vertical = 8.dp))
        }
        if (estado.medicoes.isEmpty()) {
            Text(
                "Ainda não há medições. No Início, toca em Guardar.",
                color = p.textoMudo, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 18.dp)
            )
            return@Column
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            estado.medicoes.forEach { m ->
                Cartao(padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "${Exposicao.formatarEv(m.ev)} EV · ${Exposicao.formatarLux(m.lux)} lx",
                                color = p.laranja, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(m.combo, color = p.texto, fontSize = 13.sp, fontFamily = FontFamily.Monospace)
                            Text(
                                "${DateFormat.format("dd/MM/yyyy HH:mm", m.data)} · ${m.fonte}" +
                                    (m.kelvin?.let { " · $it K" } ?: ""),
                                color = p.textoMudo, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp)
                            )
                            Text(
                                "margem ${m.margem}" + (if (m.pontos != "-") " · pontos ${m.pontos}" else ""),
                                color = p.textoMudo, fontSize = 10.sp, fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        IconButton(onClick = { estado.removerMedicao(m.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Apagar", tint = p.textoMudo)
                        }
                    }
                }
            }
            Spacer(Modifier.height(90.dp))
        }
    }
}

@Composable
fun EcraCalibracao(estado: LumeEstado) {
    val p = LocalPaleta.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            "Calibração",
            fontSize = 26.sp, fontWeight = FontWeight.Bold, color = p.texto,
            modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 2.dp)
        )
        Text(
            "O sensor desvia de forma diferente no escuro e no claro: dois pontos (cartão cinzento de 18% em luz fraca e em luz forte, pelo menos 3× mais intensa), interpolados entre si, por fonte. Com os dois pontos a margem junto à leitura cai de ±30% para ±10%. O sensor do telemóvel desvia tipicamente 0,5 a 1 ponto sem calibração.",
            color = p.textoMudo, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 6.dp)
        )
        Chip("Margem actual: ±${estado.incertezaPct}% · ${if (estado.calibrado(estado.fonte)) "calibrado" else "sem calibrar"}")
        Fonte.entries.forEach { f ->
            Cartao {
                Text(f.nome(), color = p.texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                LinhaCalibracao("Luz fraca", estado.calBaixaDe(f)) { estado.definirCalibracaoBaixa(f, it) }
                LinhaCalibracao("Luz forte", estado.calAltaDe(f)) { estado.definirCalibracaoAlta(f, it) }
            }
        }
        Botao(
            "Repor desvios a zero",
            { Fonte.entries.forEach { estado.definirCalibracaoBaixa(it, 0.0); estado.definirCalibracaoAlta(it, 0.0) } },
            Modifier.fillMaxWidth()
        )
        Text(
            "Abaixo de cerca de EV 2 a leitura piora bastante — e o ecrã avisa.",
            color = p.textoMudo, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp)
        )
        Spacer(Modifier.height(90.dp))
    }
}

@Composable
private fun LinhaCalibracao(nome: String, valor: Double, onMudar: (Double) -> Unit) {
    val p = LocalPaleta.current
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(nome, color = p.textoMudo, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(72.dp))
        Botao("−", { onMudar(valor - 0.1) }, Modifier.width(48.dp), padding = PaddingValues(vertical = 10.dp))
        Text(
            Exposicao.formatarComSinal(valor) + " EV",
            modifier = Modifier.weight(1f),
            color = p.laranja, fontSize = 18.sp, fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center
        )
        Botao("+", { onMudar(valor + 0.1) }, Modifier.width(48.dp), padding = PaddingValues(vertical = 10.dp))
    }
}

@Composable
fun EcraAjustes(estado: LumeEstado) {
    val p = LocalPaleta.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            "Definições",
            fontSize = 26.sp, fontWeight = FontWeight.Bold, color = p.texto,
            modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 2.dp)
        )
        Cartao {
            Rotulo("Unidade da leitura")
            Segmentado(listOf("Lux", "Foot-candles", "EV"), listOf("lux", "fc", "ev").indexOf(estado.unidade).coerceAtLeast(0), Modifier.padding(top = 8.dp)) {
                estado.definirUnidade(listOf("lux", "fc", "ev")[it])
            }
        }
        Cartao {
            LinhaSwitch(
                "Modo flash",
                "Lembra que a velocidade deve ficar igual ou abaixo da sincronização da tua câmara (consulta o manual).",
                estado.flash, { estado.definirFlash(it) }
            )
            LinhaSwitch(
                "Ecrã sempre ligado ao medir",
                "Mantém o ecrã aceso no Início, com brilho reduzido para não influenciar a leitura incidente.",
                estado.manterEcra, { estado.definirManterEcra(it) }
            )
            if (estado.manterEcra) {
                Text(
                    "Brilho durante a medição: ${(estado.brilho * 100).toInt()}%",
                    color = p.textoMudo, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
                )
                Slider(
                    value = estado.brilho, onValueChange = { estado.definirBrilho(it) },
                    valueRange = 0.02f..1f
                )
            }
        }
        Cartao {
            Rotulo("O que o Lume não faz", cor = p.laranja)
            listOf(
                "Não mede o clarão do flash. No retrato com flash ajuda com a sincronização, a exposição ambiente e os rácios a partir da luz contínua/modeladora.",
                "O Kelvin e o histograma são estimativas da pré-visualização, não medições de laboratório.",
                "A leitura refletida depende da pré-visualização da câmara e da calibração.",
                "A margem de incerteza é declarada, não escondida: ±30% sem calibrar, ±10% calibrado em dois pontos."
            ).forEach {
                Text("• $it", color = p.textoMudo, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
            }
        }
        Cartao {
            Rotulo("Sobre")
            Text(
                "Lume 1.3 — fotómetro universal para qualquer câmara (DSLR, mirrorless, telemóvel ou película). Sem contas, sem rede, tudo local no telemóvel.",
                color = p.textoMudo, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)
            )
        }
        Spacer(Modifier.height(90.dp))
    }
}

@Composable
private fun LinhaSwitch(titulo: String, descricao: String, valor: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPaleta.current
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(titulo, color = p.texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(descricao, color = p.textoMudo, fontSize = 11.sp)
        }
        Switch(checked = valor, onCheckedChange = onChange)
    }
}
