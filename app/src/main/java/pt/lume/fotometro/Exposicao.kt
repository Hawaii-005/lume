package pt.lume.fotometro

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Fotometria e exposição — Kotlin puro, sem Android, para poder ser testado. */
object Exposicao {
    const val K_REFLETIDA = 12.5
    const val LUX_POR_FC = 10.7639
    const val CPL_PARAGENS = 1.5

    fun log2(x: Double): Double = ln(x) / ln(2.0)

    fun evIncidente(lux: Double): Double = log2(max(lux, 0.01) / 2.5)

    fun luxDeEv(ev: Double): Double = 2.5 * 2.0.pow(ev)

    fun luxParaFc(lux: Double): Double = lux / LUX_POR_FC

    fun fcParaLux(fc: Double): Double = fc * LUX_POR_FC

    /** EV100 das definições de exposição (abertura n, tempo t em segundos, ISO). */
    fun evDeAjustes(n: Double, t: Double, iso: Int): Double =
        log2(n * n / t) - log2(iso / 100.0)

    /** EV da cena lido na pré-visualização: y = luma normalizada (0..1), 0,18 = cinzento médio. */
    fun evRefletidaPreview(n: Double, t: Double, iso: Int, y: Double): Double =
        evDeAjustes(n, t, iso) + log2(max(y, 0.005) / 0.18)

    /** EV de um ponto da cena a partir do EV da cena e da luma desse ponto. */
    fun evDePonto(evCena: Double, y: Double): Double = evCena + log2(max(y, 0.005) / 0.18)

    /** Luminância da cena em cd/m² a partir do EV100 (constante de calibração K). */
    fun luminancia(ev: Double): Double = K_REFLETIDA * 2.0.pow(ev) / 100.0

    /** Tempo (s) para o EV efetivo, com compensação (+ = mais claro), ND e CPL já descontados. */
    fun tempoSugerido(
        ev: Double,
        iso: Int,
        n: Double,
        comp: Double = 0.0,
        nd: Int = 0,
        cpl: Double = 0.0
    ): Double {
        val evEfetivo = ev - comp - nd - cpl
        return n * n / (2.0.pow(evEfetivo) * (iso / 100.0))
    }

    /** Desvio em pontos: positivo = sobreexposta face ao EV efetivo. */
    fun desvio(n: Double, t: Double, iso: Int, ev: Double, comp: Double, nd: Int, cpl: Double): Double =
        evDeAjustes(n, t, iso) - (ev - comp - nd - cpl)

    fun tempoComNd(tBase: Double, nd: Int): Double = tBase * 2.0.pow(nd)

    fun paragensRaio(evA: Double, evB: Double): Double = abs(evA - evB)

    fun racio(evA: Double, evB: Double): Double = 2.0.pow(paragensRaio(evA, evB))

    fun percentagemPreenchimento(evA: Double, evB: Double): Int =
        (100.0 / racio(evA, evB)).roundToInt().coerceIn(1, 100)

    fun contraste(evs: List<Double>): Double = if (evs.isEmpty()) 0.0 else evs.max() - evs.min()

    fun media(evs: List<Double>): Double = if (evs.isEmpty()) 0.0 else evs.sum() / evs.size

    // ponytail: estimativa grosseira por R/B da pré-visualização; trocar por COLOR_CORRECTION_GAINS se for preciso rigor.
    /** Estimativa de temperatura de cor a partir das médias R e B da pré-visualização (0..255). */
    fun kelvinEstimado(r: Double, b: Double): Int {
        if (r <= 1.0 || b <= 1.0) return 5500
        val k = 5500.0 * (b / r).pow(0.6)
        return k.roundToInt().coerceIn(2500, 9000)
    }

    /** Encontra o índice com o logaritmo mais próximo (tempos de exposição). */
    fun maisProximoLog(alvo: Double, valores: List<Double>): Int {
        var melhor = 0
        var dist = Double.MAX_VALUE
        valores.forEachIndexed { i, v ->
            val d = abs(log2(v / alvo))
            if (d < dist) { dist = d; melhor = i }
        }
        return melhor
    }

    fun maisProximo(alvo: Double, valores: List<Double>): Int {
        var melhor = 0
        var dist = Double.MAX_VALUE
        valores.forEachIndexed { i, v ->
            val d = abs(v - alvo)
            if (d < dist) { dist = d; melhor = i }
        }
        return melhor
    }

    fun formatarEv(ev: Double): String = String.format("%.1f", ev).replace('.', ',').replace('-', '−')

    fun formatarComSinal(ev: Double): String {
        val s = fmt1(abs(ev))
        return (if (ev >= 0) "+" else "−") + s
    }

    fun fmt1(v: Double): String = String.format("%.1f", v).replace('.', ',')

    fun formatarLux(lux: Double): String =
        if (lux >= 100) String.format("%,d", lux.roundToInt()).replace(',', ' ')
        else fmt1(lux)

    fun formatarFc(fc: Double): String =
        if (fc >= 100) String.format("%,d", fc.roundToInt()).replace(',', ' ')
        else if (fc >= 10) fc.roundToInt().toString()
        else fmt1(fc)

