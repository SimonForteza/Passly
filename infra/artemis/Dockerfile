FROM apache/artemis:2.53.0-alpine
USER root
RUN apk add --no-cache su-exec \
    && install -d -o 1001 -g 1001 /var/lib/artemis-instance/data
COPY infra/artemis/broker.xml /var/lib/artemis-instance/etc-override/broker.xml
COPY --chmod=0555 infra/artemis/start.sh /usr/local/bin/start-artemis
USER 1001:1001
ENTRYPOINT ["/usr/local/bin/start-artemis"]
CMD ["run"]
