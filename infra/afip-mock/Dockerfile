FROM python:3.14-alpine
RUN apk add --no-cache openssl \
    && install -d -o 10001 -g 10001 -m 0700 /run/afip-private \
    && install -d -o 10001 -g 10001 /run/afip-trust
WORKDIR /mock
COPY infra/afip-mock/server.py infra/afip-mock/
COPY backend/src/main/resources/afip/afip.wsdl backend/src/main/resources/afip/
COPY --chmod=0555 infra/afip-mock/start.sh /usr/local/bin/afip-mock
ENV AFIP_MOCK_HOST=0.0.0.0
USER 10001:10001
EXPOSE 8088
CMD ["/usr/local/bin/afip-mock"]
