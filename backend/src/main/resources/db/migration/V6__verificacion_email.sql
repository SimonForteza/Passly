ALTER TABLE usuarios.usuario ADD COLUMN email_verificado boolean NOT NULL DEFAULT false;
ALTER TABLE usuarios.usuario ADD COLUMN verificacion_hash varchar(64);
ALTER TABLE usuarios.usuario ADD COLUMN verificacion_vence timestamp with time zone;
CREATE UNIQUE INDEX usuario_verificacion_hash_idx ON usuarios.usuario (verificacion_hash);
