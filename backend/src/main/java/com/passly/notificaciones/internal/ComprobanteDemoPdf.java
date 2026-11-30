package com.passly.notificaciones.internal;

import com.passly.facturacion.FacturaAutorizada;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import static org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA;
import static org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName.HELVETICA_BOLD;

final class ComprobanteDemoPdf {
    private static final Color OSCURO = new Color(18, 18, 21);
    private static final Color ROJO = new Color(170, 12, 37);
    private static final Color ROSADO = new Color(255, 240, 242);
    private static final Color GRIS = new Color(239, 239, 243);
    private static final Locale ESPANOL = Locale.forLanguageTag("es-AR");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy", ESPANOL)
            .withZone(ZoneId.of("America/Argentina/Buenos_Aires"));

    private ComprobanteDemoPdf() {}

    static byte[] generar(FacturaAutorizada factura) {
        try (var documento = new PDDocument(); var salida = new ByteArrayOutputStream()) {
            var pagina = new PDPage(PDRectangle.A4);
            documento.addPage(pagina);
            documento.getDocumentInformation().setTitle("Passly - Comprobante de demostración");
            var normal = new PDType1Font(HELVETICA);
            var fuerte = new PDType1Font(HELVETICA_BOLD);
            String total = NumberFormat.getCurrencyInstance(ESPANOL).format(factura.total());
            try (var hoja = new PDPageContentStream(documento, pagina)) {
                bloque(hoja, 0, 631, pagina.getMediaBox().getWidth(), 211, OSCURO);
                bloque(hoja, 0, 835, pagina.getMediaBox().getWidth(), 7, ROJO);
                texto(hoja, fuerte, 32, 48, 775, Color.WHITE, "Passly");
                texto(hoja, fuerte, 31, 48, 718, Color.WHITE, "Comprobante de demostración");
                texto(hoja, normal, 12, 48, 680, Color.WHITE, "Orden #" + factura.orden());

                bloque(hoja, 48, 602, 499, 55, ROSADO);
                bloque(hoja, 48, 602, 5, 55, ROJO);
                texto(hoja, fuerte, 13, 64, 633, ROJO, "SIN VALIDEZ FISCAL");
                texto(hoja, normal, 11, 64, 615, OSCURO, "Autorización simulada por el mock SOAP de Passly.");

                texto(hoja, normal, 11, 48, 561, OSCURO, "Fecha de compra");
                texto(hoja, fuerte, 15, 48, 538, OSCURO, FECHA.format(factura.cobradaEn()));
                texto(hoja, normal, 11, 325, 561, OSCURO, "Estado de la factura");
                texto(hoja, fuerte, 15, 325, 538, OSCURO, "Autorizada en el mock");

                texto(hoja, fuerte, 21, 48, 472, OSCURO, "Detalle de la compra");
                bloque(hoja, 48, 393, 499, 51, GRIS);
                texto(hoja, normal, 13, 64, 413, OSCURO, "Compra de entradas");
                texto(hoja, fuerte, 14, 325, 413, OSCURO, "Total  " + total);

                bloque(hoja, 48, 278, 499, 75, GRIS);
                texto(hoja, normal, 10, 64, 330, OSCURO, "CAE SIMULADO");
                texto(hoja, fuerte, 23, 64, 301, OSCURO, factura.cae());
                texto(hoja, normal, 10, 48, 56, OSCURO, "Passly | Entorno de demostración");
            }
            documento.save(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo generar el comprobante de la orden " + factura.orden(), e);
        }
    }

    private static void bloque(PDPageContentStream hoja, float x, float y, float ancho, float alto, Color color)
            throws IOException {
        hoja.setNonStrokingColor(color);
        hoja.addRect(x, y, ancho, alto);
        hoja.fill();
    }

    private static void texto(PDPageContentStream hoja, PDType1Font fuente, float tamano, float x, float y,
                              Color color, String texto) throws IOException {
        hoja.beginText();
        hoja.setNonStrokingColor(color);
        hoja.setFont(fuente, tamano);
        hoja.newLineAtOffset(x, y);
        hoja.showText(texto);
        hoja.endText();
    }
}
