package pt.lume.fotometro

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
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
    val perfil: String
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
    var perfil by mutableStateOf(PERFIL_5D)
        private set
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
    var piscar by mutableStateOf(false)
    var racioA by mutableStateOf<Long?>(null)
    var racioB by mutableStateOf<Long?>(null)
    var aviso by mutableStateOf<String?>(null)

    val locks = mutableStateMapOf("ap" to false, "sh" to false, "iso" to false)
    val calibracoes = mutableStateMapOf<Fonte, Double>()
    var medicoes by mutableStateOf(listOf<Medicao>())
        private set
    private var ultimoEvResolvido = Double.NaN

    init {
        Fonte.entries.forEach { f ->
            calibracoes[f] = prefs.getFloat("cal_${f.name}", 0f).toDouble()
        }
        val idPerfil = prefs.getString("perfil", "5d")
        perfil = PERFIS.firstOrNull { it.id == idPerfil } ?: PERFIL_5D
        isoIdx = perfil.isos.indexOf(200).coerceAtLeast(0)
        shIdx = perfil.tempos.indexOfFirst { abs(it.segundos - 1.0 / 250) < 1e-6 }.coerceAtLeast(0)
        apIdx = ABERTURAS.indexOf(5.6)
        carregarMedicoes()
        resolver()
    }

    val tempos: List<Tempo> get() = perfil.tempos
    val isos: List<Int> get() = perfil.isos
    val abertura: Double get() = ABERTURAS[apIdx.coerceIn(0, ABERTURAS.lastIndex)]
    val tempo: Tempo get() = tempos[shIdx.coerceIn(0, tempos.lastIndex)]
    val iso: Int get() = isos[isoIdx.coerceIn(0, isos.lastIndex)]

    fun calib(f: Fonte): Double = calibracoes[f] ?: 0.0

    /** EV da cena lido na fonte actual, já com calibração. NaN se ainda não há leitura. */
    val evBase: Double
        get() = when (fonte) {
            Fonte.SENSOR -> luxSensor?.let { Exposicao.evIncidente(it) + calib(Fonte.SENSOR) } ?: Double.NaN
            else -> analise?.let { it.evCena + calib(fonte) } ?: Double.NaN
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

    fun definirPerfil(p: PerfilCorpo) {
        if (perfil.id == p.id) return
        val isoAtual = iso
        val tAtual = tempo.segundos
        perfil = p
        prefs.edit().putString("perfil", p.id).apply()
        isoIdx = Exposicao.maisProximoLog(isoAtual.toDouble(), isos.map { it.toDouble() })
        shIdx = Exposicao.maisProximoLog(tAtual, tempos.map { it.segundos })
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
        luxSensor = lux.toDouble()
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
        val ev = Exposicao.evDePonto(if (evValido) evCena else 12.0, luma.toDouble()) + calib(fonte)
        pontos = pontos + PontoCena(x, y, ev, luma)
    }

    fun limparPontos() { pontos = emptyList() }

    fun mediaPontos(): Double = Exposicao.media(pontos.map { it.ev })
    fun contrastePontos(): Double = Exposicao.contraste(pontos.map { it.ev })

    fun guardarMedicao(): Boolean {
        if (!evValido) return false
        val m = Medicao(
            id = System.currentTimeMillis(),
            data = System.currentTimeMillis(),
            fonte = fonte.nome(),
            ev = evCena,
            lux = Exposicao.luxDeEv(evCena),
            combo = comboTexto,
            perfil = perfil.nomeCurto()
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
                    o.getDouble("lux"), o.getString("combo"), o.getString("perfil")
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
                put("ev", it.ev); put("lux", it.lux); put("combo", it.combo); put("perfil", it.perfil)
            })
        }
        prefs.edit().putString("medicoes", arr.toString()).apply()
    }

    fun definirCalibracao(f: Fonte, v: Double) {
        val c = v.coerceIn(-2.0, 2.0)
        calibracoes[f] = c
        prefs.edit().putFloat("cal_${f.name}", c.toFloat()).apply()
        resolver()
    }

    fun definirUnidade(u: String) { unidade = u; prefs.edit().putString("unidade", u).apply() }
    fun definirFlash(v: Boolean) { flash = v; prefs.edit().putBoolean("flash", v).apply() }
    fun definirManterEcra(v: Boolean) { manterEcra = v; prefs.edit().putBoolean("manter", v).apply() }
    fun definirBrilho(v: Float) { brilho = v.coerceIn(0.02f, 1f); prefs.edit().putFloat("brilho", brilho).apply() }

    /** Rácio entre duas medições (principal, preenchimento). */
    fun racioTexto(): String? {
        val a = medicoes.firstOrNull { it.id == racioA } ?: return null
        val b = medicoes.firstOrNull { it.id == racioB } ?: return null
        val r = Exposicao.racio(a.ev, b.ev)
        val texto = if (abs(r - r.toInt()) < 0.05) "${r.toInt()} : 1" else Exposicao.fmt1(r) + " : 1"
        return texto
    }

    fun avisos(): List<String> {
        val out = mutableListOf<String>()
        val t = tempo.segundos
        if (t > 1.0 / 60) out += "Velocidade lenta para segurar à mão — tripé ou sobe o ISO."
        if (flash && t < perfil.sync) out += "Acima da sincronização de flash (1/${(1.0 / perfil.sync).toInt()}) deste corpo."
        if (iso >= 3200) out += "ISO alto num sensor desta geração: espera ruído nas sombras."
        if (evValido && evCena < 2.0) out += "Luz muito fraca: a leitura perde confiança abaixo de EV 2."
        if (pontos.size > 1 && contrastePontos() > perfil.gamaDinamica)
            out += "Contraste da cena (${Exposicao.fmt1(contrastePontos())} pt) excede a gama típica do sensor (${Exposicao.fmt1(perfil.gamaDinamica)} pt)."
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
    val s = String.format("%.1f", n)
    return s.replace('.', ',').trimEnd('0').trimEnd(',')
}
