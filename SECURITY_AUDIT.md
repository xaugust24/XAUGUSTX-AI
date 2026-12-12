# XAUGUSTX AI — Auditoria de seguridad (esta version)

Fecha de auditoria sobre el codigo del proyecto: 2026-12-11.
Alcance: permisos, dependencias, uso de red, tratamiento de modelos/conversaciones
y superficie de ejecucion. Metodo: revision del manifiesto, del grafo de
dependencias declarado en Gradle y del codigo fuente propio (cliente de red,
importador, motor JNI). Lo no ejecutado en dispositivo se marca como tal.

## 1. Prohibiciones del encargo — cumplimiento

| Prohibicion | Estado en el codigo |
|---|---|
| Acceder a wallets/claves/semillas/credenciales | **Ausente.** Ninguna API de keystore de usuario, monederos ni lectura de credenciales. La firma release se lee solo en tiempo de build desde variables de entorno / fichero externo del propietario; la app instalada no contiene ni lee contrasenas. |
| Recopilar archivos personales sin autorizacion | **Ausente.** Sin permisos de almacenamiento. La unica entrada de archivos es el selector del sistema (SAF) iniciado por el usuario en Biblioteca. |
| Enviar conversaciones fuera del dispositivo | **Ausente.** El chat llama solo al motor local llama.cpp. No hay cliente HTTP para mensajes ni URLs de chat en el codigo. |
| Telemetria oculta / analitica / publicidad | **Ausente.** Sin SDKs de analitica/ads/crash reporting. Dependencias solo de AndroidX/Compose/Kotlin (ver §3). |
| Ejecutar comandos arbitrarios ni codigo remoto | **Ausente.** Sin `Runtime.exec`, sin descargas de codigo ejecutable, sin WebView con JS habilitado para contenido remoto. |
| Ejecutar scripts de repos de modelos | **Ausente.** Los repos de modelos se usan solo como origen de binarios `.gguf` (datos), verificados por SHA-256. |
| Cargar codigo ejecutable desde un modelo | **Ausente.** llama.cpp trata el GGUF como pesos/metadatos. No hay carga dinamica derivada del modelo (`trust_remote_code` prohibido y no presente). |
| Conexiones ocultas en segundo plano | **Ausente.** La red solo se abre tras accion expresa de descarga, en primer plano (`ModelDownloader`). Sin jobs/workers de fondo ni polling. |
| `trust_remote_code` | **No existe** en el proyecto (busqueda sobre el arbol propio: solo aparece esta prohibicion documentada). |

## 2. Permisos (AndroidManifest.xml)

| Permiso | Justificacion | Alcance real |
|---|---|---|
| `INTERNET` | Descargar modelos GGUF del catalogo oficial | Solo `ModelDownloader`, solo URLs fijadas del catalogo |
| `ACCESS_NETWORK_STATE` | Mostrar online/offline y proteger redes de pago | Lectura de estado; no envia datos |
| `RECORD_AUDIO` | Dictado por voz solo cuando el usuario pulsa Dictar | Se solicita en tiempo de ejecucion en ese momento (nunca al arrancar); el reconocimiento es del sistema con `EXTRA_PREFER_OFFLINE=true`. Riesgo residual documentado: algunos OEM pueden ignorar la preferencia offline y usar su servicio en red — requiere prueba en dispositivo y no se afirma offline total del STT hasta verificarlo. |

Sin permisos de contactos, ubicacion, camara, telefono, SMS
ni almacenamiento amplio. `android:usesCleartextTraffic="false"`.
`android:allowBackup="false"` (el historial local no entra en backups del SO).

Voz: el TTS lee texto local con el motor del sistema (sin red propia de la app).
El dictado usa el `SpeechRecognizer` del sistema pidiendo modo sin conexion; no
hay coste/telemetria de la app en esa ruta, pero el comportamiento final depende
del servicio de voz del fabricante (ver riesgo en la fila de RECORD_AUDIO).
whisper.cpp no esta integrado en esta version (evaluado; requeriria NDK propio +
modelo de voz autorizado), por lo que no anade superficie en este APK.

