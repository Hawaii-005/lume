package pt.lume.fotometro

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

data class Medicao(
    val id: Long,
    val data: Long,
    val fonte: String,
    val ev: Double,
    val lux: Double,
    val combo: String,
    val kelvin: Int? = null,
    val pontos: String = "-",
    val margem: String = "±30%"
)

data class PontoCena(val x: Float, val y: Float, val ev: Double, val luma: Float)

class AnaliseCamara(
    val evCena: Double,
    val luma: Float,
    val hist: IntArray,
    val kelvin: Int,
    val grade: FloatArray,
    val gw: Int,
    val gh: Int,
    val quentes: BooleanArray,
    val escuras: BooleanArray
)

class LumeEstado(private val prefs: SharedPreferences) {
    var fonte by mutableStateOf(Fonte.SENSOR)
    var apIdx by mutableStateOf(12)
    var shIdx by mutableStateOf(0)
    var isoIdx by mutableStateOf(0)
    var comp by mutableStateOf(0.0)
    var nd by mutableStateOf(0)
    var cpl by mutableStateOf(false)
    var bloqueado by mutableStateOf(false)
    var bloqueadoEv by mutableStateOf<Double?>(null)
    var unidade by mutableStateOf(prefs.getString("unidade", "lux") ?: "lux")
    var flash by mutableStateOf(prefs.getBoolean("flash", false))
    var manterEcra by mutableStateOf(prefs.getBoolean("manter", true))
    var brilho by mutableStateOf(prefs.getFloat("brilho", 0.15f))
    var luxSensor by mutableStateOf<Double?>(null)
    var analise by mutableStateOf<AnaliseCamara?>(null)
    var pontos by mutableStateOf(listOf<PontoCena>())
    var ferramenta by mutableStateOf("hist")
    var zebraQuentes by mutableStateOf(false)
    var zebraEscuras by mutableStateOf(false)
    var limiarQuente by mutableStateOf(0.95f)
    var limiarEscura by mutableStateOf(0.06f)
    var cintilacao by mutableStateOf(false)
    var racioA by mutableStateOf<Long?>(null)
    var racioB by mutableStateOf<Long?>(null)
    var fps by mutableStateOf(prefs.getInt("fps", 25))
    var angulo by mutableStateOf(prefs.getInt("angulo", 180))
    var gelAlvo by mutableStateOf(prefs.getInt("gelAlvo", 5600))

    val locks = mutableStateMapOf("ap" to false, "sh" to false, "iso" to false)
    val calBaixa = mutableStateMapOf<Fonte, Double>()
    val calAlta = mutableStateMapOf<Fonte, Double>()
    var medicoes by mutableStateOf(listOf<Medicao>())
        private set
    private var ultimoEvResolvido = Double.NaN
    private val amostrasLuz = ArrayDeque<Pair<Long, Double>>()

    init {
        Fonte.entries.forEach { f ->
            val antigo = prefs.getFloat("cal_${f.name}", 0f).toDouble()
            calBaixa[f] = prefs.getFloat("cal_baixa_${f.name}", antigo.toFloat()).toDouble()
            calAlta[f] = prefs.getFloat("cal_alta_${f.name}", antigo.toFloat()).toDouble()
        }
        isoIdx = ISO_TODOS.indexOf(200).coerceAtLeast(0)
        shIdx = TEMPOS.indexOfFirst { abs(it.segundos - 1.0 / 250) < 1e-6 }.coerceAtLeast(0)
        apIdx = ABERTURAS.indexOf(5.6)
        carregarMedicoes()
        resolver()
    }

    val tempos: List<Tempo> get() = TEMPOS
    val isos: List<Int> get() = ISO_TODOS
    val abertura: Double get() = ABERTURAS[apIdx.coerceIn(0, ABERTURAS.lastIndex)]
    val tempo: Tempo get() = tempos[shIdx.coerceIn(0, tempos.lastIndex)]
    val iso: Int get() = isos[isoIdx.coerceIn(0, isos.lastIndex)]

    fun calBaixaDe(f: Fonte): Double = calBaixa[f] ?: 0.0
    fun calAltaDe(f: Fonte): Double = calAlta[f] ?: 0.0
    fun calibrado(f: Fonte): Boolean = calBaixaDe(f) != 0.0 || calAltaDe(f) != 0.0

