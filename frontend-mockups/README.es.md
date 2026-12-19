# Wellmart ROC · Maquetas del frontend

[English](README.md) · **Español (México)**

Este directorio organiza las maquetas estáticas del frontend por versión para que el diseño gráfico evolucione de forma ordenada sin perder trazabilidad.

| Versión | Estado | Catálogo | Notas |
|---|---|---|---|
| [v1](v1/README.es.md) | Vigente | [v1/index.html](v1/index.html) | 23 vistas en español exportadas desde las plantillas Thymeleaf productivas con MockMvc aislado, CSS, tipografías, iconos y adaptador estático |
| [v2](v2/README.es.md) | Completa, pendiente de integrar | [v2/index.html](v2/index.html) | Las 23 vistas con la nueva dirección visual y un concepto de voz. Todavía no está integrada en la aplicación |

Para regenerar `v1` desde la raíz del repositorio:

```powershell
.\mvnw.cmd -q -Pexportar-mockups test-compile exec:java
```
