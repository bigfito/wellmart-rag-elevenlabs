#!/bin/sh
set -eu

# Si WELLMART_ATLAS_HOST llega vacío desde Compose, quitarlo para que ValidacionAtlas lo trate como ausente.
if [ -z "${WELLMART_ATLAS_HOST:-}" ]; then
  unset WELLMART_ATLAS_HOST
fi

# En el perfil local dentro de Docker Compose, redirigir localhost/127.0.0.1 de .env al servicio mongod
# y esperar brevemente a que mongod, mongot y embeddings respondan antes de arrancar la JVM.
esperar_servicio_local() {
  nombre="$1"
  shift
  limite="${LOCAL_DEPS_WAIT_SECONDS:-90}"
  transcurrido=0
  while ! "$@" >/dev/null 2>&1; do
    if [ "$transcurrido" -ge "$limite" ]; then
      echo "Aviso: $nombre no respondió tras ${limite}s; continuando arranque de la aplicación." >&2
      return 0
    fi
    if [ "$transcurrido" -eq 0 ]; then
      echo "Perfil local: esperando a $nombre..."
    fi
    sleep 2
    transcurrido=$((transcurrido + 2))
  done
}

case ",${SPRING_PROFILES_ACTIVE:-atlas}," in
  *,local,*)
    if [ -n "${MONGODB_URI:-}" ]; then
      MONGODB_URI="$(printf '%s' "$MONGODB_URI" | sed -E 's#([@/])(localhost|127\.0\.0\.1|\[::1\]):[0-9]+/#\1mongod:27017/#g')"
      export MONGODB_URI
    fi
    if [ -n "${MONGODB_ALTA_URI:-}" ]; then
      MONGODB_ALTA_URI="$(printf '%s' "$MONGODB_ALTA_URI" | sed -E 's#([@/])(localhost|127\.0\.0\.1|\[::1\]):[0-9]+/#\1mongod:27017/#g')"
      export MONGODB_ALTA_URI
    fi
    case "${MONGODB_URI:-}" in
      *@mongod:27017/*|*//mongod:27017/*)
        esperar_servicio_local "mongod:27017" nc -z -w 2 mongod 27017
        esperar_servicio_local "mongot:8080/health" wget -q -T 2 -O /dev/null http://mongot:8080/health
        ;;
    esac
    case "${EMBEDDINGS_URL:-}" in
      http://embeddings:8080/*)
        esperar_servicio_local "embeddings:8080/health" wget -q -T 2 -O /dev/null http://embeddings:8080/health
        ;;
    esac
    ;;
esac

exec /opt/jre/bin/java \
  -XX:+UseContainerSupport \
  -XX:MaxRAMPercentage=75.0 \
  -XX:+UseCompactObjectHeaders \
  -XX:+ExitOnOutOfMemoryError \
  -Djava.security.egd=file:/dev/./urandom \
  ${JAVA_OPTS:-} \
  -jar /app/app.jar "$@"