    /** Desvio calibrado (interpolação em dois pontos) para um EV medido bruto. */
    fun calib(f: Fonte, ev: Double = 12.0): Double =
        Exposicao.calibracaoInterpolada(calBaixaDe(f), calAltaDe(f), ev)

    val incertezaPct: Int get() = Exposicao.incerteza(calibrado(fonte))

    /** EV da cena lido na fonte actual, já com calibração. NaN se ainda não há leitura. */
    val evBase: Double
        get() = when (fonte) {
            Fonte.SENSOR -> luxSensor?.let {
                val bruto = Exposicao.evIncidente(it)
                bruto + calib(Fonte.SENSOR, bruto)
            } ?: Double.NaN
            else -> analise?.let { it.evCena + calib(fonte, it.evCena) } ?: Double.NaN
        }

    val evCena: Double
        get() = if (bloqueado && bloqueadoEv != null) bloqueadoEv!! else evBase

    val evValido: Boolean get() = !evCena.isNaN()

    fun evEfetivo(): Double =
        (if (evValido) evCena else 12.0) - comp - nd - (if (cpl) Exposicao.CPL_PARAGENS else 0.0)

    fun desvioAtual(): Double = Exposicao.desvio(
        abertura, tempo.segundos, iso,
        if (evValido) evCena else 12.0, comp, nd, if (cpl) Exposicao.CPL_PARAGENS else 0.0
    )

    val comboTexto: String get() = "f/${fmtAbertura(abertura)} · ${tempo.rotulo} · ISO $iso"

    fun definirFonte(f: Fonte) {
        if (fonte == f) return
        fonte = f
        pontos = emptyList()
        bloqueado = false
        bloqueadoEv = null
        ultimoEvResolvido = Double.NaN
        resolver()
    }

    private fun resolver(excluir: String? = null, ordem: List<String> = listOf("sh", "ap", "iso")) {
        val evE = evEfetivo()
        val n = abertura
        val t = tempo.segundos
        val s = iso
        for (k in ordem) {
            if (k == excluir) continue
            if (locks[k] == true) continue
            when (k) {
                "sh" -> {
                    val alvo = Exposicao.tempoSugerido(evE, s, n)
                    shIdx = Exposicao.maisProximoLog(alvo, tempos.map { it.segundos })
                    return
                }
                "ap" -> {
                    val alvo = sqrt(t * 2.0.pow(evE) * (s / 100.0))
                    apIdx = Exposicao.maisProximo(alvo, ABERTURAS)
                    return
                }
                "iso" -> {
                    val alvo = 100.0 * n * n / (t * 2.0.pow(evE))
                    isoIdx = Exposicao.maisProximoLog(alvo, isos.map { it.toDouble() })
                    return
                }
            }
        }
    }

    fun aplicarSugestao() {
        ultimoEvResolvido = evCena
        resolver()
    }

    fun definirIndice(chave: String, novo: Int) {
        if (locks[chave] == true) return
        when (chave) {
            "ap" -> apIdx = novo.coerceIn(0, ABERTURAS.lastIndex)
            "sh" -> shIdx = novo.coerceIn(0, tempos.lastIndex)
            "iso" -> isoIdx = novo.coerceIn(0, isos.lastIndex)
        }
        ultimoEvResolvido = evCena
        resolver(excluir = chave, ordem = when (chave) {
            "sh" -> listOf("ap", "iso")
            "ap" -> listOf("sh", "iso")
            else -> listOf("sh", "ap")
        })
    }

    fun stepWheel(chave: String, delta: Int) {
        if (locks[chave] == true) return
        when (chave) {
            "ap" -> apIdx = (apIdx + delta).coerceIn(0, ABERTURAS.lastIndex)
            "sh" -> shIdx = (shIdx + delta).coerceIn(0, tempos.lastIndex)
            "iso" -> isoIdx = (isoIdx + delta).coerceIn(0, isos.lastIndex)
        }
        ultimoEvResolvido = evCena
        resolver(excluir = chave, ordem = when (chave) {
            "sh" -> listOf("ap", "iso")
            "ap" -> listOf("sh", "iso")
            else -> listOf("sh", "ap")
        })
    }

