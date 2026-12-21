# Wellmart ROC · Maquetas del frontend

**Español (México)** · [English (US)](README.en.md)

Este directorio organiza las maquetas estáticas del frontend por versión para que el diseño gráfico evolucione de forma ordenada sin perder trazabilidad.

| Versión | Estado | Catálogo | Notas |
|---|---|---|---|
| [v2](v2/README.md) | Vigente (integrada) | [v2/index.html](v2/index.html) | Las 23 vistas operativas con la dirección visual vigente ya integradas en `src/main/resources/`, más un concepto futuro de voz sin backend |

*(La serie histórica `v1` fue retirada del árbol activo tras completar la migración a `v2` y se conserva en el historial de Git.)*

Para exportar una copia navegable de las 23 vistas productivas actuales hacia `target/mockups-v2/` (sin sobreescribir `v2`):

```powershell
.\mvnw.cmd -q -Pexportar-mockups test-compile exec:java
```
