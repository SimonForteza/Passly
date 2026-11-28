FROM python:3.13-alpine
WORKDIR /mock
COPY infra/afip-mock/server.py .
COPY backend/src/main/resources/afip/afip.wsdl .
ENV AFIP_MOCK_HOST=0.0.0.0 AFIP_WSDL=/mock/afip.wsdl
USER 10001:10001
EXPOSE 8088
CMD ["python", "-u", "server.py"]
