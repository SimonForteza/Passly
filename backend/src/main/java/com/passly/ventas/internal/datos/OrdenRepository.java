package com.passly.ventas.internal.datos;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/** Patron DAO / Repository sobre la raiz del agregado, igual que en Eventos. */
public interface OrdenRepository extends JpaRepository<Orden, Long> {

    java.util.Optional<Orden> findByAccesoHash(String hash);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select o from Orden o where o.id=:id")
    java.util.Optional<Orden> bloquear(@org.springframework.data.repository.query.Param("id") Long id);

    /**
     * Una orden por id, solo si es de ese comprador. Una sola consulta en vez de
     * {@code findById} + comparar en memoria: evita cargar la orden de otro comprador para
     * despues descartarla.
     */
    Optional<Orden> findByIdAndCompradorId(Long id, Long compradorId);

    /**
     * Igual que {@link #findByIdAndCompradorId}, pero trae los items en la misma consulta. La usa
     * el reintento con la misma Idempotency-Key (PAS-52), que arma la respuesta fuera de una
     * transaccion.
     */
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "items")
    Optional<Orden> findWithItemsByIdAndCompradorId(Long id, Long compradorId);

    /**
     * Las ordenes con al menos una entrada de ese evento, cada una una vez (HU-14, PAS-54): las de
     * compradores con cuenta y las de invitados.
     */
    @org.springframework.data.jpa.repository.Query(
            "select distinct o from Orden o join o.items i where i.eventoId = :idEvento order by o.id")
    List<Orden> findConItemsDelEvento(@org.springframework.data.repository.query.Param("idEvento") Long idEvento);

    /** Las ordenes de un comprador, de la mas reciente a la mas antigua. */
    List<Orden> findByCompradorIdOrderByCreadaEnDesc(Long compradorId);
}
