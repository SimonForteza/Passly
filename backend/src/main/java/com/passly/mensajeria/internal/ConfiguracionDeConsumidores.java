package com.passly.mensajeria.internal;

import jakarta.jms.ConnectionFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jms.config.DefaultJmsListenerContainerFactory;

@Configuration(proxyBeanMethods = false)
class ConfiguracionDeConsumidores {
    @Bean
    DefaultJmsListenerContainerFactory suscripcionesDeTickets(ConnectionFactory conexion,
            @Value("${passly.mensajeria.consumidores-ticket-activos:true}") boolean activos) {
        var fabrica = new DefaultJmsListenerContainerFactory();
        fabrica.setConnectionFactory(conexion);
        // El método del listener confirma PostgreSQL antes del commit de la sesión JMS.
        fabrica.setSessionTransacted(true);
        fabrica.setAutoStartup(activos);
        return fabrica;
    }
}