## 3. Dependencias (versiones fijadas, sin ruido)

Build-time: Android Gradle Plugin 8.7.3, Kotlin 2.0.21 (+ plugin Compose),
Gradle wrapper 8.9, JDK 21 para compilar.

Runtime (declaradas en `app/build.gradle.kts`):

- `androidx.core:core-ktx:1.13.1`
- `androidx.activity:activity-compose:1.9.3`
- `androidx.compose:compose-bom:2024.10.01` → `ui`, `ui-graphics`, `material3`, `ui-tooling-preview`
- `androidx.lifecycle:lifecycle-runtime-ktx:2.8.6`
- JUnit 4.13.2 solo para tests JVM.

Nativo: llama.cpp v1.1.1 (commit `1579b02545274244eb159d204218d8dfab37baf0`), MIT,
compilado desde `third_party/llama.cpp`; ver `third_party/README_LLAMA_CPP.md`.

No hay librerias de red de terceros: la descarga usa `HttpURLConnection` de la
plataforma, lo que mantiene la superficie auditable en un solo fichero
(`net/ModelDownloader.kt`).

> Evidencia de cierre (2026-12-11): `lintVitalRelease` paso dentro de
> `assembleRelease`; `aapt2 dump permissions` del APK confirma solo
> INTERNET + ACCESS_NETWORK_STATE + RECORD_AUDIO (+ permiso interno
> autogenerado); `apksigner verify` = Verifies (v2). El grafo runtime se
> reviso con `:app:dependencies` (solo AndroidX/Compose/Kotlin, BOM fijado).
> Un escaneo SBOM/OWASP de vulnerabilidades NO se ejecuto en esta corrida:
> queda pendiente exacto, no se afirma en falso.

## 4. Uso de red — inventario completo

Unico componente con red: **`ModelDownloader`**.

- Destinos: URLs HTTPS **exactas** del catalogo (`ModelCatalog.kt`):
  `huggingface.co/Qwen/<repo-GGUF>/resolve/main/<archivo>` y redirecciones
  solo a hosts de la allowlist (`*.huggingface.co` / CDN `us|eu.aws.cdn.hf.co`).
  No existe entrada libre de URL en la UI.
- Verificacion previa al uso: descarga a `<archivo>.part` → tamano exacto →
  SHA-256 calculado == SHA fijado → renombrado a `.gguf`. Cualquier
  divergencia borra el temporal y reporta error; el archivo nunca queda usable.
- Disparador: solo el boton Descargar del usuario. Sin reintentos ocultos:
  si falla o se cancela, el `.part` se descarta.
- Red de pago: si la red es medida y el ajuste está apagado, la descarga se
  rechaza con explicación (verificable en `AppState.downloadEntry`).
- Fuera de esto, la app no abre sockets: chat, historial, ajustes e
  inferencia son 100 % locales.

## 5. Datos en el dispositivo

| Dato | Ubicacion | Red | Backup |
|---|---|---|---|
| Modelos `.gguf` + metadatos `.json` | `files/models/` (interno privado) | Solo descarga entrante verificada / copia SAF | No (`allowBackup=false`) |
| Historial de conversaciones | `files/history.json` | Nunca | No |
| Ajustes | `SharedPreferences` privadas (`xaugustx_settings`) | Nunca | No |

Importacion SAF: se copia el archivo elegido por el usuario a `files/models/`
con nombre saneado (sin rutas) y se calcula su SHA-256; al no provenir del
catalogo se etiqueta *origen no certificado* y `verified=false` en metadato.

## 6. Resultado offline

- Por diseño, tras instalar/verificar un modelo, **toda la inferencia y el
  historial funcionan sin internet** (el motor llama.cpp es local; no hay
  llamadas de red en la ruta de chat).
