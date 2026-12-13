/* XAUGUSTX AI webapp (item 30 T4E): logica de UI. Vanilla, sin dependencias.
   Modo http-remoto solo si hay endpoint guardado en localStorage; si no,
   organizacion local determinista desde el registro (NO IA generativa). */
(function () {
  "use strict";
  var F = window.XAUGUST_FUENTES;
  var LS = { endpoint: "xaugustx_endpoint", bearer: "xaugustx_bearer", queue: "xaugustx_queue", last: "xaugustx_last_result" };

  var $ = function (id) { return document.getElementById(id); };
  var consultaEl = $("consulta"), estadoRed = $("estadoRed");
  var logLines = [];

  function log(msg) {
    var hora = new Date().toLocaleTimeString("es-CO");
    logLines.push("[" + hora + "] " + msg);
    var el = $("logMcp");
    if (el) el.textContent = logLines.slice(-60).join("\n");
  }

  function loadQueue() {
    try { return JSON.parse(localStorage.getItem(LS.queue) || "[]"); }
    catch (e) { return []; }
  }
  function saveQueue(q) { localStorage.setItem(LS.queue, JSON.stringify(q)); }
  function upsertTask(task) {
    var q = loadQueue().filter(function (t) { return t.id !== task.id; });
    q.push(task);
    saveQueue(q);
    return q;
  }

  function citaDe(src) {
    return "[" + src.id + " · verif. " + (src.verifiedDate || "2026-12-12") + "]";
  }

  function buildAnswer(consulta, fuentesUsadas) {
    var partes = ["Problema: " + consulta];
    fuentesUsadas.forEach(function (src) {
      partes.push("\n" + src.title + " — " + src.entity + " " + citaDe(src));
      partes.push(src.summary || "");
      partes.push("Documentos y pasos segun la fuente:");
      (src.checklist || []).forEach(function (item) { partes.push("- " + item + " " + citaDe(src)); });
      partes.push("Siguiente paso verificable: " + src.nextStep + " " + citaDe(src));
    });
    partes.push("\nFuentes: " + fuentesUsadas.map(citaDe).join(" "));
    return partes.join("\n");
  }

  function normalizeRemoteSource(o) {
    if (!o || typeof o !== "object") return null;
    return {
      id: String(o.id || ""), title: String(o.title || o.id || "Sin titulo"),
      entity: String(o.entity || "Sin entidad"), url: String(o.url || ""),
      verifiedDate: String(o.verifiedDate || "2026-12-12"),
      summary: String(o.summary || ""), checklist: Array.isArray(o.checklist) ? o.checklist : [],
      nextStep: String(o.nextStep || "")
    };
  }

  /* POST JSON-RPC tools/call (formato del panel: id 1; Bearer solo si el usuario lo pego). */
  async function callMcp(endpoint, bearer, tool, args) {
    var headers = { "Content-Type": "application/json", "Accept": "application/json" };
    if (bearer) headers["Authorization"] = "Bearer " + bearer;
    var body = { jsonrpc: "2.0", id: 1, method: "tools/call", params: { name: tool, arguments: args } };
    var res = await fetch(endpoint, { method: "POST", headers: headers, body: JSON.stringify(body) });
    var text = await res.text();
    var root = null;
    try { root = JSON.parse(text); } catch (e) { root = null; }
    var payload = null, result = root && root.result;
    if (result && Array.isArray(result.content) && result.content[0] && typeof result.content[0].text === "string") {
      try { payload = JSON.parse(result.content[0].text); } catch (e) { payload = null; }
    } else if (result && typeof result === "object") {
      payload = result;
    }
    return { ok: res.ok && !!payload && !payload.error, status: res.status, payload: payload, errorText: payload ? (payload.error || "") : text.slice(0, 200) };
  }

  async function tryRemote(task) {
    var endpoint = (localStorage.getItem(LS.endpoint) || "").trim();
    var bearer = (localStorage.getItem(LS.bearer) || "").trim();
    if (!endpoint) {
      return { ok: false, motivo: "Sin endpoint MCP configurado en esta webapp: la tarea queda en cola local y se responde con organizacion local determinista desde el registro embebido (NO es IA generativa)." };
    }
    if (endpoint.indexOf("https://") !== 0) {
      return { ok: false, motivo: "El endpoint guardado no es HTTPS: la tarea queda en cola local; usa el endpoint HTTPS que genera el panel o borralo para trabajar 100% local." };
    }
    try {
      var search = await callMcp(endpoint, bearer, "buscar_fuentes", { query: task.query });
      log("buscar_fuentes(query=\"" + task.query.slice(0, 60) + "\") -> HTTP " + search.status + (search.ok ? " OK" : " ERROR " + search.errorText));
      if (!search.ok) return { ok: false, motivo: "Endpoint MCP configurado sin respuesta valida en buscar_fuentes (HTTP " + search.status + "): la tarea queda en cola local con organizacion local desde el registro embebido." };
      var detalle = (search.payload && Array.isArray(search.payload.detalle)) ? search.payload.detalle : [];
      var hits = detalle.map(normalizeRemoteSource).filter(Boolean);
      if (!hits.length && search.payload && Array.isArray(search.payload.fuentes)) {
        hits = search.payload.fuentes.map(function (id) { return normalizeRemoteSource({ id: id }); });
      }
      var obtained = [];
      for (var i = 0; i < Math.min(2, hits.length); i++) {
        var got = await callMcp(endpoint, bearer, "obtener_fuente", { id: hits[i].id });
        log("obtener_fuente(id=\"" + hits[i].id + "\") -> HTTP " + got.status + (got.ok ? " OK" : " ERROR " + got.errorText));
        var src = got.payload && got.payload.fuente ? normalizeRemoteSource(got.payload.fuente) : null;
        obtained.push(src && src.id ? src : hits[i]);
      }
      if (!obtained.length) return { ok: false, motivo: "El endpoint MCP respondio pero sin fuentes para esta consulta: la tarea queda en cola local con organizacion local desde el registro embebido." };
      return { ok: true, fuentes: obtained };
    } catch (e) {
      log("buscar_fuentes -> error de red: " + e.message);
      return { ok: false, motivo: "Endpoint MCP configurado sin respuesta (" + e.message + "): la tarea queda en cola local con organizacion local desde el registro embebido (NO es IA generativa)." };
    }
  }

  function runLocal(task, motivo) {
    var hits = F.buscarFuentes(task.query);
    var used = hits.slice(0, 2).map(function (h) { return F.obtenerFuente(h.id) || h; }).filter(Boolean);
    if (!used.length) {
      var answer = "Problema: " + task.query + "\n\nNo encontre una fuente oficial en el registro para esta consulta. Prueba con terminos del tramite (por ejemplo: sisben, encuesta, cade).";
      var v0 = F.validarCitas(answer, []);
      return { modo: "organizacion-local", etiqueta: "Organizacion local (NO IA generativa)", respuesta: answer, fuentes: [], validacion: v0, motivo: motivo };
    }
    var respuesta = buildAnswer(task.query, used);
    return { modo: "organizacion-local", etiqueta: "Organizacion local (NO IA generativa)", respuesta: respuesta, fuentes: used, validacion: F.validarCitas(respuesta, used.map(function (s) { return s.id; })), motivo: motivo };
  }

  function notifyIfAllowed(title, body) {
    try {
      if ("Notification" in window && Notification.permission === "granted") {
        new Notification(title, { body: body });
      }
    } catch (e) { /* sin permiso o sin soporte: la webapp sigue sin avisos */ }
  }

  function renderResult(task, result) {
    $("resultadoCard").hidden = false;
    var badgeModo = $("resModo");
    badgeModo.textContent = result.modo === "http-remoto" ? "HTTP-REMOTO (endpoint MCP)" : result.etiqueta;
    var badgeVal = $("resValidador");
    badgeVal.textContent = result.validacion.verificado ? "VERIFICADO" : "NO VERIFICADO";
    badgeVal.className = "badge " + (result.validacion.verificado ? "ok" : "warn");
    $("resValidacionMotivo").textContent = result.validacion.motivo;
    $("resMotivo").textContent = result.motivo || "";
    $("resTexto").textContent = result.respuesta;
    var ul = $("resFuentes");
    ul.textContent = "";
    result.fuentes.forEach(function (src) {
      var li = document.createElement("li");
      li.textContent = citaDe(src) + " " + src.title + " — " + src.entity + (src.url ? " · " : "");
      if (src.url) {
        var a = document.createElement("a");
        a.href = src.url; a.textContent = src.url; a.rel = "noopener"; a.target = "_blank";
        li.appendChild(a);
      }
      ul.appendChild(li);
    });
    if (!result.fuentes.length) {
      var li0 = document.createElement("li"); li0.textContent = "Sin fuentes del registro para esta consulta."; ul.appendChild(li0);
    }
    var stored = { taskId: task.id, query: task.query, modo: result.modo, respuesta: result.respuesta, fuentes: result.fuentes, validacion: result.validacion, motivo: result.motivo, ts: Date.now() };
    localStorage.setItem(LS.last, JSON.stringify(stored));
  }

  function renderQueue() {
    var box = $("cola");
    box.textContent = "";
    var q = loadQueue();
    if (!q.length) { box.textContent = "Sin tareas en cola todavia."; return; }
    q.slice().reverse().forEach(function (t) {
      var div = document.createElement("div");
      div.className = "tarea";
      var head = document.createElement("strong");
      head.textContent = t.query.slice(0, 90);
      div.appendChild(head);
      var meta = document.createElement("div");
      meta.className = "small muted";
      meta.textContent = "Estado: " + t.status + " · " + new Date(t.created).toLocaleString("es-CO") + (t.motivo ? " · " + t.motivo : "");
      div.appendChild(meta);
      box.appendChild(div);
    });
  }

  async function processTask(task) {
    var remote = await tryRemote(task);
    var result, status;
    if (remote.ok) {
      var respuesta = buildAnswer(task.query, remote.fuentes);
      result = { modo: "http-remoto", etiqueta: "HTTP-REMOTO", respuesta: respuesta, fuentes: remote.fuentes, validacion: F.validarCitas(respuesta, remote.fuentes.map(function (s) { return s.id; })), motivo: "Respondido via endpoint MCP configurado (buscar_fuentes + obtener_fuente); revisa el registro de llamadas." };
      status = "COMPLETADA_REMOTA";
    } else {
      result = runLocal(task, remote.motivo);
      status = "EN_COLA_LOCAL";
    }
    var done = Object.assign({}, task, { status: status, modo: result.modo, motivo: result.motivo });
    upsertTask(done);
    renderResult(done, result);
    renderQueue();
    notifyIfAllowed("XAUGUSTX AI webapp", status === "COMPLETADA_REMOTA" ? "Tu consulta fue respondida via endpoint MCP." : "Tu consulta quedo en cola local con respuesta organizada desde el registro.");
    return done;
  }

  async function retryPending() {
    var endpoint = (localStorage.getItem(LS.endpoint) || "").trim();
    if (!endpoint) return;
    var pending = loadQueue().filter(function (t) { return t.status === "EN_COLA_LOCAL"; });
    for (var i = 0; i < pending.length; i++) {
      log("Reintentando en cola al volver online/visible: " + pending[i].query.slice(0, 50));
      await processTask(pending[i]);
    }
  }

  function updateNetState() {
    estadoRed.textContent = navigator.onLine ? "En linea: el endpoint configurado (si existe) puede responder; sin endpoint todo es local." : "Sin conexion: cola local y organizacion local desde el registro embebido.";
  }

  function init() {
    consultaEl.value = F.DEMO_QUERY;
    $("endpoint").value = localStorage.getItem(LS.endpoint) || "";
    $("bearer").value = localStorage.getItem(LS.bearer) || "";
    updateNetState();
    renderQueue();
    try {
      var last = JSON.parse(localStorage.getItem(LS.last) || "null");
      if (last) renderResult({ id: last.taskId, query: last.query }, last);
    } catch (e) { /* sin resultado previo */ }
    log("Webapp lista. Fuentes embebidas: " + F.FUENTES.length + ".");

    $("btnDemo").addEventListener("click", function () { consultaEl.value = F.DEMO_QUERY; consultaEl.focus(); });
    $("btnConsultar").addEventListener("click", async function () {
      var q = consultaEl.value.trim();
      if (!q) { log("Escribe una consulta o carga la demo."); return; }
      var task = { id: "t" + Date.now(), query: q, created: Date.now(), status: "EN_COLA_LOCAL" };
      upsertTask(task); renderQueue();
      await processTask(task);
    });
    $("btnGuardarEndpoint").addEventListener("click", async function () {
      localStorage.setItem(LS.endpoint, $("endpoint").value.trim());
      localStorage.setItem(LS.bearer, $("bearer").value.trim());
      log("Endpoint guardado solo en este navegador (localStorage).");
      await retryPending();
    });
    $("btnBorrarEndpoint").addEventListener("click", function () {
      localStorage.removeItem(LS.endpoint); localStorage.removeItem(LS.bearer);
      $("endpoint").value = ""; $("bearer").value = "";
      log("Endpoint borrado de este navegador. Modo local embebido.");
    });
    $("btnAvisos").addEventListener("click", async function () {
      if (!("Notification" in window)) { log("Este navegador no soporta notificaciones."); return; }
      var perm = await Notification.requestPermission();
      log("Permiso de notificaciones: " + perm + (perm === "granted" ? " (avisos de resultado activados)" : " (sin avisos; la webapp continua sin notificar)"));
    });

    window.addEventListener("online", function () { updateNetState(); retryPending(); });
    window.addEventListener("offline", updateNetState);
    document.addEventListener("visibilitychange", function () { if (!document.hidden) retryPending(); });

    var deferredInstall = null;
    window.addEventListener("beforeinstallprompt", function (e) {
      e.preventDefault();
      deferredInstall = e;
      $("btnInstalar").hidden = false;
    });
    $("btnInstalar").addEventListener("click", async function () {
      if (!deferredInstall) return;
      deferredInstall.prompt();
      await deferredInstall.userChoice;
      deferredInstall = null;
      $("btnInstalar").hidden = true;
    });

    if ("serviceWorker" in navigator && (location.protocol === "https:" || location.hostname === "localhost" || location.hostname === "127.0.0.1")) {
      navigator.serviceWorker.register("sw.js").catch(function (e) { log("Service worker no registrado: " + e.message); });
    }
  }

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", init);
  else init();
})();