    fun formatarTempo(t: Double): String {
        if (t < 1.0) {
            val inv = (1.0 / t).roundToInt()
            return "1/$inv"
        }
        if (t < 10.0) return fmt1(t) + " s"
        if (t < 60.0) return t.roundToInt().toString() + " s"
        val m = (t / 60).toInt()
        val s = (t - m * 60).roundToInt()
        return if (s > 0) "$m min $s s" else "$m min"
    }

    fun formatarEscala(ev: Double): String = "EV 1 a 20 · " + formatarEv(ev)
}

data class Tempo(val segundos: Double, val rotulo: String)

data class PerfilCorpo(
    val id: String,
    val nome: String,
    val isoMin: Int,
    val isoMax: Int,
    val maisRapido: Double,
    val sync: Double,
    val gamaDinamica: Double
) {
    val isos: List<Int> get() = ISO_TODOS.filter { it in isoMin..isoMax }
    val tempos: List<Tempo> get() = TEMPOS.filter { it.segundos >= maisRapido }
    fun nomeCurto() = if (id == "5d") "5D Mark II" else "1100D"
}

val PERFIL_5D = PerfilCorpo("5d", "Canon EOS 5D Mark II", 50, 25600, 1.0 / 8000, 1.0 / 200, 11.3)
val PERFIL_1100D = PerfilCorpo("1100", "Canon EOS 1100D", 100, 6400, 1.0 / 4000, 1.0 / 200, 10.3)
val PERFIS = listOf(PERFIL_5D, PERFIL_1100D)

val ABERTURAS = listOf(1.4, 1.6, 1.8, 2.0, 2.2, 2.5, 2.8, 3.2, 3.5, 4.0, 4.5, 5.0, 5.6, 6.3, 7.1, 8.0, 9.0, 10.0, 11.0, 13.0, 14.0, 16.0, 18.0, 20.0, 22.0)

val ISO_TODOS = listOf(50, 100, 125, 160, 200, 250, 320, 400, 500, 640, 800, 1000, 1250, 1600, 2000, 2500, 3200, 4000, 5000, 6400, 8000, 10000, 12800, 16000, 20000, 25600)

private fun t(s: Double, r: String) = Tempo(s, r)

val TEMPOS = listOf(
    t(30.0, "30″"), t(25.0, "25″"), t(20.0, "20″"), t(15.0, "15″"), t(13.0, "13″"), t(10.0, "10″"),
    t(8.0, "8″"), t(6.0, "6″"), t(5.0, "5″"), t(4.0, "4″"), t(3.2, "3,2″"), t(2.5, "2,5″"), t(2.0, "2″"),
    t(1.6, "1,6″"), t(1.3, "1,3″"), t(1.0, "1″"), t(0.8, "0,8″"), t(0.6, "0,6″"), t(0.5, "0,5″"), t(0.4, "0,4″"), t(0.3, "0,3″"),
    t(1.0 / 4, "1/4"), t(1.0 / 5, "1/5"), t(1.0 / 6, "1/6"), t(1.0 / 8, "1/8"), t(1.0 / 10, "1/10"), t(1.0 / 13, "1/13"),
    t(1.0 / 15, "1/15"), t(1.0 / 20, "1/20"), t(1.0 / 25, "1/25"), t(1.0 / 30, "1/30"), t(1.0 / 40, "1/40"), t(1.0 / 50, "1/50"),
    t(1.0 / 60, "1/60"), t(1.0 / 80, "1/80"), t(1.0 / 100, "1/100"), t(1.0 / 125, "1/125"), t(1.0 / 160, "1/160"), t(1.0 / 200, "1/200"),
    t(1.0 / 250, "1/250"), t(1.0 / 320, "1/320"), t(1.0 / 400, "1/400"), t(1.0 / 500, "1/500"), t(1.0 / 640, "1/640"), t(1.0 / 800, "1/800"),
    t(1.0 / 1000, "1/1000"), t(1.0 / 1250, "1/1250"), t(1.0 / 1600, "1/1600"), t(1.0 / 2000, "1/2000"), t(1.0 / 2500, "1/2500"), t(1.0 / 3200, "1/3200"),
    t(1.0 / 4000, "1/4000"), t(1.0 / 5000, "1/5000"), t(1.0 / 6400, "1/6400"), t(1.0 / 8000, "1/8000")
)

val COMPENSACOES = listOf(-2.0, -1.6667, -1.3333, -1.0, -0.6667, -0.3333, 0.0, 0.3333, 0.6667, 1.0, 1.3333, 1.6667, 2.0)

fun rotuloCompensacao(c: Double): String = when {
    abs(c) < 0.01 -> "0"
    abs(c - c.roundToInt()) < 0.01 -> (if (c > 0) "+" else "−") + abs(c.roundToInt())
    else -> {
        val ter = kotlin.math.round(abs(c) * 3).toInt()
        val inteiro = ter / 3
        val frac = when (ter % 3) { 1 -> "⅓"; 2 -> "⅔"; else -> "" }
        (if (c > 0) "+" else "−") + (if (inteiro > 0) inteiro.toString() else "") + frac
    }
}

val NDS = listOf(0 to "Sem ND", 1 to "ND2 · 1", 2 to "ND4 · 2", 3 to "ND8 · 3", 6 to "ND64 · 6", 10 to "ND1000 · 10")