- **No verificado en dispositivo en esta corrida:** no hay modelo descargado
  (sin autorizacion de descarga de GB) ni emulador instalado en esta maquina,
  por lo que la conversacion real offline queda como comprobacion pendiente
  exacta (ver README §7). La app, en su lugar, muestra un error claro si se
  intenta chatear sin modelo cargado: nunca simula respuestas.

## 7. Riesgos residuales y limites honestos

- Un `.gguf` importado por SAF de procedencia desconocida puede contener
  pesos maliciosos/hostiles para el parser GGUF de llama.cpp (superficie de
  parsing nativo). Mitigacion en esta version: mantener llama.cpp fijado y
  actualizado conscientemente, y preferir el catalogo verificado. No se
  afirma inmunidad del parser.
- El formato de prompt es ChatML (Qwen). GGUFs de otras familias importados
  pueden generar salidas degradadas; no es un fallo de seguridad, pero si de
  correccion funcional (documentado).
- La descarga requiere confiar en TLS de Hugging Face y en los SHA fijados
  en el catalogo en tiempo de compilacion; si un repo publicara un archivo
  nuevo con el mismo nombre, el SHA de la app lo rechazaria (falla cerrada).
- LiteRT-LM no esta integrado: no hay superficie suya que auditar todavia.

## 9. Addendum item 30 (v1.4.0, 2026-12-12) — Agente-Oracle

Informe: `INFORME_ITEM30.md`. Superficie nueva auditada:

- **Permisos nuevos (minimos, ver manifiesto):** `FOREGROUND_SERVICE` +
  `FOREGROUND_SERVICE_DATA_SYNC` (el servicio visible exige tipo declarado en
  Android 14/15), `WAKE_LOCK` (parcial, siempre con timeout de 15 min) y
  `POST_NOTIFICATIONS` (runtime, solo al pulsar Iniciar en API 33+; sin el
  permiso el servicio no se inicia). El servicio es `exported=false` y solo
  arranca por accion del usuario; sin esa accion no hay trabajo en fondo.
- **Red nueva (acotada):** (a) GET OCI firmado **solo lectura** a
  `iaas.{region}.oraclecloud.com/20160918/instances` **solo** si el usuario
  configuro tenancy/user/region/fingerprint y una clave .pem referenciada —
  mismo modelo que AgentHub `check_oracle`; jamas aprovisiona ni modifica;
  (b) POST JSON-RPC tools/call al endpoint MCP **HTTPS solo si el propietario
  lo configuro** (sin endpoint, MCP embebido 100 % offline); (c) las descargas
  de catalogo existentes. **No hay endpoint de inferencia Oracle**: una tarea
  ORACLE queda pendiente-de-nodo sin enviar nada.
- **Clave privada OCI:** se importa por SAF solo como referencia a
  `files/oci_private_key.pem` (privado, sin backup). Nunca se muestra en UI,
  nunca va a logs (los mensajes solo incluyen status/HTTP), nunca al repo.
  Un campo de texto guarda solo rutas/OCIDs/huella/endpoint, no secretos.
- **Datos locales nuevos:** `files/agent_queue.json` (tareas y evidencia MCP —
  contiene la consulta que escribio el propio usuario; sin backup) y
  `files/agent_reminders.json`. Sin telemetria en ninguna ruta.
- **Sin cambios en lo prohibido:** sin `Runtime.exec`, sin codigo remoto
  ejecutable, sin WorkManager, sin dependencias nuevas; `net/` sigue siendo
  el paquete de descargas y `agent/`/`oracle/` solo abren red en los dos
  casos (a)/(b) anteriores, tras accion/configuracion del usuario.

## 10. Comandos de verificacion sugeridos (reproducibles)

```text
gradle :app:testDebugUnitTest
gradle :app:assembleRelease   (con JDK 21 y SDK del README del build)
aapt2 dump permissions app-release.apk
# Inspeccionar que el APK solo trae libxaugustx_llama.so para arm64-v8a/x86_64
# y que no hay endpoints de telemetria en el codigo (net/ es el unico paquete de red).
```
