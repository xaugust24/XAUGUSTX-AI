# XAUGUSTX AI — Informe ítem 30: Agente-Oracle en segundo plano (Hack4thon 2.0)

- **Worker:** orca_session_id:7a21ceb1-2250-4e61-b764-834e77317881 · Task: task_89bad3dcf5c4
- **Rama:** `item-30-oracle-background` (desde `main@a4b1510`, base v1.3.0)
- **Versión:** 1.4.0 (versionCode 5, subidos en `app/build.gradle.kts` por esta feature)
- **APK:** `C:\Users\HP\Downloads\XAUGUSTX-AI-1.4.0-oracle-background.apk`
  (24.042.809 bytes, SHA-256 `5979432f1f33739a32809d7d9204907f7038caa95e8c11796dcff09a2c9858e2`)

## 1. Problema y afectada

Una usuaria ficticia de Bogotá (demo: «María, 38», teléfono gama baja) necesita orientación verificable para un trámite concreto —solicitar la encuesta Sisbén IV de su hogar— pero su teléfono no puede cargar IA pesada, y ni el PC del propietario (gama bajísima) puede servir de infraestructura. Antes de este ítem, XAUGUSTX AI solo conversaba en primer plano con un GGUF local: no había cola en segundo plano, ni nodo Oracle, ni fuentes oficiales citadas, ni MCP.

## 2. Qué se construyó (una sola app)

Pantalla **Agente-Oracle** dentro de XAUGUSTX AI (mismo package/firma/temas/modos/voz/historial; nada de lo verificado en v1.3.0 se tocó salvo añadir la pestaña):

- **Perfil del teléfono:** RAM total/libre, almacenamiento libre, ABI, núcleos, batería y estado térmico (`DeviceInfoReader` extendido con BatteryManager/PowerManager; «desconocida» si la API no lo da).
- **ForegroundService visible** (`agent/AgentForegroundService.kt`): iniciado **solo** por acción del usuario, notificación permanente (canal propio), tipo `dataSync` declarado para Android 14/15, `PARTIAL_WAKE_LOCK` con timeout de 15 min, permiso `POST_NOTIFICATIONS` pedido en runtime solo al pulsar Iniciar. Procesa la cola **en serie** en un único hilo. Botones reales: Iniciar/Detener servicio, Encolar tarea demo, Abrir resultado. Sin WorkManager (no hizo falta; no se añadieron dependencias).
- **Cola persistente local** (`files/agent_queue.json`, escritura atómica) + recordatorios en `files/agent_reminders.json` (sin alarma exacta ni permisos frágiles: el recordatorio vive en la app y se muestra en el resultado).
- **Governor honesto** (`agent/AgentGovernor.kt`, puro): con RAM libre baja difiere o degrada a plantilla offline y lo explica; con térmico moderado/severo/crítico difiere; con batería <15% no usa el LLM. Nunca fuerza concurrencia.
- **Ruta por tarea explícita:** LOCAL por defecto (LLM llama.cpp ya cargado **solo si el governor dice que cabe**; si no, plantilla offline determinista etiquetada como tal) u ORACLE **solo** con el interruptor de esa tarea activo (OFF por defecto). Sin interruptor, ninguna conversación sale del teléfono.

## 3. Oracle (solo lectura, nunca aprovisionar)

Portada conceptual de AgentHub (`xaugust24/AgentHub`, leído en esta corrida vía `gh`: `agenthub/nodes.py::check_oracle/oracle_config_check` + `agenthub/oci.py`), sin copiar código de PC a la app:

- **Chequeo de configuración SIN red** (`oracle/OracleConfig.kt`): `tenancy_ocid, user_ocid, region, fingerprint, private_key_path`. Sin credenciales la UI dice **`sin_configurar`** con la lista exacta de faltantes (mismos términos que AgentHub).
- **Firma OCI Signature V1 RSA-SHA256** (`oracle/OciSigner.kt`): EMSA PKCS#1 v1.5 determinista + parseo PEM/DER mínimo (PKCS#1/PKCS#8), igual que `oci.py`. Testeable sin red (ver §6).
- **GET real** (`oracle/OracleAndroidClient.kt`): solo si el usuario configuró credenciales reales y pulsó verificar: GET firmado a `iaas.{region}.oraclecloud.com/20160918/instances?compartmentId={tenancy}` (solo lectura). Nunca aprovisiona, nunca modifica.
- **Clave privada:** se importa por SAF **solo como referencia** a `files/oci_private_key.pem` (privado, `allowBackup=false`); su contenido nunca aparece en UI, logs ni commits. Límite exacto documentado: una clave generada en Android Keystore no es exportable y no puede firmar como clave OCI registrada, por eso la referencia segura aquí es el fichero privado.
- **Sin endpoint de inferencia inventado:** no existe configuración de endpoint IA Oracle en la app; una tarea ORACLE queda **`pendiente-de-nodo`** con el motivo exacto en pantalla. La demo E2E usa por eso el camino LOCAL/offline.

