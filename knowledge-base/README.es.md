# Corpus documental sintético — Wellmart ROC (`knowledge-base/`)

[English](README.md) · **Español (México)**

Este directorio contiene la hoja maestra de hechos, las fuentes editables en texto plano, los scripts deterministas de generación y verificación con **Apache PDFBox 3.0.4** y la matriz de coherencia numérica del corpus RAG de **Wellmart Care Stores**.

## Estructura

- `hechos-wellmart.md`: fuente única de verdad con todos los hechos comerciales y operativos numerados (`H-001` a `H-061`), la fecha única de referencia del corpus (`2026-12-10`) y el glosario de valores internos de `01-esquema.sql` al lenguaje del cliente.
- `fichas-producto.md`: fichas ampliadas de los 4 productos citados en `faq-producto.pdf` (`WM-CC-2401`, `WM-CC-2403`, `WM-FR-3101` y `WM-HG-4201`), alineadas con `02-datos-sinteticos.sql`.
- `fuentes/policies/*.txt`: 55 archivos fuente editables de políticas (52 activas del catálogo + 3 políticas de prueba: `pol-devo-011.txt` en `superseded`, `pol-prom-006.txt` en `expired` y `pol-envi-006.txt` en `under_review`).
- `fuentes/faqs/*.txt`: 5 archivos fuente editables de preguntas frecuentes (`faq-producto.txt`, `faq-proceso-de-compra.txt`, `faq-devoluciones.txt`, `faq-descuentos.txt` y `faq-programa-de-fidelidad.txt`).
- `fuentes-en/faqs/*.txt`: los mismos 5 archivos homólogos con las **87 FAQs** en inglés (`Idioma: en`), en paridad 1:1 con `fuentes/faqs/`.
- `fuentes-en/policies/*.txt`: los mismos 55 archivos homólogos con **227 secciones** en inglés, en paridad 1:1 con `fuentes/policies/`. Conservan IDs (`FAQ-*`, `POL-*`), anclas `#1..#N`, plazos, cifras, países y estados editoriales. Las etiquetas de campo del parser (`ID`, `Categoría`, `Fuente`, `Sección N.`) permanecen en español.
- `verificar_paridad_en.py`: comprueba conteos, identidad estructural, cifras, monedas, UTF-8 sin BOM con LF y ausencia de español residual en el contenido traducible.
- `tools/PdfBoxHelper.java`: herramienta Java que utiliza Apache PDFBox 3.0.4 para renderizar PDF de una sola columna con tipografía Unicode libre incrustada (**Liberation Sans**, **Noto Sans** o **DejaVu Sans**), sin ligaduras tipográficas, sin división silábica, sin rutas ni usuarios locales en metadatos, y para extraer el texto exacto con `PDFTextStripper`.
- `generar_pdfs.py`: script que compila `PdfBoxHelper.java` y regenera de forma determinista todos los PDF en `src/main/resources/policies/` y `src/main/resources/faqs/`.
- `verificar_corpus.py`: script que extrae el texto y los metadatos directamente de cada PDF generado con Apache PDFBox (sin leer `fuentes/`) y ejecuta todas las validaciones estructurales, referenciales y de contenido.
- `matriz-coherencia.md`: trazabilidad de cada hecho numérico hacia las secciones de política y FAQs donde aparece.
- `carga/`: scripts de lectura de los TXT de `fuentes/` y `fuentes-en/`, vectorización local con `voyage-4-nano`, carga transaccional bilingüe en MongoDB (`cargar_base_conocimiento.py`) y verificación integral sobre la base `wellmart` (`verificar_mongodb.py`).
- `.gitignore`: excluye los directorios locales de herramientas y archivos intermedios con vectores (`.tools/`, `.carga/`).

## Requisitos

- **Java 25** (`java` y `javac` disponibles en `PATH`).
- **Python 3.13** (`python` disponible en `PATH`; solo utiliza la biblioteca estándar).
- Una tipografía TrueType Unicode de licencia libre instalada en el sistema (`LiberationSans-Regular.ttf`, `NotoSans-Regular.ttf` o `DejaVuSans.ttf`).
- En la primera ejecución, si `knowledge-base/.tools/pdfbox-app.jar` no existe, los scripts descargan automáticamente `pdfbox-app-3.0.4.jar` desde Maven Central dentro de `knowledge-base/.tools/`.

