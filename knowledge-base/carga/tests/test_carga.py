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
        self.enterContext(patch.object(preparar, "extract_all_corpus_from_pdfs", return_value=(
            [{"_id": "F", "content": "FAQ"}], [{"_id": "P", "content": "Política"}], {"F": 1}, {"P": 1}
        )))

    def test_carga_atlas_sin_vectores_y_con_destino_explicito(self):
        os.environ.update(ATLAS, WELLMART_DB="wellmart_prueba")
        preparar.extract_all_corpus_from_pdfs.return_value = (
            [{"_id": str(i), "content": "FAQ"} for i in range(87)],
            [{"_id": str(i), "content": "Política"} for i in range(227)],
            dict.fromkeys(range(5)), dict.fromkeys(range(55)),
        )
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
        with patch.object(carga, "ejecutar_mongosh") as ejecutar:
            with self.assertRaisesRegex(RuntimeError, "60 PDF"):
                carga.ejecutar_carga_completa(False)
            ejecutar.assert_called_once()
            self.assertEqual(ejecutar.call_args.args[1], carga.SCRIPT_INDICES.name)

    def test_documentos_manuales(self):
        for modo, funcion in [("local", "embed_texts"), ("voyage", "embed_texts_voyage")]:
            os.environ["CARGA_EMBEDDINGS"] = modo
            with patch.object(preparar, funcion, return_value=([[1], [2]], 1.0)) as simulado:
                self.assertEqual(preparar.preparar_documentos()["total_documents_embedded"], 2)
                simulado.assert_called_once()
            for archivo, campo, valor in [("faqs", "faq", 1), ("policies", "policy", 2)]:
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
        with patch.object(sys, "argv", ["verificar"]), patch.object(verificar, "extract_all_corpus_from_pdfs") as pdf:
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
                "fields": [{"type": "autoEmbed", "modality": "text", "path": "content", "model": "voyage-4"}],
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