## 4. Fuentes Bogotá + MCP interno de la app (verificado por red)

> **Corrección del coordinador (texto oficial Think4Ever, 2026-12-12):** el
> MCP de esta sección es **funcionalidad de la app** (registro de fuentes que
> la propia app consulta) y **NO cuenta** como cumplimiento del MCP
> obligatorio del Hack4thon. Ese criterio exige conectar la herramienta de IA
> al MCP de Think4Ever con token del propietario; ver §12.

Registro de 4 fuentes oficiales (URLs verificadas **en esta corrida, 2026-12-12, HTTP 200** con HEAD; `www.sisben.gov.co` no resolvió DNS y se descartó):

| id | Entidad | URL | Publicada |
|---|---|---|---|
| `sisben-sdp-metodologia-4` | Secretaría Distrital de Planeación | https://www.sdp.gov.co/gestion-estudios-estrategicos/sisben/metodologia-4 | sin fecha visible |
| `sisben-bogota-2025-salud` | Secretaría Distrital de Salud / bogota.gov.co | https://bogota.gov.co/mi-ciudad/salud/encuesta-sisben-en-bogota-2025-y-afiliacion-al-sistema-de-salud | 2025-02-17 |
| `sisben-bogota-2024-actualiza` | Secretaría Distrital de Salud / bogota.gov.co | https://bogota.gov.co/mi-ciudad/salud/actualiza-encuesta-del-sisben-y-manten-afiliacion-en-salud-en-bogota | 2024-05-06 |
| `sisben-sol-sdp-registro` | Secretaría Distrital de Planeación | https://sisbensol.sdp.gov.co/ | sin fecha visible |

- **Servidor MCP Python stdio** en `mcp/fuentes_bogota_mcp.py` (+ `mcp/fuentes_bogota.json`, espejo del registro embebido `data/BogotaSources.kt`): tools `buscar_fuentes` y `obtener_fuente`. Verificado en vivo esta corrida (salida cruda en `docs/EVIDENCIA_MCP_ITEM30.jsonl`): `initialize` OK, `tools/list` OK, `buscar_fuentes("encuesta sisben documentos bogota")` → **4 fuentes**, `obtener_fuente(sisben-sdp-metodologia-4)` → fuente completa, id inexistente → error controlado.
- **Uso real en el flujo:** toda tarea invoca `buscar_fuentes` + `obtener_fuente` antes de responder y la tarea persiste la evidencia (tool, parámetros, modo, resultado). Límite exacto: Android no lanza Python stdio sin incrustarlo; por defecto corre el **espejo embebido offline** (`mode="embebido"` en la evidencia) y, si el propietario configura un endpoint **HTTPS** del nodo MCP, la app lo invoca por JSON-RPC (`mode="http-remoto"`, `agent/HttpFuentesMcpClient.kt`). Ver `mcp/README.md`.

## 5. IA con criterio

La respuesta de cada tarea cita `[id · verif. fecha]` por afirmación. El **validador local** (`agent/SourceValidator.kt`) marca **NO VERIFICADO** si no hay cita, si la cita no existe en el registro o si no fue usada por la tarea; la pantalla muestra aporte (LLM local o plantilla offline etiquetada), fuentes usadas con fecha, revisión aplicada (p. ej. «se anexaron las citas del registro» cuando el LLM no citó) y el veredicto. Sin diagnósticos médicos ni datos personales reales (la usuaria es ficticia y va etiquetada como demo).

## 6. Recorrido E2E y evidencia (01–04)

Sin emulador ni dispositivo en esta máquina (`adb devices` vacío vía platform-tools del SDK TEMP; no hay `emulator.exe`), el recorrido se verificó por capas reales ejecutadas, sin afirmar ejecución Android que no ocurrió:

