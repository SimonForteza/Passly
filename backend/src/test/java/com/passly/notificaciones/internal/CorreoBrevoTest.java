package com.passly.notificaciones.internal;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class CorreoBrevoTest {
    private final RestClient.Builder builder = RestClient.builder().baseUrl("https://api.brevo.com");
    private final MockRestServiceServer servidor = MockRestServiceServer.bindTo(builder).build();
    private final CorreoBrevo brevo = new CorreoBrevo(builder.build(), JsonMapper.builder().build(),
            "origen@example.org", "piloto@example.org", 100);

    @Test
    void enviaSoloAlDestinatarioDelPilotoYConservaAdjuntosYReintentos() {
        var correo = new Correo("PILOTO@example.org", "Comprobante", "Este es tu comprobante.");
        correo.id = 101L;
        correo.adjuntar("comprobante.pdf", "application/pdf", "JVBERi0=");
        servidor.expect(requestTo("https://api.brevo.com/v3/smtp/email"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.to[0].email").value("piloto@example.org"))
                .andExpect(jsonPath("$.textContent").value("Este es tu comprobante."))
                .andExpect(jsonPath("$.attachment[0].name").value("comprobante.pdf"))
                .andExpect(jsonPath("$.attachment[0].content").value("JVBERi0="))
                .andExpect(jsonPath("$.headers.IdempotencyKey").isString())
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        var repo = mock(CorreoRepository.class);
        var smtp = mock(JavaMailSender.class);
        when(repo.pendientes(any())).thenReturn(List.of(correo));
        var worker = new DespachadorDeCorreo(repo, smtp, "smtp@example.org", Optional.of(brevo));

        worker.enviarPendientes();
        assertThat(correo.estado).isEqualTo("REINTENTO");
        servidor.verify();
    }

    @Test
    void losCorreosAnterioresYOtrosDestinatariosSiguenPorSmtp() {
        var anterior = new Correo("piloto@example.org", "Anterior", "Texto");
        anterior.id = 100L;
        var otro = new Correo("otra@example.org", "Otro destinatario", "Texto");
        otro.id = 101L;
        var repo = mock(CorreoRepository.class);
        var smtp = mock(JavaMailSender.class);
        when(repo.pendientes(any())).thenReturn(List.of(anterior, otro));

        new DespachadorDeCorreo(repo, smtp, "smtp@example.org", Optional.of(brevo)).enviarPendientes();

        verify(smtp, org.mockito.Mockito.times(2)).send(any(SimpleMailMessage.class));
        assertThat(List.of(anterior.estado, otro.estado)).containsOnly("ENVIADO");
        servidor.verify();
    }
}
