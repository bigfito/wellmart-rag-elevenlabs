# Wellmart ROC · Frontend mockups

**English** · [Español (México)](README.es.md)

This directory organizes the static frontend mockups by version so visual design can evolve cleanly without breaking historical references.

| Version | Status | Catalog | Notes |
|---|---|---|---|
| [v1](v1/README.md) | Current | [v1/index.html](v1/index.html) | 23 Spanish-language views exported from the production Thymeleaf templates with isolated MockMvc, CSS, fonts, icons and static adapter |

To regenerate `v1` from the repository root:

```powershell
.\mvnw.cmd -q -Pexportar-mockups test-compile exec:java
```
