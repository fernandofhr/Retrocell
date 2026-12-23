package br.com.retrocell;

import static org.junit.Assert.*;

import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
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

    @Test public void variosHorarios() {
        List<Programa> l = Programa.ler("4,540,720;4,690,1080;1,840,900"); // terça 9-12, terça 11:30-18, domingo 14-15
        assertEquals("4,540,720;4,690,1080;1,840,900", Programa.gravar(l));
        assertEquals(em(22, 12, 0), Agenda.fimAtual(em(22, 10, 0), l));
        assertEquals(em(22, 18, 0), Agenda.fimAtual(em(22, 11, 45), l));
        assertNull(Agenda.fimAtual(em(22, 18, 0), l));
        assertEquals(em(27, 14, 0), Agenda.proximoInicio(em(22, 18, 0), l));
        assertNull(Agenda.proximoInicio(em(22, 18, 0), Programa.ler("")));
    }

    @Test public void historico() {
        Historico h = Historico.ler("");
        ZoneId z = ZoneId.of("America/Sao_Paulo");
        h.periodo(em(21, 22, 0).toInstant().toEpochMilli(), em(22, 7, 0).toInstant().toEpochMilli(), z);
        h.saida(em(22, 9, 0).toLocalDate());
        h = Historico.ler(h.gravar());
        assertArrayEquals(new int[]{540, 1}, h.semana(em(22, 9, 0).toLocalDate()));
        assertArrayEquals(new int[]{420, 1}, h.semana(em(28, 9, 0).toLocalDate()));
        assertArrayEquals(new int[]{0, 0}, h.semana(em(31, 9, 0).toLocalDate()));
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

    @Test public void escrita() {
        Escrita e = new Escrita();
        for (char c : "oi, mãe. tudo".toCharArray()) e.letra(c);
        assertEquals("Oi, mãe. Tudo", e.texto.toString());
        e.apagar();
        assertEquals("Oi, mãe. Tud", e.texto.toString());
        assertTrue(Escrita.letraNaTecla('Á', 2));
    }

    /** Teclas: dígitos, "," % + - x / = e "c" para apagar. */
    private static String conta(String teclas) {
        Calculadora c = new Calculadora();
        for (char k : teclas.toCharArray()) {
            if (Character.isDigit(k)) c.digito(k - '0');
            else if (k == ',') c.virgula();
            else if (k == '%') c.porcento();
            else if (k == '=') c.igual();
            else if (k == 'c') c.apagar();
            else c.operacao(k);
        }
        return c.visor();
    }

    @Test public void calculadora() {
        assertEquals("0,3", conta("0,1+0,2="));
        assertEquals("1.234.567", conta("1234567"));
        assertEquals("9", conta("1+2x3="));
        assertEquals("220", conta("200+10%="));
        assertEquals("180", conta("200-10%="));
        assertEquals("0,1", conta("10%"));
        assertEquals("0,33333333333", conta("1/3="));
        assertEquals("1", conta("1/3x3="));
        assertEquals("Erro", conta("5/0="));
        assertEquals("7", conta("5/0=7"));
        assertEquals("−2", conta("3-5="));
        assertEquals("6", conta("2+x3="));
        assertEquals("12", conta("123c"));
        assertEquals("0", conta("7+3=c"));
        assertEquals("4", conta("7+3=4"));
        assertEquals("15", conta("7+3=+5="));
        assertEquals("0,", conta(","));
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
