package com.passly.notificaciones.internal;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import jakarta.mail.internet.MimeMultipart;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;
class DespachadorDeCorreoTest {
    @Test void smtpConservaElTipoMimeDelPdf() throws Exception {
        var repository = mock(CorreoRepository.class);
        var smtp = mock(JavaMailSender.class);
        var correo = new Correo("persona@test.com", "Comprobante", "Demostración");
        correo.adjuntar("comprobante.pdf", "application/pdf", "JVBERi0=");
        var mensaje = new MimeMessage(Session.getInstance(new Properties()));
        when(repository.pendientes(any())).thenReturn(List.of(correo));
        when(smtp.createMimeMessage()).thenReturn(mensaje);

        new DespachadorDeCorreo(repository, smtp, "passly@test.com", Optional.empty()).enviarPendientes();

        verify(smtp).send(mensaje);
        mensaje.saveChanges();
        var partes = (MimeMultipart) mensaje.getContent();
        var adjunto = partes.getBodyPart(1);
        assertThat(adjunto.getFileName()).isEqualTo("comprobante.pdf");
        assertThat(adjunto.isMimeType("application/pdf")).isTrue();
        assertThat(adjunto.getInputStream().readAllBytes()).containsExactly(37, 80, 68, 70, 45);
        assertThat(correo.estado).isEqualTo("ENVIADO");
    }

    @Test void smtpCaidoReintentaSinPerderCorreoYLuegoEntrega() {
        var repository=mock(CorreoRepository.class); var smtp=mock(JavaMailSender.class);
        var correo=new Correo("persona@test.com","Invitación","Contenido");
        when(repository.pendientes(any())).thenReturn(List.of(correo));
        doThrow(new MailSendException("Sin conexión")).doNothing().when(smtp).send(any(SimpleMailMessage.class));
        var worker=new DespachadorDeCorreo(repository,smtp,"passly@test.com",Optional.empty());
        worker.enviarPendientes();
        assertThat(correo.estado).isEqualTo("REINTENTO");
        assertThat(correo.proximoIntento).isAfter(OffsetDateTime.now());
        worker.enviarPendientes();
        assertThat(correo.estado).isEqualTo("ENVIADO"); assertThat(correo.intentos).isEqualTo(2);
    }
}