    fun alternarBloqueio() {
        if (bloqueado) {
            bloqueado = false
            bloqueadoEv = null
        } else if (evValido) {
            bloqueado = true
            bloqueadoEv = evCena
        }
        resolver()
    }

    fun definirLux(lux: Float) {
        val l = lux.toDouble()
        luxSensor = l
        // Cintilação: amostras ao longo de ~120 ms (vários ciclos de 50 Hz)
        val agora = System.nanoTime()
        amostrasLuz.addLast(agora to l)
        while (amostrasLuz.isNotEmpty() && agora - amostrasLuz.first().first > 120_000_000L) amostrasLuz.removeFirst()
        if (amostrasLuz.size >= 6) {
            val vals = amostrasLuz.map { it.second }
            val media = vals.average()
            cintilacao = media > 2.0 && (vals.max() - vals.min()) / media > 0.12
        }
        sincronizarSeMudou()
    }

    fun definirAnalise(a: AnaliseCamara) {
        analise = a
        if (fonte != Fonte.SENSOR) sincronizarSeMudou()
    }

    private fun sincronizarSeMudou() {
        if (bloqueado) return
        val ev = evBase
        if (ev.isNaN()) return
        if (ultimoEvResolvido.isNaN() || abs(ev - ultimoEvResolvido) > 0.15) {
            ultimoEvResolvido = ev
            resolver()
        }
    }

    fun mudarComp(v: Double) { comp = v; resolver() }
    fun mudarNd(v: Int) { nd = v; resolver() }
    fun mudarCpl(v: Boolean) { cpl = v; resolver() }

    fun adicionarPonto(x: Float, y: Float) {
        val a = analise ?: return
        if (pontos.size >= 8) return
        val gx = (x * a.gw).toInt().coerceIn(0, a.gw - 1)
        val gy = (y * a.gh).toInt().coerceIn(0, a.gh - 1)
        val luma = a.grade[gy * a.gw + gx]
        val ev = Exposicao.evDePonto(if (evValido) evCena else 12.0, luma.toDouble())
        pontos = pontos + PontoCena(x, y, ev, luma)
    }

    fun limparPontos() { pontos = emptyList() }

    fun mediaPontos(): Double = Exposicao.media(pontos.map { it.ev })
    fun contrastePontos(): Double = Exposicao.contraste(pontos.map { it.ev })

    fun zonaDoPonto(p: PontoCena): Int = Exposicao.zona(p.ev, if (evValido) evCena else 12.0)

    fun guardarMedicao(): Boolean {
        if (!evValido) return false
        val agora = System.currentTimeMillis()
        val m = Medicao(
            id = agora,
            data = agora,
            fonte = fonte.nome(),
            ev = evCena,
            lux = Exposicao.luxDeEv(evCena),
            combo = comboTexto,
            kelvin = if (fonte == Fonte.SENSOR) null else analise?.kelvin,
            pontos = if (pontos.isEmpty()) "-" else pontos.joinToString(" ") { Exposicao.formatarEv(it.ev) },
            margem = "±${incertezaPct}%"
        )
        medicoes = listOf(m) + medicoes
        gravarMedicoes()
        return true
    }

    fun removerMedicao(id: Long) {
        medicoes = medicoes.filterNot { it.id == id }
        if (racioA == id) racioA = null
        if (racioB == id) racioB = null
        gravarMedicoes()
    }