## Cómo regenerar los PDF

Desde la raíz del proyecto:

```powershell
python knowledge-base\generar_pdfs.py
```

El generador elimina los PDF huérfanos en `src/main/resources/policies/` y `src/main/resources/faqs/` (conservando `.gitkeep`) y produce salidas binarias deterministas a partir de `knowledge-base/fuentes/`.

## Cómo ejecutar la verificación del corpus

Desde la raíz del proyecto:

```powershell
python knowledge-base\verificar_corpus.py
```

Opciones adicionales útiles:

```powershell
# Imprimir en consola el texto íntegro devuelto por Apache PDFBox para uno o más PDF:
python knowledge-base\verificar_corpus.py --print-extracted src\main\resources\policies\pol-devo-001.pdf

# Evaluar el corpus contra una fecha de referencia distinta sin editar código:
python knowledge-base\verificar_corpus.py --reference-date 2026-12-10
```

El script termina con código de salida `0` únicamente cuando los **55 PDF de políticas** y los **5 PDF de FAQs** superan todos los controles de conteo, nombres de archivo, orden y presencia de etiquetas, tipos y niveles de autoridad, vigencias, conteo de palabras por sección (60 a 150), integridad de citas hacia políticas `active` y hacia `02-datos-sinteticos.sql`, tipografía libre incrustada, ausencia de ligaduras o división silábica, dominios bajo `wellmart.example`, ausencia de marcas reales prohibidas (con excepción de PayPal) y conteo exacto de estados documentales de prueba.

## Paridad del corpus en inglés

Desde la raíz del proyecto:

```powershell
python knowledge-base\verificar_paridad_en.py
```

El script exige 87 FAQs y 55 políticas / 227 secciones en cada idioma, con los mismos nombres de archivo. Termina con código `0` solo si la paridad es completa.

## Carga y verificación en MongoDB (`wellmart`)

En el modo local, los scripts de `knowledge-base/carga/` leen los TXT de `knowledge-base/fuentes/` y `knowledge-base/fuentes-en/`, calculan vectores de 1024 dimensiones (`double`, norma unitaria) mediante el contenedor local `embeddings` (`voyage-4-nano` en `http://127.0.0.1:8082/v1/embeddings`), aseguran los validadores e índices con `data-models/mongodb-model/01-colecciones-e-indices.js` y sincronizan de forma atómica y repetible las colecciones `faq` (174 documentos) y `policy` (454 secciones) en la base `wellmart` sin leer un archivo de entorno. Cada idioma aporta 87 FAQs y 227 secciones. Los `_id` en español se conservan; los documentos en inglés usan el sufijo `@en`. Toda consulta filtra `metadata.locale`.

> **La sincronización local reemplaza datos.** `WELLMART_DB` elige la base y toma `wellmart` de forma predeterminada. [El cargador](carga/cargar_mongodb.js) sustituye documentos por
> identificador y elimina de `faq` y `policy` los que faltan en el corpus. La transacción
> cubre los documentos. La preparación de índices y validadores ocurre antes. Confirma el
> servidor y conserva una copia recuperable si hay cambios que deban sobrevivir.

Para cargar el entorno local desde PowerShell en la raíz del proyecto, comprueba primero
que la terminal usa el destino y el proveedor locales.

```powershell
if ($env:CARGA_MONGODB_URI -or ($env:CARGA_EMBEDDINGS -and $env:CARGA_EMBEDDINGS -ne 'local')) {
    throw 'Revisa el destino y el proveedor de vectores antes de cargar.'
}
docker compose up -d --wait mongod mongot embeddings
if ($LASTEXITCODE -ne 0) { throw 'Los servicios locales no están listos.' }
python knowledge-base\carga\cargar_base_conocimiento.py
```

El cargador ejecuta en orden `preparar_documentos.py`, `data-models/mongodb-model/01-colecciones-e-indices.js` y `cargar_mongodb.js`. La validación previa exige 174 FAQs y 454 secciones.

