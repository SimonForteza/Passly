package com.passly.pagos.internal.proveedores;

import com.passly.pagos.internal.ProveedorDePago;
import org.junit.jupiter.api.Test;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * PAS-62: hay un solo {@link ProveedorDePago} activo y lo elige {@code passly.pagos.proveedor}.
 * Sin la propiedad, el mock: la demo y el CI no dependen de Mercado Pago.
 */
class SeleccionDeProveedorTest {

    private final ApplicationContextRunner contexto = new ApplicationContextRunner()
            // Como en la aplicacion: "5s" de passly.pagos.resiliencia.timeout se convierte a Duration.
            .withInitializer(ctx -> ctx.getBeanFactory()
                    .setConversionService(ApplicationConversionService.getSharedInstance()))
            .withBean(RestClient.Builder.class, RestClient::builder)
            .withBean("pasarelaDePago", RestClient.class, () -> RestClient.create("http://localhost:8080"))
            .withUserConfiguration(ProveedorMock.class, ProveedorMercadoPago.class);

    @Test
    void sinLaPropiedadElProveedorEsElMock() {
        contexto.run(ctx -> {
            assertThat(ctx).hasSingleBean(ProveedorDePago.class);
            assertThat(ctx.getBean(ProveedorDePago.class).nombre()).isEqualTo("mock");
        });
    }

    @Test
    void conMercadoPagoYSusCredencialesElProveedorEsMercadoPago() {
        contexto.withPropertyValues(
                        "passly.pagos.proveedor-de-la-demo=mercadopago",
                        "passly.pagos.mercadopago.access-token=TEST-token",
                        "passly.pagos.mercadopago.public-key=TEST-clave")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(ProveedorDePago.class);
                    assertThat(ctx.getBean(ProveedorDePago.class).nombre()).isEqualTo("mercadopago");
                });
    }

    @Test
    void conMercadoPagoSinCredencialesElBackendNoArranca() {
        contexto.withPropertyValues("passly.pagos.proveedor-de-la-demo=mercadopago")
                .run(ctx -> assertThat(ctx).hasFailed()
                        .getFailure().rootCause().hasMessageContaining("PASSLY_MERCADOPAGO_ACCESS_TOKEN"));
    }
}
