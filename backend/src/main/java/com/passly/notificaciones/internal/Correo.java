package com.passly.notificaciones.internal;

import jakarta.persistence.*;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@Entity
@Table(name="correo", schema="notificaciones")
class Correo {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @Column(nullable=false) String destinatario;
    @Column(nullable=false) String asunto;
    @Column(nullable=false, columnDefinition="text") String cuerpo;
    @Column(nullable=false) String estado = "PENDIENTE";
    int intentos;
    OffsetDateTime proximoIntento = OffsetDateTime.now();
    @ElementCollection
    @CollectionTable(name = "correo_adjunto", schema = "notificaciones", joinColumns = @JoinColumn(name = "correo_id"))
    @MapKeyColumn(name = "nombre")
    Map<String, Adjunto> adjuntos = new LinkedHashMap<>();

    void adjuntar(String nombre, String tipoMime, String contenidoBase64) {
        adjuntos.put(nombre, new Adjunto(tipoMime, contenidoBase64));
    }

    @Embeddable
    record Adjunto(@Column(name = "tipo_mime", nullable = false, length = 100) String tipoMime,
                   @Column(name = "png_base64", nullable = false, columnDefinition = "text")
                   String contenidoBase64) {}

    protected Correo() {}
    Correo(String destinatario, String asunto, String cuerpo) {
        this.destinatario=destinatario; this.asunto=asunto; this.cuerpo=cuerpo;
    }
}