Para comprobar el contenido sin volver a escribir las colecciones, usa `--skip-repeat`.
Se verifican los conteos por idioma, las normas vectoriales, los tipos BSON, las relaciones, la
fidelidad frente a los TXT, la vigencia, los índices, el filtro `metadata.locale` y las tres modalidades de búsqueda.
Esta operación también calcula vectores para las consultas de prueba.

```powershell
python knowledge-base\carga\verificar_mongodb.py --skip-repeat
```

Para comprobar además la repetibilidad en un destino preparado para sobrescritura, omite
`--skip-repeat`. El [verificador](carga/verificar_mongodb.py) ejecutará de nuevo la carga
completa, incluidas las eliminaciones, y comparará los resultados.

### Preparar el corpus para Atlas sin subir datos

El [registro de RF-64](../migration/OLA-8-AVANCE.es.md) documenta el traslado a Atlas. La carga inicial en Atlas ya se ejecutó. Evita repetirla sobre `wellmart`.
Para comprobar la extracción en un proceso independiente, desde la raíz del repositorio:

```powershell
python -B -c "import os, runpy, sys; os.environ['CARGA_EMBEDDINGS']='atlas_autoembed'; sys.path.insert(0, 'knowledge-base/carga'); runpy.run_module('preparar_documentos', run_name='__main__')"
```

La preparación regenera los archivos intermedios de `knowledge-base/.carga/` sin vectores manuales. El resultado esperado es de 174 preguntas frecuentes y 454 secciones. Este paso no crea índices ni ejecuta consultas. Los índices de `content` en Atlas generan los embeddings con `voyage-4`.

En modo `atlas_autoembed`, la carga inicial solo admite `faq` y `policy` vacías en `wellmart`. La verificación de esa base exige `--skip-repeat`. Reserva la repetición y los cambios de prueba para `wellmart_prueba` con permisos limitados a esa base.

### Cargar el corpus en otro servidor de MongoDB

Los perfiles de Spring y las variables de la aplicación no seleccionan el servidor de los scripts Python. Los pasos siguientes se limitan a un destino de laboratorio autorizado. Para Atlas, el ejemplo exige `atlas_autoembed` y una base desechable exclusiva, aunque sea el mismo clúster.

Para otro servidor, configura las variables en el entorno del proceso mediante un gestor
de secretos. Evita escribir la URI con credenciales en el historial de comandos.

| Variable | Para qué |
|---|---|
| `CARGA_MONGODB_URI` | URI del destino, obligatoria para Atlas. Usa una identidad autorizada para las colecciones e índices en la base prevista. El modo local sin URI usa el contenedor `mongod`. |
| `CARGA_EMBEDDINGS` | `local` de forma predeterminada, `atlas_autoembed` para los índices administrados de Atlas. El modo experimental `voyage` llama a un servicio externo y no se usa en RF-64. |
| `WELLMART_DB` | `wellmart` de forma predeterminada. Usa `wellmart_prueba` exclusivamente para pruebas desechables. |
| `CARGA_EMBEDDINGS_URL` | Solo si el servicio local no está en el puerto 8082: `http://127.0.0.1:<puerto>/v1/embeddings` |

```powershell
if (-not $env:CARGA_MONGODB_URI) { throw 'Falta la URI de destino.' }
if ($env:WELLMART_DB -ne 'wellmart_prueba') { throw 'Reserva wellmart_prueba para este ensayo.' }
if ($env:CARGA_MONGODB_URI -match 'mongodb\.net' -and $env:CARGA_EMBEDDINGS -ne 'atlas_autoembed') {
    throw 'Comprueba el modo de carga de Atlas.'
}
python knowledge-base\carga\cargar_base_conocimiento.py
if ($LASTEXITCODE -ne 0) { throw 'Falló la carga.' }
python knowledge-base\carga\verificar_mongodb.py --skip-repeat
```

Con `CARGA_MONGODB_URI`, `mongosh` se ejecuta en un contenedor desechable. El proveedor `local` requiere el servicio `embeddings` para cargar y consultar. Con `atlas_autoembed` la consulta de conocimiento envía texto al índice de Atlas. La dimensión por sí sola no garantiza compatibilidad entre modelos. Consulta el [modelo documental](../data-models/mongodb-model/MODELO-DATOS-MONGODB.es.md) y las [comprobaciones posteriores al traslado](../migration/8H-VERIFICACION.es.md).

