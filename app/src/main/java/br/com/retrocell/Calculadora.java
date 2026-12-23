package br.com.retrocell;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/** Calculadora simples: resolve na ordem em que se digita, como as de bolso. */
final class Calculadora {
    private static final int MAX_DIGITOS = 12;

    private BigDecimal acumulado;
    private char operacao;
    private String digitando = "0";
    private boolean novoNumero = true;
    private boolean erro;

    void digito(int d) {
        comecarNumero();
        if (digitando.replaceAll("[^0-9]", "").length() >= MAX_DIGITOS) return;
        digitando = digitando.equals("0") ? String.valueOf(d) : digitando + d;
    }

    void virgula() {
        comecarNumero();
        if (!digitando.contains(".")) digitando += ".";
    }

    private void comecarNumero() {
        if (erro) limpar();
        if (novoNumero) digitando = "0";
        novoNumero = false;
    }

    /** op: + - x / */
    void operacao(char op) {
        if (erro) return;
        if (!novoNumero || operacao == 0) resolver();
        if (erro) return;
        operacao = op;
        novoNumero = true;
    }

    void igual() {
        if (erro) return;
        resolver();
        operacao = 0;
        novoNumero = true;
    }

    /** Sem operação pendente, divide por 100. Em "200 + 10%", transforma 10 em 20. */
    void porcento() {
        if (erro) return;
        BigDecimal v = valor().movePointLeft(2);
        if (acumulado != null && (operacao == '+' || operacao == '-')) v = v.multiply(acumulado);
        digitando = v.signum() == 0 ? "0" : v.round(MathContext.DECIMAL64).stripTrailingZeros().toPlainString();
        novoNumero = false;
    }

    /** Apaga um dígito; num resultado, limpa tudo. */
    void apagar() {
        if (erro || novoNumero) {
            limpar();
            return;
        }
        digitando = digitando.length() > 1 ? digitando.substring(0, digitando.length() - 1) : "0";
        if (digitando.equals("-")) digitando = "0";
    }

    void limpar() {
        acumulado = null;
        operacao = 0;
        digitando = "0";
        novoNumero = true;
        erro = false;
    }

    private BigDecimal valor() {
        return new BigDecimal(digitando.endsWith(".") ? digitando + "0" : digitando);
    }

    private void resolver() {
        BigDecimal b = valor(), r = b;
        if (operacao != 0 && acumulado != null) {
            switch (operacao) {
                case '+': r = acumulado.add(b); break;
                case '-': r = acumulado.subtract(b); break;
                case 'x': r = acumulado.multiply(b); break;
                default:
                    if (b.signum() == 0) {
                        erro = true;
                        return;
                    }
                    r = acumulado.divide(b, MathContext.DECIMAL64);
            }
        }
        r = r.round(MathContext.DECIMAL64);
        acumulado = r;
        digitando = r.toPlainString();
    }

    String visor() {
        if (erro) return "Erro";
        if (!novoNumero) return milhar(digitando);
        BigDecimal v = valor();
        if (v.abs().compareTo(new BigDecimal("1e12")) >= 0) {
            return v.round(new MathContext(7)).stripTrailingZeros().toString().replace('.', ',');
        }
        int inteiros = Math.max(1, v.precision() - v.scale());
        v = v.setScale(Math.max(0, MAX_DIGITOS - inteiros), RoundingMode.HALF_UP).stripTrailingZeros();
        return milhar(v.signum() == 0 ? "0" : v.toPlainString());
    }

    /** O que está pendente, ex.: "1.200 +". */
    String conta() {
        if (erro) return "Não dá para dividir por zero";
        if (operacao == 0 || acumulado == null) return "";
        String s = milhar(acumulado.round(new MathContext(MAX_DIGITOS)).stripTrailingZeros().toPlainString());
        return s + " " + (operacao == '/' ? "÷" : operacao == 'x' ? "×" : operacao == '-' ? "−" : "+");
    }

    private static String milhar(String s) {
        boolean negativo = s.startsWith("-");
        String n = negativo ? s.substring(1) : s;
        int ponto = n.indexOf('.');
        String inteiro = ponto < 0 ? n : n.substring(0, ponto);
        String resto = ponto < 0 ? "" : "," + n.substring(ponto + 1);
        return (negativo ? "−" : "") + inteiro.replaceAll("(?<=\\d)(?=(\\d{3})+$)", ".") + resto;
    }
}
