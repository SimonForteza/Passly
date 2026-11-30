/**
 * <b>ServicioDeAsistente</b>: la funcionalidad de IA de Passly (PAS-57). Sugiere la descripcion de
 * un evento a partir de los datos que el organizador ya cargo, y la devuelve como <b>borrador</b>:
 * nunca se guarda sola, el organizador la revisa y decide.
 *
 * <p>El modelo de lenguaje no se llama directo: el backend le habla a un <b>gateway de IA</b>
 * propio ({@code ia-gateway/}, Node), que es el unico que conoce la API key del proveedor, aplica
 * el timeout, el limite de uso por usuario y escribe logs sin contenido. Del lado de Java, el
 * Port {@code ModeloDeLenguaje} y su Adapter {@code GatewayDeIa} repiten el patron que ya usa
 * Ventas con la pasarela de pago (ADR-004): cambiar de proveedor no toca la logica.
 *
 * <p><b>Sin dependencias de otros componentes</b>, igual que {@code pagos}: no lee la base ni
 * consulta eventos. Los datos del evento los manda la web, que ya los tiene en pantalla. Por eso
 * el modelo no puede recibir datos de otro usuario ni de otra productora: la fuga de datos esta
 * descartada por diseno, no por un filtro.
 */
@org.springframework.modulith.ApplicationModule(allowedDependencies = {})
package com.passly.asistente;
