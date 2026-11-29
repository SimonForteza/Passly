# syntax=docker/dockerfile:1
#
# Imagen de la app web de Passly (PAS-48, condicion G1).
#
# Etapa 1 compila la SPA con Vite; etapa 2 la sirve con nginx, que ademas hace de proxy de /api
# hacia el backend. Asi el navegador habla con un solo origen: no hace falta CORS y la cookie
# de sesion del carrito (CLAUDE.md 4.7) viaja sin configuracion cross-site.

# ---- Etapa 1: build ----
FROM node:22.23-alpine AS build
WORKDIR /app

COPY package.json package-lock.json ./
# --ignore-scripts: ninguna dependencia ejecuta scripts de instalacion durante el build
# (SonarCloud docker:S6505). Vite, Rolldown y oxlint traen sus binarios como paquetes
# opcionales, sin postinstall.
RUN npm ci --no-audit --no-fund --ignore-scripts

COPY . .
# Vacio = la API se llama en el mismo origen (/api), ver src/lib/http/httpClient.ts.
ENV VITE_API_BASE_URL=""
RUN npm run build

# ---- Etapa 2: nginx sin root ----
# Imagen oficial de nginx que corre con un usuario sin privilegios y escucha en el 8080
# (SonarCloud docker:S6471).
FROM nginxinc/nginx-unprivileged:1.29-alpine
# PAS-61 (Trivy): la imagen publicada trae paquetes de Alpine con CVE altas y criticas ya
# corregidas (openssl, curl, libxml2, musl, zlib...). Se actualizan al construir y se vuelve al
# usuario sin privilegios de la imagen (101).
USER root
RUN apk upgrade --no-cache
USER 101
ENV NGINX_ENTRYPOINT_LOCAL_RESOLVERS=1 \
    NGINX_ENVSUBST_FILTER="^(NGINX_LOCAL_RESOLVERS|PASSLY_BACKEND_HOST)$" \
    PASSLY_BACKEND_HOST=backend
COPY nginx.conf /etc/nginx/templates/default.conf.template
COPY security-headers.conf /etc/nginx/snippets/security-headers.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 8080