1. **01 Abrir Agente-Oracle:** pestaña añadida a la navegación existente; `compileDebugKotlin` + `assembleRelease` OK (la pantalla compila contra el tema MSN/Vista). Pendiente: captura en dispositivo real.
2. **02 Encolar demo:** `AgentProcessorTest.demoLocalOfflineCompletesWithCitationsChecklistMcpAndReminder` ejecuta la tarea demo ficticia con perfil gama baja simulado (2 GB totales, ~700 MB libres, sin modelo) por el **mismo procesador que usa el servicio** → `DONE`, `plantilla-offline`, `VERIFICADO`, checklist con «Documento de identidad…», siguiente paso y recordatorio creado. Dictar reutiliza el botón/permiso del Chat.
3. **03 Servicio en segundo plano:** el mismo procesador es invocado en serie por `AgentForegroundService`; `AgentGovernorTest` (5 casos: RAM crítica difiere, LLM no cabe → plantilla sin forzar, RAM suficiente → LLM en serie, sin modelo → plantilla, térmico/batería) y `deferWhenRamCriticalDoesNotCallMcp` en verde. Pendiente exacto: arranque/parada reales y notificación en Android (sin dispositivo aquí).
4. **04 Abrir resultado:** los campos que muestra la pantalla (respuesta, citas, checklist, siguiente paso, MCP, recordatorio, motivo del governor) son asertados por los tests del procesador; el MCP Python se ejercitó en vivo por stdio (§4).

## 7. Pruebas y build (salidas reales de esta corrida)