    private fun carregarMedicoes() {
        val txt = prefs.getString("medicoes", null) ?: return
        runCatching {
            val arr = JSONArray(txt)
            val lista = mutableListOf<Medicao>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                lista += Medicao(
                    o.getLong("id"), o.getLong("data"), o.getString("fonte"), o.getDouble("ev"),
                    o.getDouble("lux"), o.getString("combo"),
                    if (o.has("kelvin")) o.getInt("kelvin") else null,
                    o.optString("pontos", "-"), o.optString("margem", "±30%")
                )
            }
            medicoes = lista
        }
    }

    private fun gravarMedicoes() {
        val arr = JSONArray()
        medicoes.forEach {
            arr.put(JSONObject().apply {
                put("id", it.id); put("data", it.data); put("fonte", it.fonte)
                put("ev", it.ev); put("lux", it.lux); put("combo", it.combo)
                it.kelvin?.let { k -> put("kelvin", k) }
                put("pontos", it.pontos); put("margem", it.margem)
            })
        }
        prefs.edit().putString("medicoes", arr.toString()).apply()
    }

    fun csv(): String {
        val sb = StringBuilder("data,fonte,ev,lux,combo,kelvin,pontos,margem\n")
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        medicoes.forEach {
            sb.append(df.format(Date(it.data))).append(',')
                .append(it.fonte).append(',')
                .append(Exposicao.fmt1(it.ev).replace(',', '.')).append(',')
                .append(Exposicao.fmt1(it.lux).replace(',', '.')).append(',')
                .append('"').append(it.combo).append('"').append(',')
                .append(it.kelvin?.toString() ?: "").append(',')
                .append(it.pontos).append(',')
                .append(it.margem).append('\n')
        }
        return sb.toString()
    }

    fun definirCalibracaoBaixa(f: Fonte, v: Double) {
        val c = v.coerceIn(-2.0, 2.0)
        calBaixa[f] = c
        prefs.edit().putFloat("cal_baixa_${f.name}", c.toFloat()).apply()
        resolver()
    }

    fun definirCalibracaoAlta(f: Fonte, v: Double) {
        val c = v.coerceIn(-2.0, 2.0)
        calAlta[f] = c
        prefs.edit().putFloat("cal_alta_${f.name}", c.toFloat()).apply()
        resolver()
    }

    fun definirUnidade(u: String) { unidade = u; prefs.edit().putString("unidade", u).apply() }
    fun definirFlash(v: Boolean) { flash = v; prefs.edit().putBoolean("flash", v).apply() }
    fun definirManterEcra(v: Boolean) { manterEcra = v; prefs.edit().putBoolean("manter", v).apply() }
    fun definirBrilho(v: Float) { brilho = v.coerceIn(0.02f, 1f); prefs.edit().putFloat("brilho", brilho).apply() }
    fun definirFps(v: Int) { fps = v; prefs.edit().putInt("fps", v).apply() }
    fun definirAngulo(v: Int) { angulo = v; prefs.edit().putInt("angulo", v).apply() }
    fun definirGelAlvo(v: Int) { gelAlvo = v; prefs.edit().putInt("gelAlvo", v).apply() }

    /** Rácio entre duas medições (principal, preenchimento). */
    fun racioTexto(): String? {
        val a = medicoes.firstOrNull { it.id == racioA } ?: return null
        val b = medicoes.firstOrNull { it.id == racioB } ?: return null
        val r = Exposicao.racio(a.ev, b.ev)
        return if (abs(r - r.toInt()) < 0.05) "${r.toInt()} : 1" else Exposicao.fmt1(r) + " : 1"
    }

    fun avisos(): List<String> {
        val out = mutableListOf<String>()
        val t = tempo.segundos
        if (t > 1.0 / 60) out += "Velocidade lenta para segurar à mão — tripé ou sobe o ISO."
        if (flash) out += "Com flash, confirma a velocidade de sincronização da tua câmara — varia de modelo para modelo."
        if (iso >= 6400) out += "ISO alto: o ruído nas sombras depende do sensor da tua câmara."
        if (evValido && evCena < 2.0) out += "Luz muito fraca: a leitura perde confiança abaixo de EV 2."
        return out
    }
}

enum class Fonte {
    SENSOR, TRASEIRA, FRONTAL;

    fun nome(): String = when (this) {
        SENSOR -> "Sensor de luz (incidente)"
        TRASEIRA -> "Câmara traseira (refletida)"
        FRONTAL -> "Câmara frontal (refletida)"
    }

    fun curto(): String = when (this) {
        SENSOR -> "Incidente"
        TRASEIRA -> "Traseira"
        FRONTAL -> "Frontal"
    }
}

fun fmtAbertura(n: Double): String {
    if (abs(n - n.toInt()) < 0.01) return n.toInt().toString()
    val s = String.format("%.2f", n).replace('.', ',').trimEnd('0').trimEnd(',')
    return s
}

/** Escreve as medições num CSV na pasta da app e devolve o caminho. */
fun exportarCsv(ctx: android.content.Context, estado: LumeEstado): String {
    val dir = ctx.getExternalFilesDir(null) ?: ctx.filesDir
    val f = java.io.File(dir, "lume-medicoes.csv")
    f.writeText(estado.csv())
    return f.absolutePath
}
