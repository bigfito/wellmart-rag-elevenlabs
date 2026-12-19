# Wellmart ROC · Frontend mockups

**English** · [Español (México)](README.es.md)

This directory organizes the static frontend mockups by version so visual design can evolve cleanly without breaking historical references.

| Version | Status | Catalog | Notes |
|---|---|---|---|
| [v1](v1/README.md) | Current | [v1/index.html](v1/index.html) | 23 Spanish-language views exported from the production Thymeleaf templates with isolated MockMvc, CSS, fonts, icons and static adapter |
| [v2](v2/README.md) | Complete, integration pending | [v2/index.html](v2/index.html) | All 23 views with the new visual direction and a voice concept. Not yet integrated into the application |

To regenerate `v1` from the repository root:

```powershell
.\mvnw.cmd -q -Pexportar-mockups test-compile exec:java
```
