# Wellmart ROC · Frontend mockups

**English** · [Español (México)](README.es.md)

This directory organizes the static frontend mockups by version so visual design can evolve cleanly without breaking historical references.

| Version | Status | Catalog | Notes |
|---|---|---|---|
| [v1](v1/README.md) | Historical (archived) | [v1/index.html](v1/index.html) | 23 Spanish-language views exported from the initial frontend version with isolated MockMvc, CSS, fonts, icons and static adapter |
| [v2](v2/README.md) | Current (integrated) | [v2/index.html](v2/index.html) | All 23 operational views with the new visual direction already integrated into `src/main/resources/`, plus a future voice concept without backend |

To export a browsable snapshot of the 23 current production views into `target/mockups-v2/` (without overwriting `v1` or `v2`):

```powershell
.\mvnw.cmd -q -Pexportar-mockups test-compile exec:java
```
