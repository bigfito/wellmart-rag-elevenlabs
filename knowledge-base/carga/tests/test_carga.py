"""Pruebas sin red ni Docker. Ejecutar unittest discover -s knowledge-base/carga/tests."""

import io
import json
import os
import subprocess
import sys
import tempfile
import unittest
from contextlib import redirect_stderr, redirect_stdout
from pathlib import Path
from unittest.mock import patch

CARGA = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(CARGA))

import cargar_base_conocimiento as carga
import mongosh_runner as runner
import preparar_documentos as preparar
import verificar_mongodb as verificar


ATLAS = {"CARGA_EMBEDDINGS": "atlas_autoembed", "CARGA_MONGODB_URI": "mongodb+srv://simulado.mongodb.net/"}


class PruebasCarga(unittest.TestCase):
    def setUp(self):
        entorno = {k: v for k, v in os.environ.items() if not k.startswith(("WELLMART_", "CARGA_"))}
        self.enterContext(patch.dict(os.environ, entorno, clear=True))
        self.enterContext(patch("urllib.request.urlopen", side_effect=AssertionError("Acceso HTTP")))
        self.carpeta = Path(self.enterContext(tempfile.TemporaryDirectory()))
        self.enterContext(patch.object(preparar, "INTERMEDIATE_DIR", self.carpeta))
        self.enterContext(patch.object(carga, "INTERMEDIATE_DIR", self.carpeta))

    def test_carga_atlas_sin_vectores_y_con_destino_explicito(self):
        os.environ.update(ATLAS, WELLMART_DB="wellmart_prueba")
        with patch.object(runner, "_run", return_value="OK") as run:
            resultado = carga.ejecutar_carga_completa(verbose=False)
        self.assertEqual(run.call_count, 2)
        for invocacion, script in zip(run.call_args_list, [carga.SCRIPT_INDICES, carga.SCRIPT_CARGA_JS], strict=True):
            cmd = invocacion.args[0]
            self.assertIn("WELLMART_DB=wellmart_prueba", cmd)
            self.assertIn("WELLMART_VECTOR_MODE=atlas_autoembed", cmd)
            self.assertIn("CARGA_MONGODB_URI", cmd)
            self.assertIn("--nodb", cmd)
            self.assertNotIn(ATLAS["CARGA_MONGODB_URI"], str(cmd))
            self.assertIn(f'load("./{script.name}")', cmd[-1])
        for archivo in ("faqs.json", "policies.json"):
            self.assertNotIn("_embedding", (self.carpeta / archivo).read_text(encoding="utf-8"))
        for k in ("total_documents_embedded", "embedding_batches", "vector_seconds"):
            self.assertEqual(resultado["metrics"][k], 0)

    def test_no_escribe_corpus_incompleto(self):
        os.environ.update(ATLAS)
        with patch.object(carga, "ejecutar_mongosh") as ejecutar, \
                patch.object(preparar, "extraer_fuentes", return_value=([], [], {}, {})):
            with self.assertRaisesRegex(RuntimeError, "incompleto"):
                carga.ejecutar_carga_completa(False)
            ejecutar.assert_not_called()

    def test_paridad_y_relaciones_del_corpus_real(self):
        faqs, secciones, conteos = preparar.corpus_bilingue()
        self.assertEqual((len(faqs), len(secciones)), (174, 454))
        for idioma in ("es", "en"):
            self.assertEqual(conteos[idioma], {"faq": 87, "policy": 227, "politicas": 55})
            def indexar(documentos):
                return verificar.por_id_publico([d for d in documentos if d["metadata"]["locale"] == idioma], idioma)
            f, p = indexar(faqs), indexar(secciones)
            self.assertEqual((len(f), len(p)), (87, 227))
            self.assertEqual(sum(d["metadata"]["status"] == "activo" for d in f.values()), 85)
            self.assertEqual(sum(d["metadata"]["status"] == "active" for d in p.values()), 215)
            for identificador, doc in p.items():
                self.assertNotIn("@", identificador)
                for ref in doc["metadata"].get("related_faq_ids", []):
                    self.assertIn(ref, f)
            entrada, _ = verificar.preparar_sondas(f, list(p.values()), True, idioma)
            self.assertEqual(entrada["locale"], idioma)
            if idioma == "es":
                es = f, p, entrada
            else:
                for originales, traducciones in zip(es[:2], [f, p], strict=True):
                    self.assertEqual(originales.keys(), traducciones.keys())
                    for clave, doc in traducciones.items():
                        self.assertEqual(doc["_id"], clave + "@en")
                        self.assertEqual(originales[clave]["_id"], clave)
                self.assertNotEqual(entrada["preguntas"][0]["pregunta"], es[2]["preguntas"][0]["pregunta"])
                self.assertNotEqual(f["FAQ-DEVO-001"]["content"], es[0]["FAQ-DEVO-001"]["content"])
                with self.assertRaises(ValueError):
                    verificar.por_id_publico(faqs, idioma)

    def test_todos_los_documentos_respetan_los_campos_cerrados_del_modelo(self):
        # Obtener los esquemas del propio 01 en una base vacía en memoria.
        programa = """
            const vm = require("node:vm"), esquemas = {}, indices = {faq: [], policy: []};
            const base = {
              getCollectionInfos: () => [], getCollectionNames: () => Object.keys(esquemas),
              createCollection: (nombre, opciones) => { esquemas[nombre] = opciones.validator.$jsonSchema; },
              getCollection: nombre => ({
                createIndex() {},
                createSearchIndex: (name, type, latestDefinition) =>
                  indices[nombre].push({ name, type, latestDefinition, status: "READY", queryable: true }),
                getSearchIndexes: () => indices[nombre],
              }),
            };
            const env = { WELLMART_DB: "wellmart_prueba", WELLMART_VECTOR_MODE: process.argv[1] };
            vm.runInNewContext(require("node:fs").readFileSync(0, "utf8"), {
              process: { env }, db: { getSiblingDB: () => base }, print() {},
            });
            console.log(JSON.stringify(esquemas));
        """
        faqs, secciones, _ = preparar.corpus_bilingue()
        for modo in ("atlas_autoembed", "local"):
            salida = subprocess.run(["node", "-e", programa, modo], encoding="utf-8", check=True,
                                    input=carga.SCRIPT_INDICES.read_text(encoding="utf-8"), stdout=subprocess.PIPE)
            esquemas = json.loads(salida.stdout)
            for nombre, docs in (("faq", faqs), ("policy", secciones)):
                raiz = esquemas[nombre]
                meta = raiz["properties"]["metadata"]
                self.assertFalse(raiz["additionalProperties"])
                self.assertFalse(meta["additionalProperties"])
                self.assertEqual(meta["properties"]["locale"]["enum"], ["es", "en"])
                for doc in docs:
                    claves = set(doc)
                    if modo == "local":
                        claves.add(nombre + "_embedding")
                    self.assertLessEqual(set(raiz["required"]), claves)
                    self.assertLessEqual(claves, raiz["properties"].keys())
                    self.assertRegex(doc["_id"], raiz["properties"]["_id"]["pattern"])
                    self.assertLessEqual(set(meta["required"]), doc["metadata"].keys())
                    for clave, valor in doc["metadata"].items():
                        campo = meta["properties"][clave]
                        if "enum" in campo:
                            self.assertIn(valor, campo["enum"])
                        if "pattern" in campo:
                            self.assertRegex(valor, campo["pattern"])

    def test_documentos_manuales(self):
        for modo, funcion in [("local", "embed_texts"), ("voyage", "embed_texts_voyage")]:
            os.environ["CARGA_EMBEDDINGS"] = modo
            with patch.object(preparar, funcion, return_value=([[i] for i in range(1, 629)], 1.0)) as simulado:
                self.assertEqual(preparar.preparar_documentos()["total_documents_embedded"], 628)
                simulado.assert_called_once()
            for archivo, campo, valor in [("faqs", "faq", 1), ("policies", "policy", 175)]:
                contenido = (self.carpeta / f"{archivo}.json").read_text(encoding="utf-8")
                self.assertEqual(json.loads(contenido)[0][campo + "_embedding"], [valor])

    def test_sondas_locales_y_atlas(self):
        faqs = {fid: {"content": "revisio\u0301n"} for fid in verificar.NO_VIGENTES_FAQS_ESPERADAS}
        pol = [{"_id": "P", "metadata": {"policy_id": "POL-DEVO-011"}, "content": "antes"}]
        with patch.object(verificar, "embed_queries", return_value=([[1]] * 13, 1.0)) as simulado:
            entrada, tiempo = verificar.preparar_sondas(faqs, pol, True)
            simulado.assert_not_called()
            self.assertEqual(tiempo, 0)
            self.assertEqual(len(entrada["preguntas"]), 10)
            self.assertEqual(entrada["sondas_no_vigentes"][0]["consulta"], "revisión")
            self.assertNotIn("vector", json.dumps(entrada))
            entrada, tiempo = verificar.preparar_sondas(faqs, pol, False)
            self.assertEqual(tiempo, 1)
            self.assertEqual(entrada["preguntas"][9]["vector"], [1])
            self.assertEqual(entrada["sondas_no_vigentes"][2]["vector"], [1])

    def test_destino_invalido_se_rechaza_antes_de_inicializar(self):
        for cambio in (
            {"CARGA_MONGODB_URI": ""},
            {"CARGA_MONGODB_URI": "mongodb+srv://simulado.mongodb.net.ejemplo.org/"},
            {"CARGA_MONGODB_URI": ATLAS["CARGA_MONGODB_URI"] + "wellmart", "WELLMART_DB": "wellmart_prueba"},
            {"CARGA_MONGODB_URI": "mongodb+srv://wellmart_pruebas@simulado.mongodb.net/"},
            {"WELLMART_DB": ""}, {"WELLMART_DB": "otra"}, {"WELLMART_VECTOR_MODE": "local"},
            {"WELLMART_AUTOEMBED_MODEL": "otro"}, {"CARGA_EMBEDDINGS": "local"}, {"CARGA_EMBEDDINGS": "invalido"},
        ):
            with patch.dict(os.environ, ATLAS | cambio), patch.object(carga, "ejecutar_mongosh") as ejecutar:
                with self.assertRaises(ValueError):
                    carga.ejecutar_carga_completa(False)
                ejecutar.assert_not_called()

    def test_atlas_rechaza_cada_opcion_insegura_sin_mostrar_la_uri(self):
        os.environ.update(ATLAS)
        for opciones in (
            "directConnection=true", "DIRECTconnection=false&directConnection=TRUE",
            "tls=false&TLS=true", "ssl=true&tLs=FaLsE", "TLS=true;SSl=false", "ssl=0",
            "tlsInsecure=true", "tlsAllowInvalidCertificates=true", "sslAllowInvalidHostnames=true",
            "tlsAllowInvalidHostnames=true", "sslInvalidHostNameAllowed=true", "sslValidate=false",
            "tlsDisableCertificateRevocationCheck=true", "TLSdisableOCSPEndpointCheck=TRUE",
            "%74ls=%66alse", "ssl_cert_reqs=CERT_NONE", "tls=", "tlsInsecure=1",
        ):
            with self.subTest(opciones=opciones), patch.object(carga, "ejecutar_mongosh") as ejecutar:
                os.environ["CARGA_MONGODB_URI"] = ATLAS["CARGA_MONGODB_URI"] + "?appName=privado&" + opciones
                with self.assertRaises(ValueError) as error:
                    carga.ejecutar_carga_completa(False)
                self.assertNotIn("privado", str(error.exception))
                self.assertNotIn("mongodb.net", str(error.exception))
                ejecutar.assert_not_called()

    def test_opciones_seguras_y_modo_local(self):
        with patch.dict(os.environ, ATLAS):
            os.environ["CARGA_MONGODB_URI"] += (
                "?tls=TRUE&ssl=true&directConnection=false&tlsInsecure=FALSE&retryWrites=true&w=majority"
            )
            self.assertEqual(runner.validar_destino(), "wellmart")
        os.environ["CARGA_MONGODB_URI"] = "mongodb://127.0.0.1:27017/?directConnection=true&tls=false"
        self.assertEqual(runner.validar_destino(), "wellmart")

    def test_repeticion_rechazada_antes_de_extraer(self):
        os.environ.update(ATLAS)
        with patch.object(sys, "argv", ["verificar"]), patch.object(verificar, "extraer_fuentes") as pdf:
            with redirect_stderr(io.StringIO()) as mensaje, self.assertRaises(SystemExit):
                verificar.main()
            self.assertIn("--skip-repeat", mensaje.getvalue())
            pdf.assert_not_called()

    def test_salida_del_proceso_no_expone_credenciales(self):
        os.environ.update(ATLAS)
        uri = ATLAS["CARGA_MONGODB_URI"].replace("simulado", "ejemplo:simul%40do@simulado")
        os.environ["CARGA_MONGODB_URI"] = uri
        for codigo in (0, 1):
            texto = f"{uri} simul@do simul%40do"
            with patch.object(subprocess, "run", return_value=subprocess.CompletedProcess([], codigo, texto, texto)):
                if codigo:
                    with self.assertRaises(RuntimeError) as error:
                        runner._run([], "prueba")
                    salida = str(error.exception)
                else:
                    salida = runner._run([], "prueba")
                self.assertNotIn("simul", salida)

    def test_indice_o_vectores_obsoletos(self):
        estado = {"vectores": {}, "indices": []}
        for col in ("faq", "policy"):
            estado["vectores"][col] = {"vectores_manuales": 0}
            estado["indices"].append({
                "name": col + "_vector_index", "type": "vectorSearch", "collection": col,
                "status": "READY", "queryable": True,
                "fields": [{"type": "autoEmbed", "modality": "text", "path": "content", "model": "voyage-4"},
                           {"type": "filter", "path": "metadata.locale"}],
            })
        with redirect_stdout(io.StringIO()):
            self.assertFalse(verificar.auditar_vectores(estado, True))
            indice = estado["indices"][0]
            for clave, valor in (("status", "STALE"), ("queryable", False), ("fields", [])):
                with patch.dict(indice, {clave: valor}):
                    self.assertTrue(verificar.auditar_vectores(estado, True))
            with patch.dict(indice["fields"][0], {"model": "otro"}):
                self.assertTrue(verificar.auditar_vectores(estado, True))
            estado["vectores"]["policy"]["vectores_manuales"] = 1
            self.assertTrue(verificar.auditar_vectores(estado, True))

    def test_guardas_mongosh_antes_de_01(self):
        programa = runner._argumentos_mongosh(carga.SCRIPT_INDICES.name, "wellmart", "atlas_autoembed", True)[-1]
        prueba = """
            const vm = require("node:vm"), assert = require("node:assert/strict");
            const script = require("node:fs").readFileSync(0, "utf8");
            const env = { CARGA_MONGODB_URI: "simulada", WELLMART_VECTOR_MODE: "atlas_autoembed", WELLMART_DB: "wellmart" };
            let conectado = false, ejecutado = false;
            const contexto = {
              process: { env: {} }, quit: codigo => { throw Error("salir " + codigo); },
              connect: () => {
                conectado = true;
                return {getSiblingDB: () => ({faq:{findOne:()=>null},policy:{findOne:()=>({_id:1})}})};
              },
              load: () => { ejecutado = true; }
            };
            for (const configuracion of [{}, {...env,WELLMART_DB:"wellmart_prueba"}]) {
              contexto.process.env = configuracion;
              assert.throws(() => vm.runInNewContext(script, contexto), /salir 11/);
              assert.equal(conectado, false);
            }
            contexto.process.env = env;
            assert.throws(() => vm.runInNewContext(script, contexto), /salir 12/);
            assert.equal(ejecutado, false);
        """
        subprocess.run(["node", "-e", prueba], text=True, input=programa, check=True)
