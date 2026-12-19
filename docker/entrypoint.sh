#!/bin/sh
set -eu

# Si WELLMART_ATLAS_HOST llega vacío desde Compose, quitarlo para que ValidacionAtlas lo trate como ausente.
if [ -z "${WELLMART_ATLAS_HOST:-}" ]; then
  unset WELLMART_ATLAS_HOST
fi

# En el perfil local dentro de Docker Compose, redirigir localhost/127.0.0.1 de .env al servicio mongod.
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
