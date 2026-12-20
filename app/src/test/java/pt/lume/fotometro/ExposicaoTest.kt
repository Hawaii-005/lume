package pt.lume.fotometro

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class ExposicaoTest {
    private val eps = 1e-6

    @Test fun evIncidenteDeLux() {
        assertEquals(12.0, Exposicao.evIncidente(2.5 * 2.0.pow(12)), eps)
        assertEquals(0.0, Exposicao.evIncidente(2.5), eps)
    }

    @Test fun luxDeEvEInverso() {
        assertEquals(10240.0, Exposicao.luxDeEv(12.0), 1e-6)
        for (ev in -2..16) {
            assertEquals(ev.toDouble(), Exposicao.evIncidente(Exposicao.luxDeEv(ev.toDouble())), eps)
        }
    }

    @Test fun luxFootCandles() {
        assertEquals(10.7639, Exposicao.fcParaLux(1.0), 1e-4)
        assertEquals(1.0, Exposicao.luxParaFc(10.7639), 1e-6)
        assertEquals(100.0, Exposicao.fcParaLux(Exposicao.luxParaFc(100.0)), 1e-6)
    }

    @Test fun evDeAjustes() {
        // f/8, 1/125 s, ISO 100
        assertEquals(12.965784, Exposicao.evDeAjustes(8.0, 1.0 / 125, 100), 1e-4)
        // subir o ISO em 1 ponto tira 1 EV às definições
        assertEquals(Exposicao.evDeAjustes(8.0, 1.0 / 125, 100) - 1.0,
            Exposicao.evDeAjustes(8.0, 1.0 / 125, 200), eps)
    }

    @Test fun tempoSugeridoSemFiltros() {
        val t = Exposicao.tempoSugerido(12.0, 200, 5.6)
        assertEquals(31.36 / 8192.0, t, 1e-9)
        val iso100 = Exposicao.tempoSugerido(12.0, 100, 5.6)
        val tempos = TEMPOS.map { it.segundos }
        val i = Exposicao.maisProximoLog(iso100, tempos)
        assertEquals(1.0 / 125.0, tempos[i], 1e-9)
    }

    @Test fun compensacaoAbreOuFecha() {
        val base = Exposicao.tempoSugerido(12.0, 200, 5.6)
        val maisClaro = Exposicao.tempoSugerido(12.0, 200, 5.6, comp = 1.0)
        assertEquals(base * 2.0, maisClaro, eps)
        val maisEscuro = Exposicao.tempoSugerido(12.0, 200, 5.6, comp = -2.0)
        assertEquals(base / 4.0, maisEscuro, eps)
    }

    @Test fun ndCadaParagemDuplicaOTempo() {
        assertEquals(1.0 / 250.0 * 4, Exposicao.tempoComNd(1.0 / 250.0, 2), eps)
        assertEquals(4.096, Exposicao.tempoComNd(1.0 / 250.0, 10), eps)
        assertEquals(Exposicao.tempoSugerido(12.0, 100, 8.0),
            Exposicao.tempoSugerido(12.0, 100, 8.0, nd = 0), eps)
        assertEquals(Exposicao.tempoSugerido(12.0, 100, 8.0) * 8,
            Exposicao.tempoSugerido(12.0, 100, 8.0, nd = 3), eps)
    }

    @Test fun cplCusto() {
        val base = Exposicao.tempoSugerido(12.0, 100, 5.6)
        val comCpl = Exposicao.tempoSugerido(12.0, 100, 5.6, cpl = Exposicao.CPL_PARAGENS)
        assertEquals(base * 2.0.pow(1.5), comCpl, 1e-9)
    }

    @Test fun desvioZeroQuandoAsDefinicoesBatemCerto() {
        val t = Exposicao.tempoSugerido(12.0, 100, 5.6)
        assertEquals(0.0, Exposicao.desvio(5.6, t, 100, 12.0, 0.0, 0, 0.0), 1e-9)
        assertTrue(Exposicao.desvio(5.6, t / 2, 100, 12.0, 0.0, 0, 0.0) > 0)
    }

    @Test fun refletidaComK() {
        val ev = Exposicao.evRefletidaPreview(2.8, 1.0 / 60, 400, 0.18)
        assertEquals(Exposicao.evDeAjustes(2.8, 1.0 / 60, 400), ev, eps)
        assertEquals(12.5 * 2.0.pow(12) / 100.0, Exposicao.luminancia(12.0), eps)
        assertEquals(12.0, Exposicao.evDePonto(12.0, 0.18), eps)
    }

    @Test fun raciosDeCena() {
        assertEquals(0.0, Exposicao.paragensRaio(10.0, 10.0), eps)
        assertEquals(2.0, Exposicao.paragensRaio(10.0, 12.0), eps)
        assertEquals(4.0, Exposicao.racio(10.0, 12.0), eps)
        assertEquals(25, Exposicao.percentagemPreenchimento(10.0, 12.0))
        assertEquals(2, Exposicao.percentagemPreenchimento(10.0, 16.0))
        assertEquals(100, Exposicao.percentagemPreenchimento(10.0, 10.0))
        assertEquals(13, Exposicao.percentagemPreenchimento(10.0, 13.0))
    }

    @Test fun multiponto() {
        assertEquals(12.0, Exposicao.media(listOf(10.0, 12.0, 14.0)), eps)
        assertEquals(4.0, Exposicao.contraste(listOf(10.0, 12.0, 14.0)), eps)
        assertEquals(0.0, Exposicao.contraste(emptyList()), eps)
    }

    @Test fun kelvinEstimado() {
        assertEquals(5500, Exposicao.kelvinEstimado(120.0, 120.0))
        val quente = Exposicao.kelvinEstimado(160.0, 120.0)
        assertTrue(quente < 5000)
        val frio = Exposicao.kelvinEstimado(100.0, 140.0)
        assertTrue(frio > 6000)
        assertEquals(9000, Exposicao.kelvinEstimado(10.0, 255.0))
    }

    @Test fun formatos() {
        assertEquals("1/250", Exposicao.formatarTempo(1.0 / 250.0))
        assertEquals("4,1 s", Exposicao.formatarTempo(4.096))
        assertEquals("60″", TEMPOS.first().rotulo)
        assertEquals("1/16000", TEMPOS.last().rotulo)
        assertEquals("+1⅓", rotuloCompensacao(1.3333))
        assertEquals("−⅔", rotuloCompensacao(-0.6667))
        assertEquals("0", rotuloCompensacao(0.0))
    }

    @Test fun escalasUniversais() {
        assertEquals(50, ISO_TODOS.first())
        assertEquals(102400, ISO_TODOS.last())
        assertEquals(0.95, ABERTURAS.first(), 1e-9)
        assertEquals(64.0, ABERTURAS.last(), 1e-9)
        assertEquals(60.0, TEMPOS.first().segundos, 1e-9)
        assertEquals(1.0 / 16000, TEMPOS.last().segundos, 1e-12)
        assertTrue(ISO_TODOS.zipWithNext().all { it.first < it.second })
        assertTrue(ABERTURAS.zipWithNext().all { it.first < it.second })
        assertTrue(TEMPOS.zipWithNext().all { it.first.segundos > it.second.segundos })
    }
    @Test fun precisaoEZonas() {
        assertEquals(5, Exposicao.zona(12.0, 12.0))
        assertEquals(7, Exposicao.zona(14.0, 12.0))
        assertEquals(1, Exposicao.zona(2.0, 12.0))
        assertEquals(9, Exposicao.zona(30.0, 12.0))
        assertEquals(0.0, Exposicao.calibracaoInterpolada(0.0, 0.0, 10.0), 1e-9)
        assertEquals(-0.5, Exposicao.calibracaoInterpolada(-0.5, 0.5, 4.0), 1e-9)
        assertEquals(0.5, Exposicao.calibracaoInterpolada(-0.5, 0.5, 15.0), 1e-9)
        assertEquals(0.0, Exposicao.calibracaoInterpolada(-0.5, 0.5, 9.5), 1e-9)
        assertEquals(30, Exposicao.incerteza(false))
        assertEquals(10, Exposicao.incerteza(true))
    }

    @Test fun gelatinaPorMireds() {
        assertEquals(0, Exposicao.mireds(5600, 5600))
        assertTrue(Exposicao.mireds(5600, 3200) < -100)
        assertTrue(Exposicao.mireds(3200, 5600) > 100)
        assertEquals("sem gelatina — já está igualada", Exposicao.sugestaoGelatina(5600, 5600))
        assertTrue(Exposicao.sugestaoGelatina(5600, 5000).startsWith("CTB"))
        assertTrue(Exposicao.sugestaoGelatina(5600, 7000).startsWith("CTO"))
    }

    @Test fun cinemaRegraDos180() {
        assertEquals(1.0 / 50.0, Exposicao.tempoCinema(25, 180), 1e-12)
        assertEquals(1.0 / 48.0, Exposicao.tempoCinema(24, 180), 1e-12)
        assertEquals(1.0 / 120.0, Exposicao.tempoCinema(60, 180), 1e-12)
        // EV 12, ISO 100, f/5.6 → ~1/125 s; cinema 25 fps 180° pede 1/50 → ND ~1.3 pontos
        val nd = Exposicao.ndParaCinema(25, 180, 12.0, 100, 5.6)
        assertTrue(nd > 1.0 && nd < 1.7)
    }
}