### Reindexación bilingüe (local y Atlas)

Ejecuta estos pasos desde la raíz, con respaldo recuperable, destino comprobado y escritores pausados. El cargador ejecuta en orden `preparar_documentos.py`, `data-models/mongodb-model/01-colecciones-e-indices.js` y `cargar_mongodb.js`. La validación previa exige 174 FAQs y 454 secciones. El script 01 instala `faq_id_idioma` y `policy_seccion_idioma`, aplica `collMod` y actualiza `faq_search_index` y `policy_search_index` (`lucene.spanish` por defecto y `multi.en` con `lucene.english`). Solo retira los índices de texto anteriores tras comprobar los nuevos.

En los dos entornos exige `READY` y `queryable` para `faq_search_index`, `policy_search_index`, `faq_vector_index` y `policy_vector_index`. El verificador debe terminar en 0 con 87 FAQs y 55 políticas (227 secciones) por idioma, filtros `metadata.locale` en texto y vector, y sin mezcla de idiomas en las ramas híbridas.

**Local con mongot.** El destino debe dedicar `faq` y `policy` al corpus oficial. El cargador reconcilia por ID e idioma y elimina los documentos ES/EN fuera del corpus.

```powershell
if ($env:CARGA_MONGODB_URI) { throw 'Usar una sesión local sin URI remota' }
$env:CARGA_EMBEDDINGS = 'local'
$env:CARGA_EMBEDDINGS_URL = 'http://127.0.0.1:8082/v1/embeddings'
$env:WELLMART_VECTOR_MODE = 'local'
$env:WELLMART_DB = 'wellmart'
python knowledge-base\carga\cargar_base_conocimiento.py
if ($LASTEXITCODE) { throw 'Carga interrumpida. Revisar destino e índices antes de reintentar.' }
python knowledge-base\carga\verificar_mongodb.py
if ($LASTEXITCODE) { throw 'Falló la verificación bilingüe' }
```

El verificador sin opciones repite la carga una vez. Exige `[j] Repetibilidad de los 628 documentos: OK`.

**Atlas vacío.** Solo con autorización de clúster. Inyecta `CARGA_MONGODB_URI` SRV con TLS, sin base en la ruta. Ensaya primero en `wellmart_prueba`. La carga inicial sobre `wellmart` solo admite `faq` y `policy` vacías.

```powershell
if (!$env:CARGA_MONGODB_URI) { throw 'Falta conexión autorizada' }
$env:CARGA_EMBEDDINGS = 'atlas_autoembed'
$env:WELLMART_VECTOR_MODE = 'atlas_autoembed'
$env:WELLMART_AUTOEMBED_MODEL = 'voyage-4'
$env:WELLMART_DB = 'wellmart'
python knowledge-base\carga\cargar_base_conocimiento.py
if ($LASTEXITCODE) { throw 'Carga interrumpida. Revisar destino e índices antes de reintentar.' }
python knowledge-base\carga\verificar_mongodb.py --skip-repeat
if ($LASTEXITCODE) { throw 'Falló la verificación bilingüe' }
```

**Atlas con `wellmart` ya poblada.** No lances la carga inicial. La repetición de [j] está prohibida aquí. Si los 628 documentos ya están completos y los índices son actuales, basta `python knowledge-base\carga\verificar_mongodb.py --skip-repeat`. Si la base conserva solo los 314 documentos en español, la ampliación es aditiva: inserta únicamente las 87 FAQs y 227 secciones en inglés (`@en`), sin vaciar colecciones ni quitar validadores. Requiere ensayo previo, copia recuperable, pausa de escrituras y autorización del operador. Si faltan documentos ES, hay IDs ajenos o la carga EN está incompleta, detente para conciliación editorial.

En un laboratorio independiente puedes detener estos servicios al terminar. En el perfil `atlas` la aplicación no usa el servicio local de vectores.

```powershell
docker compose stop mongod mongot embeddings
```
