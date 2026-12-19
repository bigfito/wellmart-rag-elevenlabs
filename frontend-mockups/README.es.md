# Wellmart ROC · Maquetas del frontend

[English](README.md) · **Español (México)**

Este directorio organiza las maquetas estáticas del frontend por versión para que el diseño gráfico evolucione de forma ordenada sin perder trazabilidad.

| Versión | Estado | Catálogo | Notas |
|---|---|---|---|
| [v1](v1/README.es.md) | Histórica (archivada) | [v1/index.html](v1/index.html) | 23 vistas en español exportadas de la primera versión del frontend con MockMvc aislado, CSS, tipografías, iconos y adaptador estático |
| [v2](v2/README.es.md) | Vigente (integrada) | [v2/index.html](v2/index.html) | Las 23 vistas operativas con la nueva dirección visual ya integradas en `src/main/resources/`, más un concepto futuro de voz sin backend |

Para exportar una copia navegable de las 23 vistas productivas actuales hacia `target/mockups-v2/` (sin sobreescribir `v1` ni `v2`):

```powershell
.\mvnw.cmd -q -Pexportar-mockups test-compile exec:java
```
