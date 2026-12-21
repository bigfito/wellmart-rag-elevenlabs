[English](Try-It-Yourself.md) · **Español (México)**

# Pruébalo tú mismo

## Explora las pantallas sin cuenta

Abre [frontend-mockups/v2/index.html](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/frontend-mockups/v2/index.html) desde una copia local del proyecto. Elige cualquiera de las 23 vistas v2. La [guía de maquetas](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/frontend-mockups/README.es.md) explica qué interacciones funcionan sin conexión.

## Ejecuta la aplicación bilingüe en local

Usa Docker Compose, Java 25 y PowerShell desde la raíz del proyecto. Prepara tu entorno privado con la [guía de configuración](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/guia-tecnica.es.md#-puesta-en-marcha). Elige el perfil `local` para Community. Atlas es el predeterminado.

**Usa un laboratorio aislado.** Restaurar con `--clean` o `--drop` puede reemplazar datos existentes. Comprueba el destino y compara las huellas SHA-256 con el [inventario de snapshots](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/data-backup/README.es.md#inventario) antes de restaurar. Omite la restauración si ya tienes preparado el laboratorio.

| Snapshot · 20261220 | Qué encontrarás |
|---|---|
| `postgresql-snapshot-20261220.dump` | PostgreSQL 18.7 · 12 tablas, **5,773 filas**, columnas bilingües `*_en`, 6 vistas y **56/56** reglas de integridad |
| `mongodb-snapshot-20261220.archive.gz` | MongoDB Community 9.0.8 · **859 documentos** en 6 colecciones, incluidas 174 preguntas frecuentes y 454 secciones de políticas entre ES/EN y 12 cuentas de operadores en `usuario` |

1. [Restaura PostgreSQL](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/data-backup/README.es.md#restaurar-postgresql-18-docker-compose). Vuelve a aplicar el rol de solo lectura y los permisos sobre las vistas. Después inicia `fechas` para actualizar las fechas de los pedidos.
2. [Restaura MongoDB Community](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/data-backup/README.es.md#restaurar-mongodb-community-server-docker-compose) directamente en `wellmart`. El archivo ya usa `usuario` en minúsculas, así que omite `--nsFrom` y `--nsTo`. Recrea los usuarios de base de datos y los siete índices de búsqueda. Si necesitas acceso de operador, sigue las instrucciones de `local,seed` de esa guía.
3. Inicia el laboratorio preparado desde PowerShell.

```powershell
$env:SPRING_PROFILES_ACTIVE='local'
docker compose up -d --wait
```

Abre `http://127.0.0.1:8081/login`. Cambia de idioma, abre el catálogo de preguntas frecuentes y consulta un pedido del cliente seleccionado. Estos pasos y la búsqueda vectorial local funcionan sin claves externas. Las respuestas generativas en vivo requieren una `ANTHROPIC_API_KEY` autorizada y pueden generar cargos. Al terminar, usa `docker compose stop` en tu laboratorio dedicado.

Los archivos de configuración local están en [docker/mongod.conf](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docker/mongod.conf) y [docker/mongot.conf](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docker/mongot.conf). La evidencia anterior, incluida la [auditoría de v1.3.0](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/docs/historico/auditoria-documental/v1.3.0/DOCUMENTATION_AUDIT_REPORT.md), está en `docs/historico/`.

## Prueba en un navegador real

Sigue la [guía E2E](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/e2e-agent/README.es.md) con Node.js 24 y la [skill portátil de navegador](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/.agents/skills/wellmart-e2e-browser/SKILL.md). Google Antigravity, Codex, Claude Code, Kimi Code, Grok Build o Visual Studio pueden dirigir la prueba si tienen control del navegador. Node prepara los casos y consolida la evidencia.

- **M1–M8 · `--sin-llm`** cubre 249 casos. Usa el servicio local aislado para M7 y los casos de chat de M8 porque los saludos y las despedidas pueden llamar al proveedor.
- **M1–M8 · `--completo`** cubre 269 casos. Obtén autorización explícita para usar Claude y guardar decisiones en el laboratorio.

## Prueba Atlas

Consulta la [guía de migración a Atlas](https://github.com/bigfito/wellmart-rag-elevenlabs/blob/main/data-backup/ATLAS-MIGRATION-GUIDE.es.md) para configurar un clúster M10, los roles, el acceso de red y `autoEmbed`. PostgreSQL permanece en local.

[Siguiente · Preguntas frecuentes y glosario →](Preguntas-Frecuentes-y-Glosario.md)
