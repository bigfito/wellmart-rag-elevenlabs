import assert from "node:assert/strict";
import test from "node:test";

import { revisarGrupo } from "./ejecutar-python.mjs";

test("un grupo vacío y una ejecución vacía fallan", () => {
  const vacio = revisarGrupo({ grupo: "corpus", archivos: [], salida: "Ran 0 tests\n", codigo: 5 });
  assert.match(vacio.problemas.join("\n"), /vacío|ausente/);
  const sinCorrer = revisarGrupo({
    grupo: "migracion",
    archivos: ["migration/tests/test_uno.py"],
    salida: "",
    codigo: 1,
  });
  assert.equal(sinCorrer.ok, false);
});

test("test_uno no queda cubierto por test_uno_dos ni por un skip", () => {
  const parcial = revisarGrupo({
    grupo: "corpus",
    archivos: ["knowledge-base/carga/tests/test_uno.py"],
    salida: "test_ok (test_uno_dos.C.test_ok) ... ok\nRan 1 test\nOK\n",
    codigo: 0,
  });
  assert.match(parcial.problemas.join("\n"), /test_uno\.py/);
  const salto = revisarGrupo({
    grupo: "corpus",
    archivos: ["knowledge-base/carga/tests/test_uno.py"],
    salida: "test_ok (test_uno.C.test_ok) ... skipped 'razon'\nRan 1 test\nOK (skipped=1)\n",
    codigo: 0,
  });
  assert.match(salto.problemas.join("\n"), /omitidas/);
});

test("el éxito parcial con una omisión falla y el código se propaga", () => {
  const resultado = revisarGrupo({
    grupo: "corpus",
    archivos: ["knowledge-base/carga/tests/test_carga.py", "knowledge-base/carga/tests/test_extra.py"],
    salida: "test_ok (test_carga.Pruebas.test_ok) ... ok\nRan 1 test\nOK\n",
    codigo: 0,
  });
  assert.match(resultado.problemas.join("\n"), /omisión obligatoria .*test_extra\.py/);
});

test("un fallo del grupo no queda oculto por las pruebas que sí corrieron", () => {
  const resultado = revisarGrupo({
    grupo: "migracion",
    archivos: ["migration/tests/test_uno.py"],
    salida: "test_no (test_uno.C.test_no) ... FAIL\nRan 1 test\nFAILED\n",
    codigo: 1,
  });
  assert.match(resultado.problemas.join("\n"), /código 1/);
});
