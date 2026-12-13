/* Test Node sin dependencias de la logica pura de la webapp. Ejecutar: node webapp/tests/fuentes.test.js */
"use strict";
const assert = require("assert");
const F = require("../js/fuentes.js");

// Registro: integridad minima (espejo de mcp/fuentes_bogota.json)
assert.ok(F.FUENTES.length >= 1, "registro vacio");
for (const s of F.FUENTES) {
  assert.ok(s.id && s.title && s.entity, "fuente incompleta: " + s.id);
  assert.ok(s.url.startsWith("https://") && s.url.includes(".gov.co"), "url no oficial: " + s.id);
  assert.strictEqual(s.verifiedDate, "2026-12-12");
  assert.ok(Array.isArray(s.checklist) && s.checklist.length > 0, "checklist vacio: " + s.id);
  assert.ok(s.nextStep, "nextStep vacio: " + s.id);
}

// Busqueda: la consulta demo encuentra SISBEN SDP
const hits = F.buscarFuentes(F.DEMO_QUERY);
assert.ok(hits.length > 0, "demo sin hits");
assert.ok(hits.some((h) => h.id === "sisben-sdp-metodologia-4"), "demo debe incluir sisben-sdp-metodologia-4");
assert.strictEqual(F.obtenerFuente(hits[0].id).id, hits[0].id);
assert.strictEqual(F.obtenerFuente("no-existe"), null);

// Respuesta organizada: cita las fuentes usadas y valida VERIFICADO
const used = hits.slice(0, 2);
const answer = F.construirRespuestaOrganizada(F.DEMO_QUERY, used);
const vOk = F.validarCitas(answer, used.map((s) => s.id));
assert.strictEqual(vOk.verificado, true, vOk.motivo);
assert.ok(answer.includes("Documento de identidad"), "checklist esperado en la respuesta");

// Validador: afirmacion sin cita -> NO VERIFICADO (numero/datos inventados)
const vBad = F.validarCitas("La cita es el 3 de mayo en Chapinero con cedula y recibo.", used.map((s) => s.id));
assert.strictEqual(vBad.verificado, false);
assert.ok(vBad.motivo.includes("NO VERIFICADO"));

// Validador: cita fuera de lo usado -> NO VERIFICADO
const vUnused = F.validarCitas("Texto " + F.citaPara("sisben-sol-sdp-registro"), ["sisben-sdp-metodologia-4"]);
assert.strictEqual(vUnused.verificado, false);

console.log("fuentes.test.js OK —", F.FUENTES.length, "fuentes, demo hits:", hits.map((h) => h.id).join(", "));
