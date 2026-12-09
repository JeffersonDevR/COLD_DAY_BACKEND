package com.sena.cold_day.core.modules.administracion.domain.services;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.sena.cold_day.core.modules.administracion.domain.valueobjects.ResultadoAnalisis;

class AnalizadorComprobanteTest {

    private static final BigDecimal MONTO = new BigDecimal("125000");
    private final AnalizadorComprobante analizador = new AnalizadorComprobante();

    @Test
    void monto_formatoColombiano_coincide() {
        ResultadoAnalisis r = analizador.analizar("Valor $ 125.000,00 Ref 004578AB", MONTO, "004578AB");

        assertThat(r.coincideMonto()).isTrue();
    }

    @Test
    void monto_formatoUS_coincide() {
        assertThat(analizador.analizar("Total: 125,000.00", MONTO, "004578AB").coincideMonto()).isTrue();
    }

    @Test
    void monto_sinSeparadores_coincide() {
        assertThat(analizador.analizar("Pagaste $125000 hoy", MONTO, "004578AB").coincideMonto()).isTrue();
    }

    @Test
    void monto_distintoPorUnPeso_noCoincide() {
        assertThat(analizador.analizar("Valor $ 124.999,00", MONTO, "004578AB").coincideMonto()).isFalse();
    }

    @Test
    void monto_conCentavosDistintosDeCero_noCoincide() {
        assertThat(analizador.analizar("Valor $ 125.000,50", MONTO, "004578AB").coincideMonto()).isFalse();
    }

    @Test
    void monto_numerosPegadosPorEspacio_noSeFusionan() {
        // «125.000 004578» no debe leerse como un solo número gigante ni esconder el 125.000.
        assertThat(analizador.analizar("125.000 004578", MONTO, "004578").coincideMonto()).isTrue();
    }

    @Test
    void referencia_ignoraEspaciosGuionesYMayusculas() {
        ResultadoAnalisis r = analizador.analizar("Ref: 00-45 78ab  Valor 125.000", MONTO, "004578AB");

        assertThat(r.coincideReferencia()).isTrue();
    }

    @Test
    void referenciaMuyCorta_noCoincide() {
        assertThat(analizador.analizar("Ref 12345 Valor 125.000", MONTO, "12345").coincideReferencia()).isFalse();
    }

    @Test
    void referenciaAusenteEnElTexto_noCoincide() {
        assertThat(analizador.analizar("Valor 125.000 Ref 999999", MONTO, "004578AB").coincideReferencia()).isFalse();
    }

    @Test
    void textoVacioONulo_noCoincideNada() {
        assertThat(analizador.analizar("", MONTO, "004578AB").aprobable()).isFalse();
        assertThat(analizador.analizar(null, MONTO, "004578AB").aprobable()).isFalse();
    }

    @Test
    void aprobable_exigeMontoYReferenciaJuntos() {
        assertThat(analizador.analizar("Valor 125.000 Ref 004578AB", MONTO, "004578AB").aprobable()).isTrue();
        assertThat(analizador.analizar("Valor 125.000", MONTO, "004578AB").aprobable()).isFalse();
        assertThat(analizador.analizar("Ref 004578AB", MONTO, "004578AB").aprobable()).isFalse();
    }
}
