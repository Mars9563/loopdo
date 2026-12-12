# Runtime image only: CI (and local builds) run `./gradlew :connector:installDist` first.
FROM eclipse-temurin:21-jre-noble
RUN useradd --system --uid 10001 --no-create-home loopdo && install -d -o 10001 -g 10001 -m 700 /data
COPY connector/build/install/connector /app
USER 10001
ENV LOOPDO_CONNECTOR_DATA=/data
ENV JAVA_OPTS="-Xmx256m -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError -XX:TieredStopAtLevel=1"
EXPOSE 8765
ENTRYPOINT ["/app/bin/connector"]
CMD ["serve"]
