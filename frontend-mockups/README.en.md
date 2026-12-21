# Wellmart ROC · Frontend mockups

[Español (México)](README.md) · **English (US)**

This directory organizes the static frontend mockups by version so visual design can evolve cleanly without breaking historical references.

| Version | Status | Catalog | Notes |
|---|---|---|---|
| [v2](v2/README.en.md) | Current (integrated) | [v2/index.html](v2/index.html) | All 23 operational views with the active visual direction already integrated into `src/main/resources/`, plus a future voice concept without backend |

*(The historical `v1` series was removed from the active tree after completing the migration to `v2` and remains preserved in Git history.)*

To export a browsable snapshot of the 23 current production views into `target/mockups-v2/` (without overwriting `v2`):

```powershell
.\mvnw.cmd -q -Pexportar-mockups test-compile exec:java
```
