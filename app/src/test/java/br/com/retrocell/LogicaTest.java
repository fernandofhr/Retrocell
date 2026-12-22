package br.com.retrocell;

import static org.junit.Assert.*;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Random;
import org.junit.Test;

public class LogicaTest {
    // 22/12/2026 é uma terça-feira
    private static final int TERCA = 1 << 2;

    private static ZonedDateTime em(int dia, int h, int m) {
        return ZonedDateTime.of(2026, 12, dia, h, m, 0, 0, ZoneId.of("America/Sao_Paulo"));
    }

    @Test public void periodoQueViraANoite() {
        assertNull(Agenda.fimAtual(em(22, 18, 59), TERCA, 1140, 420));
        assertEquals(em(23, 7, 0), Agenda.fimAtual(em(22, 19, 0), TERCA, 1140, 420));
        assertEquals(em(23, 7, 0), Agenda.fimAtual(em(23, 6, 59), TERCA, 1140, 420));
        assertNull(Agenda.fimAtual(em(23, 7, 0), TERCA, 1140, 420));
        assertNull(Agenda.fimAtual(em(23, 20, 0), TERCA, 1140, 420));
        assertNull(Agenda.fimAtual(em(22, 6, 0), TERCA, 1140, 420));
    }

    @Test public void periodoNoMesmoDiaEDiaInteiro() {
        assertEquals(em(22, 17, 0), Agenda.fimAtual(em(22, 12, 0), TERCA, 480, 1020));
        assertNull(Agenda.fimAtual(em(23, 12, 0), TERCA, 480, 1020));
        assertEquals(em(23, 8, 0), Agenda.fimAtual(em(22, 8, 0), TERCA, 480, 480));
    }

    @Test public void proximoInicio() {
        assertEquals(em(22, 19, 0), Agenda.proximoInicio(em(22, 10, 0), TERCA, 1140));
        assertEquals(em(29, 19, 0), Agenda.proximoInicio(em(22, 19, 1), TERCA, 1140));
        assertNull(Agenda.proximoInicio(em(22, 10, 0), 0, 1140));
    }

    @Test public void duracao() {
        assertEquals("9h 13min", Agenda.duracao((9 * 60 + 13) * 60_000L));
        assertEquals("1min", Agenda.duracao(1));
        assertEquals("2h", Agenda.duracao(7_200_000));
    }

    @Test public void saidaDeEmergencia() {
        Saida s = new Saida();
        for (int i = 1; i <= 6; i++) {
            assertFalse(s.passada(i * 1000));
            assertEquals(0, s.contagem(i * 1000));
        }
        assertFalse(s.passada(7000));
        assertEquals(3, s.contagem(7000));
        assertFalse(s.passada(8000));
        assertEquals(2, s.contagem(8000));
        assertFalse(s.passada(9000));
        assertEquals(1, s.contagem(9000));
        assertTrue(s.passada(10_000));
    }

    @Test public void saidaRecomecaDepoisDeUmaPausa() {
        Saida s = new Saida();
        for (int i = 0; i < 9; i++) s.passada(1000);
        assertEquals(0, s.contagem(6001));
        assertFalse(s.passada(6001));
        assertEquals(0, s.contagem(6001));
    }

    @Test public void tecladoAntigo() {
        TecladoAntigo t = new TecladoAntigo(20);
        t.tecla(6, 0);                    // M
        t.tecla(2, 100);                  // a
        for (int i = 1; i <= 6; i++) t.tecla(2, 100 + i * 100); // b c 2 á à â
        t.tecla(2, 800);                  // ã
        t.tecla(3, 900); t.tecla(3, 950); // e
        assertEquals("Mãe", t.texto.toString());
        t.tecla(3, 5000);                 // pausa: letra nova
        assertEquals("Mãed", t.texto.toString());
        t.apagar();
        t.tecla(0, 6000);
        t.trocarCaixa();
        t.tecla(5, 7000);
        assertEquals("Mãe J", t.texto.toString());
        assertTrue(TecladoAntigo.letraNaTecla('Á', 2));
    }

    @Test public void cobrinha() {
        Cobrinha c = new Cobrinha(new Random(1));
        c.comida = new int[]{10, 7};
        c.virar(-1, 0); // não pode voltar por cima de si
        assertFalse(c.rodando);
        c.alternar();
        c.passo();
        assertEquals(10, c.pontos);
        assertEquals(6, c.corpo.size());
        c.comida = new int[]{0, 0};
        for (int i = 0; i < 10; i++) c.passo(); // atravessa a borda
        assertEquals(0, c.corpo.peekFirst()[0]);
        c.virar(0, 1); c.passo();
        c.virar(-1, 0); c.passo();
        c.virar(0, -1); c.passo();
        assertTrue(c.fim);
    }

    @Test public void cobrinhaPodeSeguirOProprioRabo() {
        Cobrinha c = new Cobrinha(new Random(1));
        while (c.corpo.size() > 4) c.corpo.removeLast();
        c.comida = new int[]{0, 0};
        c.alternar();
        for (int i = 0; i < 3; i++) for (int[] d : new int[][]{{0, 1}, {-1, 0}, {0, -1}, {1, 0}}) {
            c.virar(d[0], d[1]);
            c.passo();
        }
        assertFalse(c.fim);
    }
}
