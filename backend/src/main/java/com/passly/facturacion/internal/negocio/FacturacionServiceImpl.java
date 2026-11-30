package com.passly.facturacion.internal.negocio;

import com.passly.facturacion.FacturaNoEncontradaException;
import com.passly.facturacion.FacturaAutorizada;
import com.passly.facturacion.FacturacionService;
import com.passly.facturacion.dto.FacturaDTO;
import com.passly.facturacion.internal.datos.FacturaRepository;
import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Service
class FacturacionServiceImpl implements FacturacionService {
    private final FacturaRepository repository;
    private final ClienteAfip afip;
    private final ApplicationEventPublisher eventos;
    FacturacionServiceImpl(FacturaRepository repository, ClienteAfip afip, ApplicationEventPublisher eventos) {
        this.repository = repository;
        this.afip = afip;
        this.eventos = eventos;
    }
    @Transactional
    public void registrarOrdenPagada(Long idOrden,Long idComprador,BigDecimal total,OffsetDateTime cobradaEn) {
        registrarOrdenPagada(idOrden,idComprador,total,cobradaEn,null,null);
    }
    @Override
    @Transactional
    public void registrarOrdenPagada(Long idOrden,Long idComprador,BigDecimal total,OffsetDateTime cobradaEn,
            String compradorNombre,String compradorEmail) {
        if (idOrden == null || idOrden <= 0 || (idComprador != null && idComprador <= 0)
                || total == null || total.signum() < 0 || cobradaEn == null) {
            throw new IllegalArgumentException("Mensaje orden.pagada incompleto o invalido");
        }
        boolean insertada= idComprador==null && compradorNombre!=null && compradorEmail!=null
                ? repository.insertarInvitadoSiNoExiste(idOrden,null,compradorNombre,compradorEmail,total,cobradaEn)==1
                : repository.insertarSiNoExiste(idOrden,idComprador,total,cobradaEn)==1;
        if (!insertada && repository.bloquearEstado(idOrden).filter("PENDIENTE_AFIP"::equals).isEmpty()) {
            return;
        }

        try {
            String cae = afip.solicitarFacturacion(idOrden, total);
            repository.registrarAutorizacion(idOrden, cae);
            eventos.publishEvent(new FacturaAutorizada(idOrden, compradorEmail, total, cobradaEn, cae));
        } catch (ClienteAfip.Rechazo rechazo) {
            repository.registrarRechazo(idOrden, rechazo.getMessage());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public FacturaDTO consultarFacturaDeOrden(Long idOrden, Long idComprador) {
        var factura = repository.buscarDeComprador(idOrden, idComprador)
                .orElseThrow(() -> new FacturaNoEncontradaException(idOrden));
        return switch (factura.getEstado()) {
            case "AUTORIZADA" -> new FacturaDTO(idOrden, FacturaDTO.Estado.AUTORIZADA, factura.getCae(), null);
            case "RECHAZADA" -> new FacturaDTO(idOrden, FacturaDTO.Estado.RECHAZADA, null, factura.getMotivoRechazo());
            default -> new FacturaDTO(idOrden, FacturaDTO.Estado.PENDIENTE, null, null);
        };
    }
}
