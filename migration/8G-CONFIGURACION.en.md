# RF-64 · 8G · Preparing the Spring Boot configuration

[Español (México)](8G-CONFIGURACION.md) · **English (US)**

At the 8H cutover, option B computed title and memory embeddings locally and let Atlas generate embeddings for FAQs and policies. Since [subphase B](SUBFASE-B-PLAN.en.md#activity-log) on December 15, 2026, Atlas also generates title and memory embeddings with `voyage-4`. The tables retain the checks that preceded the change. The [8H cutover](8H-VERIFICACION.en.md#cutover-results) is complete. You can use this check to repeat profile validation without starting the application or changing the cluster.

## Offline check

From the repository root, with the local Maven repository ready, run the following in PowerShell.

```powershell
.\mvnw.cmd -o "-Dtest=PerfilesMongoTests,PreparacionTrasladoAtlasTests,ValidacionAtlasTests,WellmartPropertiesTests" test
```

The [ten readiness tests](../src/test/java/cloud/bigfito/rag/config/PreparacionTrasladoAtlasTests.java) load the base and Atlas YAML files in test contexts without importing credential files or querying DNS. They check property binding, separation of application and registration URIs, exclusion of registration components from the regular profile, and rejection of an insecure URI or a missing registration URI with `seed`. Including the seven [profile selection cases](../src/test/java/cloud/bigfito/rag/config/PerfilesMongoTests.java), the combined result was **40/40**. Coverage includes empty or malformed hosts, misleading DNS suffixes, swapped accounts, an inherited registration URI, and overrides for TLS, database, and vector mode. The tests do not verify M10 accounts.

## Runtime profiles

The application defaults to `atlas`. For Community, select `local`. Profiles are mutually exclusive. Auxiliary profiles require a target, for example `local,dev` or `atlas,seed`. The [test configuration](../src/test/resources/config/application.properties) defaults to the lab and stays outside the JAR.

The [application.yml](../src/main/resources/application.yml) file imports the environment file from the working directory. Start at the project root, including in IntelliJ. Use the [Atlas variables](../docs/guia-tecnica.en.md#-starting-the-application) from the [configuration](../docs/guia-tecnica.en.md#-getting-started). Verify that the DNS name in `WELLMART_ATLAS_HOST` belongs to the intended M10. The Atlas URI combines the username, encoded password, and DNS name. The profile validates the target, TLS, database, and search mode. Community variables apply only to the local profile.

The [launcher](../scripts/iniciar-atlas.ps1) starts the JAR from the root. The optional `-HostAtlas` parameter checks the host against the environment file. If MONGODB_ATLAS_PASSWORD is empty and the URI still contains its placeholder, the launcher prompts for the password and passes it to Java in encoded form. When starting without the launcher, supply the encoded password in `MONGODB_ATLAS_PASSWORD` and check for unintended runtime overrides. Keep secrets out of command arguments.

For a separate registration request, the `atlas,seed` process must receive both URIs with the expected accounts and the same `WELLMART_ATLAS_HOST`. Do not reuse that environment to start the regular service. Rejection messages identify the property to correct without exposing URIs or values.

## Checking the target before cutover

The technical lead must compare these values with the effective deployment configuration, including external overrides. Record only the outcome of each check.

| Check | Condition for proceeding |
|---|---|
| Application | The expected profile is `atlas` without `seed`. The `MONGODB_ATLAS_URI` variable corresponds to `wellmart_app` on the agreed M10. The effective database is `wellmart`, the scheme is `mongodb+srv`, and TLS is enabled with certificate and hostname verification. |
| Operator registration | Keep `MONGODB_ATLAS_ALTA_URI` out of the regular process. When registration is authorized, provide it only to the separate process with `atlas,seed`. It must use `wellmart_alta` on the same cluster and database. Restoring existing operators does not require registration. |
| Permissions | Check users, effective roles, and M10 restrictions against [RF-09](MIGRATION-TO-ATLAS.en.md#34-security-least-privilege-roles-and-users-in-atlas-07-usuarios-y-rolesjs). Keep administrative and migration accounts outside the application. |
| Knowledge | `wellmart.busqueda.modo-vector=atlas-auto-embed` and the indexes for `faq` and `policy` use `voyage-4` on `content`. |
| Local services | PostgreSQL stays local with `wellmart_copilot`. At the 8H cutover, history and memory used `voyage-4-nano` with 1024 dimensions and a loopback URL. Since subphase B, the `atlas` profile uses `wellmart.memoria.modo-vector=atlas-auto-embed` and no longer calls that provider. |

[ValidacionAtlas](../src/main/java/cloud/bigfito/rag/config/ValidacionAtlas.java) checks the declared target and accounts against the expected configuration. Obtain the DNS name from an independently confirmed source. Startup checks cover neither Atlas role assignments nor index availability. Verify both on the M10 before switching. Stop on any discrepancy and keep URIs, passwords, and connection logs private.
