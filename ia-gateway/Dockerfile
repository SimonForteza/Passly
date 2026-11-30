# Gateway de IA de Passly (PAS-57). Node sin dependencias externas: no hay npm install.
FROM node:22.23-alpine
# PAS-61 (Trivy): parches de Alpine al construir, y sin npm/corepack/yarn en la imagen. El gateway
# no tiene dependencias y arranca con `node`, y esas herramientas traian la mayoria de las CVE
# altas y criticas de la imagen base (tar, glob, minimatch, pacote, sigstore).
RUN apk upgrade --no-cache \
    && rm -rf /usr/local/lib/node_modules/npm /usr/local/lib/node_modules/corepack /opt/yarn-* \
    && rm -f /usr/local/bin/npm /usr/local/bin/npx /usr/local/bin/corepack /usr/local/bin/yarn /usr/local/bin/yarnpkg
WORKDIR /app
COPY package.json ./
COPY src ./src
# Usuario sin privilegios que ya trae la imagen oficial.
USER node
EXPOSE 8090
CMD ["node", "src/server.mjs"]
