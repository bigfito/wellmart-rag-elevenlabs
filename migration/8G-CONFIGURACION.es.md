# RF-64 · 8G · Preparación de la configuración de Spring Boot

[English](8G-CONFIGURACION.md) · **Español (México)**

En el corte de 8H, la opción B mantenía el cálculo local de vectores de títulos y memorias y Atlas generaba los de las FAQ y las políticas. Desde la [Subfase B](SUBFASE-B-PLAN.es.md#registro) del 15 de diciembre de 2026, Atlas genera también los de títulos y memorias con `voyage-4`. Las tablas de este documento conservan los controles previos a ese cambio. El [corte de 8H](8H-VERIFICACION.es.md#resultado-del-corte) se completó. Este control permite repetir la validación de perfiles. No activa la aplicación ni modifica el clúster.

## Comprobación sin conexión

Desde la raíz, con el repositorio local de Maven preparado, ejecutar en PowerShell

```powershell
.\mvnw.cmd -o "-Dtest=PerfilesMongoTests,PreparacionTrasladoAtlasTests,ValidacionAtlasTests,WellmartPropertiesTests" test
```

Las [diez pruebas de preparación](../src/test/java/cloud/bigfito/rag/config/PreparacionTrasladoAtlasTests.java) cargan los YAML base y Atlas en contextos de prueba sin importar archivos de credenciales ni consultar DNS. Comprueban el enlace de las propiedades, la separación de las URI de aplicación y alta, la ausencia de los componentes de alta en el perfil normal y el rechazo de una URI insegura o de una URI de alta ausente con `seed`. Con los siete casos de [selección de perfil](../src/test/java/cloud/bigfito/rag/config/PerfilesMongoTests.java), el resultado conjunto fue **40/40**. Incluye casos de host vacío o mal formado, sufijos DNS engañosos, cuentas cruzadas, URI de alta heredada y sobrescrituras de TLS, base de datos y modo vectorial. El ejercicio no verifica las cuentas del M10.

## Perfiles de ejecución

La aplicación usa `atlas` por omisión. Para Community selecciona `local`. Los perfiles son excluyentes y los auxiliares requieren indicar un destino, por ejemplo `local,dev` o `atlas,seed`. La [configuración de pruebas](../src/test/resources/config/application.properties) conserva el laboratorio como destino por omisión y queda fuera del JAR.

El archivo [application.yml](../src/main/resources/application.yml) importa el archivo de entorno del directorio de trabajo. Inicia desde la raíz del proyecto también en IntelliJ. Usa las [variables de Atlas](../docs/guia-tecnica.es.md#-cómo-arrancar-la-aplicación) de la [configuración](../docs/guia-tecnica.es.md#-puesta-en-marcha). Verifica que el DNS de `WELLMART_ATLAS_HOST` corresponda al M10 previsto. La URI de Atlas se compone con el usuario, la contraseña codificada y ese DNS. El perfil valida el destino, TLS, la base y el modo de búsqueda. Las variables de Community quedan reservadas al perfil local.

El [lanzador](../scripts/iniciar-atlas.ps1) inicia el JAR desde la raíz. El parámetro opcional `-HostAtlas` comprueba que el host coincida con el del archivo de entorno. Si MONGODB_ATLAS_PASSWORD está vacía y la URI aún contiene el marcador de esa variable, la solicita y la entrega codificada al proceso Java. Al iniciar sin lanzador, proporciona la contraseña codificada en `MONGODB_ATLAS_PASSWORD` y revisa que el entorno de ejecución no sobrescriba la configuración deseada. No pases secretos en argumentos.

Si se solicita un alta por separado, el proceso `atlas,seed` debe recibir las dos URI con las cuentas previstas y el mismo `WELLMART_ATLAS_HOST`. No reutilizar ese entorno al iniciar el servicio normal. Los mensajes de rechazo identifican la propiedad que se debe corregir sin incluir las URI ni sus valores.

## Comprobación del destino antes del corte

El responsable técnico debe contrastar estos valores con la configuración efectiva de despliegue, incluidas las sobrescrituras externas. Registrar únicamente el resultado de cada control.

| Control | Criterio para continuar |
|---|---|
| Aplicación | El perfil previsto es `atlas` sin `seed`. La variable `MONGODB_ATLAS_URI` corresponde a `wellmart_app` en el M10 acordado. La base efectiva es `wellmart`, el esquema es `mongodb+srv` y TLS está activado con comprobación de certificado y nombre. |
| Alta de operadores | Mantener `MONGODB_ATLAS_ALTA_URI` fuera del proceso normal. Si se autoriza un alta, suministrarla solo al proceso independiente con `atlas,seed`. Debe usar `wellmart_alta` en el mismo clúster y base. Restaurar operadores existentes no requiere ejecutar el alta. |
| Permisos | Comparar usuarios, roles efectivos y restricción al M10 con [RF-09](MIGRATION-TO-ATLAS.es.md#34-seguridad-roles-de-privilegios-mínimos-y-usuarios-en-atlas-07-usuarios-y-rolesjs). Mantener fuera de la aplicación cualquier cuenta administrativa o de migración. |
| Conocimiento | `wellmart.busqueda.modo-vector=atlas-auto-embed` y los índices de `faq` y `policy` usan `voyage-4` sobre `content`. |
| Servicios locales | PostgreSQL permanece local con `wellmart_copilot`. En el corte de 8H, el proveedor de historial y memoria era `voyage-4-nano` con 1024 dimensiones y URL de bucle local. Desde la Subfase B, el perfil `atlas` usa `wellmart.memoria.modo-vector=atlas-auto-embed` y no llama a ese proveedor. |

[ValidacionAtlas](../src/main/java/cloud/bigfito/rag/config/ValidacionAtlas.java) coteja el destino y las cuentas declaradas con la configuración esperada. El nombre DNS debe proceder de una fuente confirmada de forma independiente. Los controles de arranque no comprueban las asignaciones de roles en Atlas ni la disponibilidad de los índices. Verificarlo en el M10 antes del cambio y detenerse ante discrepancias sin publicar URI, contraseñas ni registros de conexión.
