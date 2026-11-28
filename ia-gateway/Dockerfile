# Gateway de IA de Passly (PAS-57). Node sin dependencias externas: no hay npm install.
FROM node:22.21-alpine
WORKDIR /app
COPY package.json ./
COPY src ./src
# Usuario sin privilegios que ya trae la imagen oficial.
USER node
EXPOSE 8090
CMD ["node", "src/server.mjs"]
