-- PAS-52: control de concurrencia optimista sobre el evento. Alimenta el ETag de
-- GET /api/eventos/{id} y el If-Match de PUT /api/eventos/{id} (412 con un ETag viejo).
ALTER TABLE eventos.evento ADD COLUMN version bigint NOT NULL DEFAULT 0;