- Baseline v1.3.0 antes de tocar nada: `:app:testDebugUnitTest` **BUILD SUCCESSFUL** (UP-TO-DATE).
- Tras el cambio: `:app:testDebugUnitTest` **56/56 OK, 0 fallos** (35 previos + 21 nuevos en `AgentOracleTest.kt`: registro de fuentes e integridad, validador de citas ×4, governor ×5, firma OCI determinista ×3 — reconstrucción con exponente público, cadena/formato de cabecera, roundtrip PEM PKCS#8 —, chequeo de config sin red, procesador ×4). Un fallo inicial fue de mi propio test (comparaba el segmento equivocado del bloque EMSA); corregido el test, no la producción.
- `:app:assembleRelease` + `lintVitalRelease` **BUILD SUCCESSFUL** (3m24s). `apksigner verify` = **Verifies** (v2, 1 signer, misma keystore externa del propietario). `aapt2 dump badging` = versionCode 5 / versionName 1.4.0; permisos reales: INTERNET, ACCESS_NETWORK_STATE, READ_EXTERNAL_STORAGE maxSdk 32, RECORD_AUDIO, FOREGROUND_SERVICE, FOREGROUND_SERVICE_DATA_SYNC, WAKE_LOCK, POST_NOTIFICATIONS (+ interno AndroidX). El manifiesto del APK declara el servicio con `foregroundServiceType=0x1` (dataSync).
- APK final copiado a Downloads con el nombre pedido y verificado de nuevo tras la copia.

## 8. Seis requisitos Hack4thon

1. **App final en T4E:** **corregido por el propietario:** el APK Android solo no basta para T4E; debe ser una **webapp acondicionable a app**. Entrega principal ahora: webapp PWA estática en `webapp/` (§13, verificada por HTTP local y test Node); el APK (§7) queda como **compañero** (chat local GGUF, voz, ForegroundService). **Pendiente exacto:** abrir/probar la webapp en el panel T4E real del propietario.
2. **Contexto Bogotá:** usuaria demo ficticia etiquetada, trámite SISBÉN IV en Bogotá.
3. **Flujo verificable completo:** §6 (queue → MCP → respuesta citada → checklist → recordatorio), con la salvedad honesta de dispositivo real pendiente.
4. **IA con criterio:** validador de citas + NO VERIFICADO visible en vez de hechos sin fuente (§5).
5. **Datos seguros:** solo datos ficticios en demo, fuentes .gov.co identificables con fecha, sin secretos en repo/logs (la clave OCI ni siquiera tiene campo de texto de contenido).
6. **MCP obligatorio (Think4Ever): NO cumplido todavía — pendiente exacto.** Según el texto oficial pegado por el propietario, este criterio consiste en conectar OpenCode/Orca al MCP de Think4Ever con un token de Think4Ever (guía «Cómo crear el token MCP y conectarlo») y hacer con ella al menos una parte del trabajo, con dos evidencias (herramienta conectada + un cambio hecho por MCP). A la fecha de este informe la guía y el token **aún no llegaron**: no se inventó ninguno y no se hizo ninguna conexión. El MCP interno de fuentes de §4 es solo funcionalidad de la app y **no** se presenta como cumplimiento. Impacto si se entrega sin esas dos capturas: la entrega se evalúa, pero «Aprovechamiento de Think4Ever» **no pasa de 5/10**. Plan y destino de la evidencia: §12 y `evidencia/`.

## 9. Seguridad, permisos y red

Sin telemetría. Red solo: (a) GET OCI firmado solo lectura si hay credenciales del usuario, (b) endpoint MCP HTTPS solo si está configurado (y las consultas de fuentes no incluyen secretos; la ruta ORACLE de inferencia no envía nada porque no hay endpoint), (c) descargas de catálogo ya existentes. Nuevos permisos: FOREGROUND_SERVICE/_DATA_SYNC, WAKE_LOCK, POST_NOTIFICATIONS (runtime solo al Iniciar) — justificados en el manifiesto y en la pantalla Privacidad. Sin WorkManager ni dependencias nuevas. Detalle actualizado en `SECURITY_AUDIT.md` §9.

## 10. Resultado offline

Por diseño y por tests: con el teléfono sin red, la cola se procesa con el MCP embebido + plantilla offline (o LLM local si ya estaba cargado y cabe), y nada sale del dispositivo. **No verificado en dispositivo en esta corrida** (sin dispositivo/emulador): queda como pendiente exacto junto con TTS/STT/Psicólogo ya abiertos desde v1.3.0.

## 11. Pendientes exactos

1. **Dispositivo real:** instalar el APK 1.4.0, abrir Agente-Oracle, encolar la demo (texto y dictado), iniciar el servicio (notificación + POST_NOTIFICATIONS), verificar resultado/recordatorio, y tarea ORACLE → pendiente-de-nodo; igual que §7 de v1.3.0 para lo anterior.
2. **Nodo Oracle real:** configurar tenancy/user/region/fingerprint + importar .pem y pulsar verificar (GET instances); exponer endpoint de inferencia/MCP del propietario si se quiere la ruta ORACLE completa (hoy no se inventa).
3. **Formato T4E:** **corregido por el propietario (§13):** debe ser webapp acondicionable a app; el APK solo ya no basta. La webapp PWA existe en `webapp/` y está verificada por HTTP local; **probarla en el panel T4E real sigue dependiendo del proyecto/panel del propietario**.
4. **MCP remoto:** HTTPS del propietario ↔ stdio de `mcp/` (puente HTTP del lado del nodo) para `mode="http-remoto"`.
5. **MCP Think4Ever (obligatorio):** recibir la guía oficial y el token del propietario, conectar OpenCode/Orca al MCP de Think4Ever, ejecutar el cambio pequeño definido en §12 y guardar las dos capturas en `evidencia/` (sin token visible) — ver §12.

## 12. MCP Think4Ever (criterio obligatorio) — pendiente exacto

- **Herramienta de IA usada en este trabajo:** OpenCode / Orca (sesión worker `orca_session_id:7a21ceb1-2250-4e61-b764-834e77317881`, agente sol según la cadena de despacho del coordinador). Es esta misma herramienta la que debe conectarse al MCP de Think4Ever.
- **Qué exige el criterio (texto oficial del propietario):** conectar la herramienta de IA (Claude Code, Codex, Cursor u otra; aquí OpenCode/Orca) al proyecto del equipo usando el **MCP de Think4Ever con un token de Think4Ever** y hacer con ella al menos una parte del trabajo. La evidencia requerida son **dos capturas**: (1) la herramienta conectada a Think4Ever y (2) un cambio que la herramienta hizo en el proyecto por MCP.
- **Estado:** **pendiente de guía y token.** La guía «Cómo crear el token MCP y conectarlo» llega con el reglamento y todavía no está disponible en esta sesión. No se ha inventado token, URL ni conexión, y no se ha intentado ninguna conexión.
- **Evidencia:** **ausente en esta entrega** (capturas 1 y 2 no existen todavía; no se simulan). Impacto declarado por el coordinador: sin esa evidencia la entrega se evalúa, pero «Aprovechamiento de Think4Ever» **no pasa de 5/10**.
- **Cambio pequeño y real ya definido para ejecutar por MCP cuando llegue la guía:** crear en el proyecto de equipo en Think4Ever una nota/tarea documental titulada «Ítem 30 — Agente-Oracle v1.4.0: alcance y pendientes» con el resumen de §2 y §11 de este informe (o, si la guía expone otra operación documental equivalente, el cambio documental mínimo que esa guía permita sobre el proyecto). Es un cambio hecho por la herramienta vía MCP, verificable en el proyecto, sin tocar código del APK por esa vía.
- **Dónde se guardará la evidencia:** carpeta `evidencia/` de este repo, con nombres previstos `evidencia/01_opencode_conectado_think4ever.png` y `evidencia/02_cambio_mcp_think4ever.png` (ver `evidencia/README_EVIDENCIA_MCP_THINK4EVER.md`). Regla: ninguna captura puede mostrar el token ni claves; si la conexión lo exhibe, se recorta/tapa antes de guardar.
- **Lo que NO cuenta:** el servidor MCP interno de fuentes de §4 (`mcp/fuentes_bogota_mcp.py`) es funcionalidad de la app; crear/agregar un servidor MCP en el código del proyecto no cumple este criterio y nunca se presenta como tal.

## 13. Webapp PWA para T4E (corrección del propietario, 2026-12-12)

Primer inconveniente detectado en Think4Ever: debía ser una **webapp que se acondicionara a una app**, no una app sin webpage; el APK solo no basta para T4E. Nuevo orden de entregables: **(1) webapp PWA en T4E, (2) APK compañero**.

- **Qué se construyó:** PWA estática **sin build** en `webapp/` (HTML/CSS/JS vanilla, sin frameworks ni fuentes externas, español, mobile-first, tema oscuro coherente con XAUGUST AI): `index.html` con `manifest.webmanifest` (instalable/A2HS, iconos 192/512), `sw.js` (service worker de shell, cache solo de estáticos propios; nunca intercepta POST ni orígenes externos), `css/styles.css` y `js/fuentes.js` + `js/app.js`. E **`index.html` en la raíz del repo** con meta-refresh + enlace a `webapp/`, por si el panel importa la raíz. Detalle de uso: `docs/T4E_WEBAPP.md`.
- **Funcionamiento honesto:** caso demo ficticio SISBÉN ya establecido; entrada por texto; búsqueda en el registro embebido (mismo contenido que `mcp/fuentes_bogota.json`: título, entidad, URL oficial, checklist y paso siguiente); respuesta con patrón *problema → documentos/pasos desde la fuente citada → siguiente paso verificable*, con citas `[id · verif. fecha]` y **validador visible** (NO VERIFICADO si algo no viene de una fuente usada). Sin diagnósticos médicos ni datos personales reales.
- **Modo http-remoto:** campo de endpoint en la propia webapp guardado **solo en `localStorage` del navegador** (nunca en el repo), Bearer opcional solo si el usuario lo pega (sin key por defecto). Si está configurado, POST JSON-RPC `tools/call` con `id: 1` a `buscar_fuentes` y `obtener_fuente`, con registro visible de la llamada. Sin endpoint o sin respuesta válida, la tarea queda en cola local con el **motivo exacto en pantalla** y el resultado determinista se etiqueta **organización local (NO IA generativa)**.
- **Segundo plano web:** cola persistente en `localStorage`, reintento al volver `online`/visible, notificaciones del navegador solo con permiso explícito del usuario. Documentado en la propia web: **no es un ForegroundService Android** y no promete trabajo garantizado con la pestaña cerrada; el APK conserva esa capacidad.
- **Pruebas de esta corrida (salidas reales):** `node --check` OK sobre `fuentes.js`/`app.js`/`sw.js`/test; `node webapp/tests/fuentes.test.js` **OK** (4 fuentes, demo encuentra `sisben-sdp-metodologia-4` primero en empate de registro, respuesta citada VERIFICADO, afirmación sin cita NO VERIFICADO, cita no usada NO VERIFICADO); servidor estático local breve (`python -m http.server`) con **HTTP 200 en `/`, `/webapp/`, `/webapp/index.html`, manifest, sw, CSS, ambos JS e iconos 192/512**. No se afirma UI visual sin haberla levantado por HTTP: quedó servida y comprobada por rutas; la inspección visual en navegador/panel sigue pendiente (abajo).
- **Android no se tocó** salvo documentación: no hizo falta recompilar el APK (§7 sigue vigente tal cual).
- **Relación con §12:** el endpoint MCP de fuentes de esta webapp **no sustituye** la evidencia MCP de Think4Ever (herramienta + token); esa sigue pendiente de la guía/reglamento, sin cambios por esta sección.
- **Pendientes exactos:** (a) importar/abrir en el **panel T4E real** del propietario y confirmar detección como webapp acondicionable, (b) instalar con A2HS en Android real (Chrome) y recorrer la demo ahí, (c) pegar el endpoint que el panel genere y comprobar el modo http-remoto contra ese endpoint real.

