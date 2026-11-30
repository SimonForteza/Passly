package com.passly.facturacion;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * DEF-019: el resultado del SOAP con AFIP llega al comprador. Cada estado de la factura se ve
 * mapeado (CAE, motivo de rechazo o pendiente) y una factura ajena no se ve (404, como las ordenes
 * ajenas). El camino completo desde el Fault de negocio lo cubre
 * {@code MensajeriaIntegrationTest.rechazoFiscalPersisteUnMensajeLimpioSinReintentar}.
 */
@SpringBootTest(properties = {
        "passly.facturacion.consumidor-activo=false",
        "passly.mensajeria.publicador-activo=false",
        "passly.mensajeria.consumidores-ticket-activos=false"})
class FacturaDelCompradorTest {

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private JdbcTemplate jdbc;

    private MockMvc mockMvc;
    private long comprador;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        comprador = 900_000_000L + Math.abs(UUID.randomUUID().getMostSignificantBits() % 99_000_000L);
    }

    @Test
    void elCompradorVeLaFacturaAutorizadaConSuCae() throws Exception {
        long orden = factura(comprador, "AUTORIZADA", "12345678901234", null);
        mockMvc.perform(get("/api/facturas/ordenes/" + orden).with(como(comprador)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("AUTORIZADA"))
                .andExpect(jsonPath("$.cae").value("12345678901234"))
                .andExpect(jsonPath("$.motivoRechazo").doesNotExist());
    }

    @Test
    void elRechazoFiscalSeVeConSuMotivoYSinCae() throws Exception {
        long orden = factura(comprador, "RECHAZADA", null, "CUIT inválido");
        mockMvc.perform(get("/api/facturas/ordenes/" + orden).with(como(comprador)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("RECHAZADA"))
                .andExpect(jsonPath("$.motivoRechazo").value("CUIT inválido"))
                .andExpect(jsonPath("$.cae").doesNotExist());
    }

    @Test
    void mientrasAfipNoContestaLaFacturaFiguraPendiente() throws Exception {
        long orden = factura(comprador, "PENDIENTE_AFIP", null, null);
        mockMvc.perform(get("/api/facturas/ordenes/" + orden).with(como(comprador)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("PENDIENTE"));
    }

    @Test
    void laFacturaDeOtroCompradorDa404ComoSiNoExistiera() throws Exception {
        long orden = factura(comprador, "AUTORIZADA", "12345678901234", null);
        mockMvc.perform(get("/api/facturas/ordenes/" + orden).with(como(comprador + 1)))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("12345678901234"))));
        mockMvc.perform(get("/api/facturas/ordenes/" + (orden + 1_000_000)).with(como(comprador)))
                .andExpect(status().isNotFound());
    }

    @Test
    void sinSesionDa401() throws Exception {
        mockMvc.perform(get("/api/facturas/ordenes/1")).andExpect(status().isUnauthorized());
    }

    private long factura(long idComprador, String estado, String cae, String motivo) {
        long orden = Math.abs(UUID.randomUUID().getMostSignificantBits() >>> 1);
        jdbc.update("""
                INSERT INTO facturacion.factura
                    (orden_id, comprador_id, total, cobrada_en, estado, creada_en, cae, motivo_rechazo)
                VALUES (?, ?, 1000, CURRENT_TIMESTAMP, ?, CURRENT_TIMESTAMP, ?, ?)
                """, orden, idComprador, estado, cae, motivo);
        return orden;
    }

    private static RequestPostProcessor como(long idUsuario) {
        return user(String.valueOf(idUsuario)).roles("COMPRADOR");
    }
}
