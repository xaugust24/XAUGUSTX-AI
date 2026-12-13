/* Registro de fuentes de Bogota (espejo de mcp/fuentes_bogota.json, verificado 2026-12-12)
   + busqueda y validacion puras. Sin dependencias: funciona en navegador y en Node (tests). */
(function (global) {
  "use strict";

  var FUENTES = [
    {
      id: "sisben-sdp-metodologia-4",
      title: "Sisben Metodologia IV",
      entity: "Secretaria Distrital de Planeacion (SDP), Alcaldia de Bogota",
      url: "https://www.sdp.gov.co/gestion-estudios-estrategicos/sisben/metodologia-4",
      publishedDate: "sin fecha visible en la pagina",
      verifiedDate: "2026-12-12",
      summary: "La SDP coordina en Bogota los operativos de encuesta Sisbén IV, conforma y actualiza la base y la remite al DNP. La solicitud de primera vez puede registrarse en linea o en la Red CADE; estar registrado exige la visita donde se aplica la encuesta.",
      checklist: [
        "Documento de identidad vigente de todos los integrantes del hogar (en presencial: fisico del jefe de hogar y copias legibles de los demas).",
        "Copia de un recibo de servicio publico de luz o agua para validar la direccion de la vivienda.",
        "Datos de contacto: correo electronico y telefonos.",
        "Solicitud virtual de primera vez en sisbensol.sdp.gov.co, o presencial en un punto de la Red CADE.",
        "La unica manera de estar registrado es la visita en la que se aplica la encuesta."
      ],
      nextStep: "Registrar la solicitud (virtual en sisbensol.sdp.gov.co o presencial en Red CADE) y esperar la visita donde se aplica la encuesta.",
      keywords: ["sisben", "encuesta", "planeacion", "sdp", "cade", "hogar", "clasificacion", "subsidio"]
    },
    {
      id: "sisben-bogota-2025-salud",
      title: "Solicita tu encuesta Sisbén IV y asegura tu afiliacion al sistema de salud",
      entity: "Secretaria Distrital de Salud / bogota.gov.co (Alcaldia de Bogota)",
      url: "https://bogota.gov.co/mi-ciudad/salud/encuesta-sisben-en-bogota-2025-y-afiliacion-al-sistema-de-salud",
      publishedDate: "2025-02-17",
      verifiedDate: "2026-12-12",
      summary: "El tramite de encuesta Sisbén IV es gratuito y no requiere intermediarios. La solicitud puede hacerse virtual (sdp.gov.co, boton Sisbén, pestana Consultas, 'Solicite aqui la encuesta SISBÉN IV', enlace directo sisbensol.sdp.gov.co) o presencial.",
      checklist: [
        "Tramite gratuito, sin intermediarios.",
        "Virtual: ingresar a sdp.gov.co, boton Sisbén, pestana Consultas, 'Solicite aqui la encuesta SISBÉN IV' (enlace directo: sisbensol.sdp.gov.co).",
        "Incluir datos de identificacion de los integrantes del hogar y de la vivienda que habitan.",
        "Al terminar el procedimiento virtual, el registro queda confirmado.",
        "Presencial: tambien puede realizarse en los puntos de atencion establecidos."
      ],
      nextStep: "Entra a sisbensol.sdp.gov.co y registra la solicitud con los datos del hogar; guarda la confirmacion del registro.",
      keywords: ["sisben", "salud", "afiliacion", "encuesta", "virtual", "gratuito", "sisbensol"]
    },
    {
      id: "sisben-bogota-2024-actualiza",
      title: "Actualiza la encuesta del Sisbén IV y mantén tu afiliacion al sistema de salud",
      entity: "Secretaria Distrital de Salud / bogota.gov.co (Alcaldia de Bogota)",
      url: "https://bogota.gov.co/mi-ciudad/salud/actualiza-encuesta-del-sisben-y-manten-afiliacion-en-salud-en-bogota",
      publishedDate: "2024-05-06",
      verifiedDate: "2026-12-12",
      summary: "Si aun no has sido encuestado, la encuesta se solicita en el CADE o SuperCADE mas cercano presentando documento de identidad (preferiblemente del jefe de hogar) y un recibo de servicio publico del lugar de residencia.",
      checklist: [
        "Documento de identidad, preferiblemente el del jefe de hogar.",
        "Un recibo de servicio publico del lugar de residencia.",
        "Solicitarla en el punto de atencion de la Secretaria Distrital de Planeacion - encuesta Sisbén - en el CADE o SuperCADE mas cercano a la residencia.",
        "Informacion: Linea de Servicio a la Ciudadania (601) 3295090."
      ],
      nextStep: "Acercarte al CADE o SuperCADE mas cercano con documento de identidad y un recibo de servicio publico de tu residencia.",
      keywords: ["sisben", "actualizar", "cade", "supercade", "salud", "afiliacion", "linea 195", "3295090"]
    },
    {
      id: "sisben-sol-sdp-registro",
      title: "Registro Solicitudes SISBÉN IV",
      entity: "Secretaria Distrital de Planeacion (SDP), Alcaldia de Bogota",
      url: "https://sisbensol.sdp.gov.co/",
      publishedDate: "sin fecha visible en la pagina",
      verifiedDate: "2026-12-12",
      summary: "Portal oficial de registro de solicitudes de nueva encuesta Sisbén en Bogota: se registran los datos para la solicitud de visita (integrantes del hogar, direccion de la vivienda en Bogota y datos de contacto).",
      checklist: [
        "Cedula original y fotocopia legible del documento de identidad de todos los integrantes del hogar.",
        "Direccion de la vivienda en Bogota y datos de contacto (telefono).",
        "El registro en linea pide la solicitud de visita; la encuesta se aplica en la visita."
      ],
      nextStep: "Completa el registro de solicitud en sisbensol.sdp.gov.co y conserva tus documentos para la visita del encuestador.",
      keywords: ["sisben", "registro", "solicitud", "visita", "sisbensol", "encuesta"]
    }
  ];

  var DEMO_QUERY = "Hola, soy de Bogota y necesito solicitar la encuesta Sisbén IV para mi hogar. Que documentos necesito y donde puedo pedir la visita? Tengo un telefono gama baja.";

  function normalizar(texto) {
    return String(texto || "")
      .toLowerCase()
      .normalize("NFD")
      .replace(/[\u0300-\u036f]/g, "")
      .replace(/\s+/g, " ")
      .trim();
  }

  function buscarFuentes(query, fuentes) {
    var lista = fuentes || FUENTES;
    var q = normalizar(query);
    if (!q) return [];
    var palabras = q.split(" ").filter(function (w) { return w.length >= 3; });
    if (!palabras.length) return [];
    return lista.map(function (src) {
      var haystack = normalizar([src.id, src.title, src.entity, src.summary,
        (src.keywords || []).join(" "), (src.checklist || []).join(" ")].join(" "));
      var kw = normalizar((src.keywords || []).join(" "));
      var titulo = normalizar(src.title);
      var score = 0;
      palabras.forEach(function (w) {
        if (haystack.indexOf(w) !== -1) score += 1;
        if (kw.indexOf(w) !== -1) score += 2;
        if (titulo.indexOf(w) !== -1) score += 2;
      });
      return { src: src, score: score };
    }).filter(function (r) { return r.score > 0; })
      .sort(function (a, b) { return (b.score - a.score) || (a.src.id < b.src.id ? -1 : 1); })
      .map(function (r) { return r.src; });
  }

  function obtenerFuente(id, fuentes) {
    var lista = fuentes || FUENTES;
    var buscado = String(id || "").trim();
    for (var i = 0; i < lista.length; i++) {
      if (lista[i].id === buscado) return lista[i];
    }
    return null;
  }

  function citaPara(id) {
    var src = obtenerFuente(id);
    return "[" + id + " · verif. " + (src ? src.verifiedDate : "2026-12-12") + "]";
  }

  function extraerCitas(texto) {
    var re = /\[([a-z0-9][a-z0-9\-]*)\s*·\s*verif\.\s*\d{4}-\d{2}-\d{2}\]/g;
    var ids = [];
    var m;
    while ((m = re.exec(String(texto || ""))) !== null) ids.push(m[1]);
    return ids;
  }

  /* Validador visible: VERIFICADO solo si cita fuentes usadas por la tarea. */
  function validarCitas(texto, idsUsados) {
    var citados = extraerCitas(texto);
    if (!citados.length) {
      return { verificado: false, citados: [], motivo: "NO VERIFICADO: la respuesta no cita ninguna fuente del registro (falta [id · verif. fecha])." };
    }
    var noUsados = citados.filter(function (id) { return idsUsados.indexOf(id) === -1; });
    if (noUsados.length) {
      return { verificado: false, citados: citados, motivo: "NO VERIFICADO: cita fuente(s) no usadas por esta tarea: " + noUsados.join(", ") + "." };
    }
    var unicos = citados.filter(function (id, i) { return citados.indexOf(id) === i; });
    return { verificado: true, citados: unicos, motivo: "VERIFICADO: " + unicos.length + " cita(s) del registro, todas usadas por la tarea." };
  }

  /* Patron de respuesta: problema -> documentos/pasos citados -> siguiente paso verificable. */
  function construirRespuestaOrganizada(consulta, fuentesUsadas) {
    var partes = [];
    partes.push("Problema: " + consulta);
    fuentesUsadas.forEach(function (src) {
      partes.push("\n" + src.title + " — " + src.entity + " " + citaPara(src.id));
      partes.push(src.summary);
      partes.push("Documentos y pasos segun la fuente:");
      (src.checklist || []).forEach(function (item) {
        partes.push("- " + item + " " + citaPara(src.id));
      });
      partes.push("Siguiente paso verificable: " + src.nextStep + " " + citaPara(src.id));
    });
    partes.push("\nFuentes: " + fuentesUsadas.map(function (s) { return citaPara(s.id); }).join(" "));
    return partes.join("\n");
  }

  var api = {
    FUENTES: FUENTES,
    DEMO_QUERY: DEMO_QUERY,
    normalizar: normalizar,
    buscarFuentes: buscarFuentes,
    obtenerFuente: obtenerFuente,
    citaPara: citaPara,
    extraerCitas: extraerCitas,
    validarCitas: validarCitas,
    construirRespuestaOrganizada: construirRespuestaOrganizada
  };

  global.XAUGUST_FUENTES = api;
  if (typeof module !== "undefined" && module.exports) module.exports = api;
})(typeof window !== "undefined" ? window : globalThis);
