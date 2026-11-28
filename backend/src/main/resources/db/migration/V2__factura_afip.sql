ALTER TABLE facturacion.factura
    ADD COLUMN IF NOT EXISTS cae varchar(14),
    ADD COLUMN IF NOT EXISTS motivo_rechazo varchar(200);
