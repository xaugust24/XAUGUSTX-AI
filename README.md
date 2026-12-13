# XAUGUSTX AI — Android local-first (GGUF offline)

> **Orden de entregables (corrección T4E, ítem 30):** **1) Webapp PWA en Think4Ever** (`webapp/`, ver §11 y `docs/T4E_WEBAPP.md`) — la que se acondiciona a app en el celular (A2HS); **2) APK Android compañero** (opcional, conserva chat local GGUF, voz y servicio en segundo plano real). El APK solo no basta como entrega principal para T4E.

App Android que descarga (solo desde fuentes oficiales fijadas y solo tras accion
expresa del usuario), importa, administra, selecciona y ejecuta modelos GGUF
**localmente y sin internet**: tras instalar un modelo, el chat funciona offline
y las conversaciones nunca salen del dispositivo.

- **Nombre oficial:** XAUGUSTX AI
- **Package:** `com.xaugustx.ai`
- **Plataforma:** Android (minSdk 26, target/compileSdk 35)
- **Proyecto:** `C:\Users\HP\xaugustx-ai` (este directorio)
- Sin relacion con MediLink LSP (no se reutilizan sus repositorios, credenciales ni arquitectura).

> **Estado honesto (se actualiza con cada build):** ver seccion
> "Verificado / no verificado / bloqueos" al final. Nada se afirma sin haberlo
> ejecutado en esta maquina.

---

## 1. Origen del proyecto (Fase 1 — auditoria)

Busqueda del ZIP del "proyecto inicial" realizada el 2026-12-11 en:

- `C:\Users\HP` (incl. nivel superior), `C:\Users\HP\Downloads`,
  `C:\Users\HP\.orca\bots\sol`, `%TEMP%` y `%TEMP%\opencode`.

Resultado: **no existe** ningun ZIP de proyecto XAUGUSTX/AI en esas rutas.
Lo unico coincidente por nombre fue `%TEMP%\opencode\xaugustx-spec.txt`
(una copia de texto del propio encargo, no codigo). Por tanto **no se ha
auditado ningun ZIP**: el proyecto se creo **desde cero** en
`C:\Users\HP\xaugustx-ai` y este README lo documenta.

Tampoco existia `C:\Users\HP\xaugustx-ai` previamente. No se inicializo git
(siguiendo la instruccion del encargo).

## 2. Arquitectura

```
app/src/main/java/com/xaugustx/ai/
  MainActivity.kt          Activity Compose + navegacion por pestanas + callbacks de red
  ui/AppState.kt           Estado unico: modelos, descarga, chat, historial, ajustes
  ui/MsnTheme.kt           Tema visual MSN 2003/XP Luna + componentes (titulo, presencia, botones glosados, tarjetas, taskbar)
  ui/ChatScreen.kt         Chat (modelo activo, motor, online/offline, streaming, detener)
  ui/ModelsScreen.kt       Dispositivo + instalados + catalogo oficial + importar SAF
  ui/MoreScreens.kt        Descargas, Historial, Configuracion, Privacidad/Seguridad
  data/ModelCatalog.kt     Catalogo fijado Qwen (URLs + SHA-256 + tamanos) y evaluados
  data/ModelStore.kt       files/models/: listar, importar (SAF), registrar autodetectados, metadatos, borrar, ChatML
  data/GgufDiscovery.kt    Decisiones puras de autodeteccion/dedup/verificacion vs catalogo (testeable en JVM)
  data/GgufScanner.kt      Fuentes Android: carpetas propias de la app + MediaStore.Files %.gguf
  data/GgufTransfer.kt     Mover/copiar seguro a files/models (.part + SHA verificado antes de borrar el origen; testeable en JVM)
  data/Compatibility.kt    Evaluacion RAM/almacenamiento (logica pura, testeable)
  data/DeviceInfo.kt       RAM total/disponible, espacio libre, ABI, nucleos
  data/HistoryStore.kt     Historial JSON local (files/history.json)
  data/SettingsStore.kt    Ajustes en SharedPreferences privadas
  engine/InferenceEngine.kt      Interfaz comun de motor (sin respuestas simuladas)
  engine/LlamaCppEngine.kt       Motor llama.cpp via JNI (libxaugustx_llama.so)
  engine/LiteRtLmEngine.kt       LiteRT-LM: pendiente explicito, NO disponible (error claro)
  voice/VoiceEngine.kt           Voz offline del sistema Android: TTS espanol + dictado (STT)
  net/ModelDownloader.kt         Descarga HTTPS .part + verificacion SHA-256 antes de usar
app/src/main/cpp/
  xaugustx_jni.cpp         Puente JNI contra include/llama.h de llama.cpp v1.1.1
  CMakeLists.txt           Compila llama.cpp (solo libreria) + libxaugustx_llama.so
third_party/llama.cpp/     llama.cpp v1.1.1 fijado (ver third_party/README_LLAMA_CPP.md)
```

### Decisiones tecnicas

| Decision | Valor | Motivo |
|---|---|---|
| Lenguaje/UI | Kotlin + Jetpack Compose (Material3) | Toolchain JDK 21 + AGP 8.7.3 lo permite; sin necesidad de Views degradadas |
| Tema visual (v1.1.0) | Estetica MSN Messenger 2003 / Windows XP Luna en `ui/MsnTheme.kt`: barra de titulo azul degradada, superficies claras azul-grisaceas, botones glosados, taskbar inferior estilo XP, presencia junto al modelo, historial con nicks coloreados. Fuente sans del sistema Android (sustituto de Tahoma disponible sin descargar/incrustar fuentes) | Solo capa de presentacion: mismas pantallas, acciones, permisos y logica que v1.0.0; el tema claro se aplica con `lightColorScheme` y componentes propios |
| Autodeteccion GGUF (v1.2.0) | Al arrancar (sin prompt) y con el boton "Buscar GGUF en el dispositivo" de Biblioteca: carpetas propias (`files/models` + `getExternalFilesDir`) + MediaStore.Files `%.gguf`; cada hallazgo se registra con SHA-256 y se deduplica por SHA/ruta; si SHA+tamano coinciden con el catalogo queda verificado sin descargar, si no como importado no verificado; lo externo se copia a `files/models` (original intacto) | "Buscar solito" lo ya presente en el equipo sin pedir otra descarga; el permiso `READ_EXTERNAL_STORAGE` (maxSdk 32) solo se pide en API<=32 al pulsar buscar, nunca `MANAGE_EXTERNAL_STORAGE` |
| Menu lateral (v1.2.0) | Panel MSN 2003 a la izquierda (drawer con boton ☰ en la barra de titulo en movil <600 dp; fijo en pantallas anchas) con acceso a las 6 pantallas, cabecera de contacto/presencia y acceso rapido a Normal/Amigo/Psicologo | Sustituye a la taskbar inferior como navegacion principal; los controles del chat siguen en la caja de escritura |
| Mover vs copiar GGUF (v1.3.0) | Ajuste persistido "Mover (borrar original) / Copiar (conservar original)", **por defecto Mover**. En ambos casos: copia a `.part` con SHA-256 durante la copia, verificacion de tamano+SHA destino == origen (y vs catalogo si aplica), renombre solo tras verificar; el original solo se borra tras el renombre y si el borrado por origen tiene exito | Evita duplicar 2,5 GB por defecto sin arriesgar el original: si algo falla queda el original intacto, sin `.part` y con aviso en UI |
| Tema Vista Dark MSN (v1.3.0) | Segundo tema opcional (selector en Configuracion al guardar + acceso rapido en el menu lateral al instante, persistido en los ajustes existentes): Aero oscuro azul-negro con acentos cian/azul electrico, botones glosados oscuros, texto claro. MSN 2003 sigue siendo el tema si nunca se eligio | Conmutacion en vivo sin reiniciar via `MsnPalette`/`LocalMsnPalette`; contraste de texto normal >=4.5:1 verificado por tests en ambas paletas |
| Gradle / AGP / Kotlin | 8.9 / 8.7.3 / 2.0.21 (fijados) | Compatibles con JDK 21 y compileSdk 35 instalable |
| Compose BOM | 2024.10.01 | Linea estable con Kotlin 2.0.21 |
| Navegacion | Estado por pestana (sin libreria Navigation) | Menos dependencias, alcance cerrado |
| Persistencia | Archivos JSON + SharedPreferences (sin Room) | Historial local simple y auditable; cero telemetria |
| Descarga | `HttpURLConnection` propio (sin OkHttp/Glide/etc.) | Superficie de red minima y revisable; validacion manual de hosts/redirects |
| Motor GGUF | llama.cpp **v1.1.1** commit `1579b02545274244eb159d204218d8dfab37baf0`, JNI/NDK, CPU | Unica ruta real verificable en este encargo; ver seccion 4 |
| LiteRT-LM | Interfaz presente, engine **no disponible** | Sin artefactos verificables compatibles; jamas se simula su salida |
| Modos de chat | Normal / Amigo / Psicologo (apoyo emocional), prompt por modo editable, historial etiquetado por modo | Amigo: cercano sin afirmar ser humano. Psicologo: limites visibles (no colegiado, sin diagnosticos/consejo medico, derivacion + guia de crisis si hay riesgo) |
| Voz offline | TTS del sistema Android en espanol (Escuchar) + dictado SpeechRecognizer con `EXTRA_PREFER_OFFLINE` (Dictar) | Real del sistema, sin telemetria; si no esta disponible se deshabilita con explicacion. Whisper.cpp NO integrado (ver §4) |
| ABIs nativas | `arm64-v8a`, `x86_64` | Dispositivos reales + emulador x86_64 |
| Firma release | Keystore existente del propietario (`%TEMP%\ados-apk-orig\android\my-release-key.jks`, alias `adosmanos`) leida **fuera** del proyecto; nunca contrasenas en el codigo | Ver `app/build.gradle.kts` (`signingFile()`); la salida va a Downloads |

### Flujo de un modelo

0. **Autodeteccion (v1.2.0):** al arrancar y con "Buscar GGUF en el dispositivo"
   en Biblioteca se escanean las carpetas propias de la app y MediaStore
   (`%.gguf`). Cada .gguf hallado obtiene su SHA-256 y se deduplica contra lo
   ya instalado (por SHA o por ruta ya registrada con ese SHA); lo externo
   entra en `files/models` segun el ajuste persistido mover/copiar (por
   defecto **Mover**: `.part` + SHA-256 durante la copia, verificacion de
   tamano/SHA y solo entonces renombre y borrado del origen; si el sistema
   no deja borrarlo quedan copia verificada + original, con aviso). Si
   SHA+tamano coinciden con una entrada fijada del catalogo, el
   modelo queda **verificado y usable/solicitable como activo sin descarga**
   (la entrada del catalogo ya no ofrece flujo de descarga porque consta
   instalada y verificada); si no coincide, queda como importado **no**
   verificado, nunca fingiendo verificacion. El importador SAF sigue como
   respaldo manual para todo lo que el almacenamiento con ambito no deja ver.
1. **Descarga** (solo si el usuario pulsa el boton, hay red y espacio):
   HTTPS a la URL fijada del catalogo → archivo `.part` en `files/models/` →
   verificacion de tamano exacto y SHA-256 → renombrado a `.gguf` + metadato
   JSON lateral (`verified=true`). Si el SHA no coincide, el `.part` se borra.
2. **Importacion local (SAF):** el usuario elige un `.gguf` con el selector del
   sistema; la app copia el archivo a su carpeta privada, calcula su SHA-256 y
   lo registra como *importado* (origen **no** certificado por la app).
3. **Compatibilidad:** antes de cargar se estima la RAM necesaria
   (pesos + ~20 % de overhead + KV segun contexto). Si el estimado supera la
   RAM **total**, la carga se bloquea con mensaje claro; si la disponible es
   baja, se avisa. Tambien se comprueba ABI y espacio libre.
4. **Inferencia:** `LlamaCppEngine` carga el GGUF en llama.cpp; el prompt se
   formatea en ChatML de Qwen (`ChatTemplate`), se tokeniza con el vocabulario
   del propio modelo y se genera en streaming token a token hasta `maxNewTokens`
   o token de fin, con boton Detener real (`nativeStop`).
5. **Historial:** cada conversacion se guarda en `files/history.json` y puede
   reabrirse/borrarse; borrado total disponible. `android:allowBackup="false"`.

## 3. Catalogo de modelos (fuentes fijadas + SHA-256)

SHA-256 obtenidos el 2026-12-11 desde la cabecera `X-Linked-ETag` (OID LFS) de
peticiones **HEAD** a `https://huggingface.co/<repo>/resolve/main/<archivo>` —
es decir, **sin descargar ningun modelo de varios GB**. La app recalcula el
hash del archivo descargado y lo compara antes de usarlo.

| Entrada | Repo oficial | Archivo(s) | Tamano | SHA-256 (resumen) | Licencia |
|---|---|---|---:|---|---|
| **Qwen3 4B Q4_K_M (inicial recomendado)** | `Qwen/Qwen3-4B-GGUF` @ `bc64014…` | `Qwen3-4B-Q4_K_M.gguf` | 2.497.280.256 | `7485fe6f…fdf5` | Apache-2.0 |
| Qwen3 4B Q5_K_M | id. | `Qwen3-4B-Q5_K_M.gguf` | 2.889.513.184 | `aca59686…e6533f` | Apache-2.0 |
| Qwen3 4B Q8_0 | id. | `Qwen3-4B-Q8_0.gguf` | 4.280.404.704 | `8c2f07f2…3300` | Apache-2.0 |
| Qwen2.5 7B Instruct Q4_K_M (2 partes) | `Qwen/Qwen2.5-7B-Instruct-GGUF` @ `bb5d59e…` | `…q4_k_m-00001-of-00002.gguf` + `…-00002-of-00002.gguf` | 3.993.201.344 + 689.872.288 | `dfce12e3…90580db` / `539cf93f…3d72a` | Apache-2.0 |
| Qwen2.5 3B Instruct Q4_K_M | `Qwen/Qwen2.5-3B-Instruct-GGUF` @ `7dabda4…` | `qwen2.5-3b-instruct-q4_k_m.gguf` | 2.104.932.768 | `626b4a66…5c62d` | Segun tarjeta: other |
| Qwen2.5 1.5B Instruct Q4_K_M | `Qwen/Qwen2.5-1.5B-Instruct-GGUF` @ `91cad51…` | `qwen2.5-1.5b-instruct-q4_k_m.gguf` | 1.117.320.736 | `6a1a2eb6…409e9407e` | Apache-2.0 |

Valores completos: `data/ModelCatalog.kt` (fuente unica de verdad en la app).

### Evaluacion del catalogo del propietario (`ollama list`)

| Candidato Ollama | Valoracion real para Android en esta app |
|---|---|
| `qwen3:4b` (2,5 GB) | **Recomendado primero.** Equivale en clase a Qwen3 4B Q4_K_M oficial (2,497 GB). Un solo archivo, Apache-2.0, ChatML Qwen. RAM recomendada >=6 GB. |
| `qwen2.5:7b` (4,7 GB) | Catalogo (descargable en 2 partes, SHA por parte). Exige >=8 GB de RAM recomendados; GGUF dividido cargado por llama.cpp desde la 1ª parte si ambas estan juntas. |
| `deepseek-r1:8b` (5,2 GB) | **No ofrecido como descarga.** El repo oficial comprobado `deepseek-ai/DeepSeek-R1-Distill-Qwen-7B` no publica `.gguf` (listado HF sin GGUF); el tamano Ollama no identifica un archivo oficial. No se inventa fuente de terceros. Solo importacion SAF. |
| `gemma:2b` (1,7 GB) | **No ofrecido como descarga.** `google/gemma-2-2b-it` es gated/manual y no publica `.gguf`; exige aceptar condiciones/token de Google. Solo importacion SAF. |
| `mi_amigo:latest` (4,7 GB, personalizado) | **No ofrecido.** Sin repo/licencia publicos identificables; procedencia no verificable. Solo importacion SAF si el propietario aporta el `.gguf` (la app registra su SHA, no certifica origen). |

**No se descargo ningun modelo en esta corrida** (sin autorizacion expresa de
descarga de varios GB). El catalogo queda listo: una pulsacion en Biblioteca
descarga y verifica el archivo fijado.

## 4. Motor de inferencia

- **llama.cpp real:** subproyecto fijado en `third_party/llama.cpp`
  (v1.1.1), compilado con NDK/CMake a `libxaugustx_llama.so`
  (arm64-v8a + x86_64) enlazando la libreria `llama`. `xaugustx_jni.cpp` usa la
  API publica de esa version (`llama_model_load_from_file`,
  `llama_init_from_model`, `llama_tokenize`, `llama_decode`,
  `llama_sampler_*`, `llama_token_to_piece`, `llama_vocab_is_eog`).
  Nota: en v1.1.1 `llama_batch_get_one`/`llama_decode` estan marcados
  *deprecated* en favor de `llama_batch_ext`/`llama_process`, pero siguen
  presentes; el JNI los usa de forma contenida y documentada.
- **Limitacion del formato de chat:** la app formatea el prompt en ChatML
  (Qwen2.5/Qwen3). Un GGUF importado de otra familia con otra plantilla puede
  comportarse mal; esto esta documentado y no se fingen respuestas.
- **LiteRT-LM:** solo interfaz + estado *no disponible* con motivo. Pendiente
  explicito: no hay ruta verificada y compatible (runtime/artefactos) en esta
  maquina para afirmar inferencia LiteRT-LM.

### Modos de conversacion y voz (ampliacion)

- **Selector en el chat:** Normal / Amigo / Psicologo. Cada modo usa su prompt
  de sistema local (`data/ConversationMode.kt`, editable por separado en
  Configuracion) y el historial se guarda etiquetado por modo (`mode` en
  `history.json`; al abrir una conversacion se restaura su modo). Cambiar de
  modo con una conversacion en curso la guarda y empieza una nueva.
- **Modo Amigo:** tono cercano y calido; prohibido en su prompt afirmar ser
  humano (debe decir que es un programa de IA local si se le pregunta).
- **Modo Psicologo (apoyo emocional):** limites visibles siempre en la UI de
  ese modo: **no es un psicologo colegiado**, escucha activa/apoyo basico,
  sin diagnosticos ni consejo medico/clinico, derivacion a profesionales.
  Un detector local de senales de riesgo en el texto del usuario muestra la
  **guia de crisis** (emergencias locales —en Colombia 123—, persona de
  confianza, urgencias; la app no puede llamar por el usuario). El detector es
  conservador y no diagnostico (ver `CrisisSignals`).
- **Voz offline real (integrada, via sistema Android):**
  - *Lectura (TTS):* boton **Escuchar** por respuesta usa `TextToSpeech` del
    sistema con locale espanol (es-ES/es). Si no hay datos de voz espanol, el
    boton aparece deshabilitado con el motivo exacto.
  - *Dictado (STT):* boton **Dictar** usa `SpeechRecognizer` del sistema con
    `EXTRA_PREFER_OFFLINE=true`. El permiso `RECORD_AUDIO` se pide **solo al
    pulsar Dictar**. Si el equipo no ofrece reconocedor, queda deshabilitado
    con explicacion. **Limite honesto:** algunos fabricantes pueden ignorar
    `EXTRA_PREFER_OFFLINE` y usar su servicio en red; por eso la prueba real
    offline del dictado requiere dispositivo (pendiente §7) y los errores del
    reconocedor se muestran tal cual, nunca se simulan.
  - *whisper.cpp:* evaluado y **no integrado** en esta entrega: anadir su NDK
    (+ modelo de voz de cientos de MB con autorizacion expresa, como los LLM)
    pondria en riesgo el build sin aportar nada verificable hoy. La interfaz
    `VoiceEngine` queda preparada para una futura `WhisperCppEngine`.

## 5. Uso

1. Instala el APK (ver entrega / Downloads).
2. **Biblioteca:** revisa la compatibilidad mostrada (RAM, espacio, ABI).
   Pulsa **"Buscar GGUF en el dispositivo"** para autodetectar lo que ya este
   en el equipo (sin volver a descargar; en API<=32 pedira
   `READ_EXTERNAL_STORAGE` solo para esa consulta), o descarga Qwen3 4B
   Q4_K_M (necesita internet solo aqui) o importa un `.gguf` con el selector
   del sistema (SAF) si la autodeteccion no lo ve (scoped storage).
3. Pulsa **Cargar**. Si la estimacion de RAM supera la del dispositivo, la app
   lo bloquea con el motivo (no intentes forzar modelos imposibles).
4. **Chat:** elige modo (Normal/Amigo/Psicologo), escribe o **dicta** (microfono
   solo al pulsar Dictar) y pulsa Enviar. Puedes **escuchar** cada respuesta
   (boton Escuchar, TTS del sistema en espanol) y detener la generacion o la voz.
   Sin red, el chat sigue funcionando con el modelo ya instalado.
5. **Historial:** reabre o borra conversaciones (solo locales).
   **Descargas:** progreso, estado y cancelacion.
   **Ajustes:** tema (MSN 2003 / Vista Dark MSN), al encontrar un GGUF
   (Mover/Copiar), prompt del sistema, contexto, tokens, temperatura, hilos,
   descargas en red de pago. **Privacidad:** resumen de permisos/red/motores.

## 6. Seguridad (resumen; detalle en SECURITY_AUDIT.md)

- Prohibido y ausente: acceso a wallets/claves/semillas, telemetria, enviar
  conversaciones fuera, ejecutar comandos arbitrarios o codigo remoto,
  ejecutar scripts de repos de modelos, `trust_remote_code`, conexiones
  ocultas en segundo plano.
- Unico componente con red: `ModelDownloader` (HTTPS a URLs **fijadas** del
  catalogo, hosts validados, SHA-256 obligatorio antes de usar el archivo).
- `INTERNET` (descargas) + `ACCESS_NETWORK_STATE`
  (online/offline) + `RECORD_AUDIO` (solo al pulsar Dictar; en tiempo de ejecucion)
  + `READ_EXTERNAL_STORAGE` con `maxSdkVersion=32` (solo API<=32 y solo al
  pulsar "Buscar GGUF", para la consulta MediaStore de .gguf; denegado =
  busqueda degradada a carpetas propias + SAF; nunca `MANAGE_EXTERNAL_STORAGE`).
- `usesCleartextTraffic=false`, `allowBackup=false`.

## 7. Verificado / no verificado / bloqueos

> Se rellena con evidencia real de esta maquina al cerrar cada fase.
> Mientras un punto no tenga salida de comando/build que lo respalde,
> se lista como **no verificado**, nunca como hecho.

- [x] Fase 1: ZIP inicial **inexistente** (busqueda documentada en §1).
- [x] SHA-256 y tamanos del catalogo Qwen verificados via HEAD a HF (2026-12-11).
- [x] Build base Android (Gradle/JDK 21/compileSdk 35): `compileDebugKotlin` OK.
- [x] Tests unitarios: `:app:testDebugUnitTest` 17/17 OK (2026-12-11).
- [x] Build nativo llama.cpp: `:app:assembleRelease` BUILD SUCCESSFUL; el APK contiene
      `libllama.so`/`libggml*.so`/`libxaugustx_llama.so` para arm64-v8a y x86_64.
- [x] APK/AAB release firmados en Downloads: APK 23.927.833 bytes (04:33:09),
      AAB 19.968.935 bytes (04:33:34); `apksigner verify` = Verifies (v2);
      SHA-256 en `INFORME_ENTREGA.md`. `lintVitalRelease` paso en el build.
- [x] **Rediseño MSN 2003 (v1.1.0, versionCode 2):** `:app:testDebugUnitTest`
      17/17 OK, `:app:lintVitalRelease` OK, `:app:assembleRelease` +
      `:app:bundleRelease` OK y `apksigner verify` = Verifies (v2, 1 signer)
      sobre los artefactos 1.1.0 de Downloads (ver §8 e `INFORME_ENTREGA.md`).
      Permisos sin cambio (`INTERNET`, `ACCESS_NETWORK_STATE`,
      `RECORD_AUDIO` + permiso interno de AndroidX, como en v1.0.0).
      **Sin captura de UI:** en esta maquina el SDK no trae paquete de
      emulador y `adb devices` no lista ningun dispositivo; la UI 1.1.0
      esta verificada por compilacion/tests, **no** por ejecucion visual
      en Android (no se promete prueba en dispositivo).
- [x] **Autodeteccion GGUF + menu lateral (v1.2.0, versionCode 3):**
      `:app:testDebugUnitTest` 26/26 OK (17 previos + 9 nuevos de
      `GgufDiscovery`: verificado vs catalogo, dedup por SHA/ruta/lote,
      permiso solo API<=32), `:app:lintVitalRelease` OK,
      `:app:assembleRelease` + `:app:bundleRelease` OK, `apksigner verify`
      = Verifies (v2, 1 signer); `aapt2 dump badging` muestra
      `READ_EXTERNAL_STORAGE maxSdkVersion='32'` y ningun
      `MANAGE_EXTERNAL_STORAGE` (ver §9). **Compilado pero NO ejecutado en
      Android** (sin emulador ni dispositivos aqui): autodeteccion y drawer
      pendientes de prueba real.
- [x] **Mover-en-vez-de-copiar + tema Vista Dark (v1.3.0, versionCode 4):**
      `:app:testDebugUnitTest` 35/35 OK (26 previos + 6 de semantica mover
      con fakes/directorios temporales + 3 de tema/persistencia/contraste),
      `:app:lintVitalRelease` OK, `:app:assembleRelease` +
      `:app:bundleRelease` OK, `apksigner verify` = Verifies (v2, 1 signer);
      permisos sin cambios vs 1.2.0 (ver §10). **Compilado pero NO ejecutado
      en Android:** el borrado real del original (incl. confirmaciones del
      sistema), el tema en vivo y la prueba offline/TTS/STT/Psicologo
      pendientes de dispositivo real.
- [ ] **Pendiente exacto:** prueba de conversacion real en dispositivo
      Android con el Qwen ya descargado. El modelo inicial
      `Qwen3-4B-Q4_K_M.gguf` (2.497.280.256 bytes, SHA-256
      `7485fe6f…fdf5`) ya se descargo en PC el 2026-12-11 con autorizacion
      expresa, se verifico tamano+SHA y paso un smoke test de inferencia
      real en PC (detalle en `INFORME_ENTREGA.md`); sigue **sin verificar
      en Android**: instalar el APK 1.3.0, copiar el .gguf al telefono y
      comprobar que la autodeteccion lo deja en Biblioteca verificado sin
      descargar otra vez y que al **moverlo** (ajuste por defecto) el
      original solo desaparece tras la copia verificada —o queda conservado
      con aviso si el sistema lo deniega— (o importarlo por SAF / descargarlo
      desde la app), abrir el menu lateral, alternar el tema Vista Dark MSN,
      cargarlo y conversar offline (la app se niega a simular respuestas sin
      modelo).
- [ ] **Pendiente exacto:** LiteRT-LM (sin ruta verificable integrada; interfaz con error claro, nunca simulado).
- [ ] **Pendiente exacto:** prueba en emulador aqui: `emulator -accel-check`
      reporto "hypervisor driver is not installed" y la system-image x86_64
      presente en otro SDK esta incompleta (solo `.installer`). Instalar
      hypervisor + imagen completa antes de verificar en emulador.
- [ ] **Pendiente exacto:** escaneo SBOM/OWASP de dependencias (no ejecutado;
      grafo runtime revisado con `:app:dependencies`; ver SECURITY_AUDIT.md).
- [ ] **Pendiente exacto (ampliacion de voz/modos):** prueba en dispositivo real
      de (a) TTS espanol offline, (b) dictado sin red —algunos OEM ignoran
      `EXTRA_PREFER_OFFLINE`— y (c) comportamiento del modo Psicologo con
      textos de riesgo reales. Los tests unitarios cubren prompts/limites y el
      detector de crisis en JVM; la voz y la inferencia solo se pueden cerrar
      en dispositivo.

## 8. Rediseno MSN Messenger 2003 (v1.1.0, 2026-12-11)

Solo cambia la presentacion (`ui/MsnTheme.kt` + reaplicacion en las pantallas
existentes y en `res/values/themes.xml`). **No cambia nada funcional:**
mismos `AppState`/motor/descarga/historial/ajustes/voz, mismas acciones con
los mismos textos en espanol, mismo selector Normal/Amigo/Psicologo con sus
avisos y guia de crisis, mismo progreso de descarga y mismos permisos. Sin
dependencias nuevas, sin telemetria y sin red nueva.

Que cambia visualmente:

- **Ventana XP/Messenger:** barra de titulo superior azul degradada clasica
  (`XAUGUSTX AI :-)` + modelo activo + punto de presencia) en todas las
  pantallas; fondo de ventana claro azul-grisaceo tambien en `themes.xml`
  (arranque sin flash oscuro). Los glifos de ventana `_`, cuadrado y `X` de
  la barra de titulo son **puramente visuales**: no clicables, no enfocables
  y ocultos a lectores de pantalla; no ejecutan ninguna accion.
- **Presencia estilo MSN:** punto verde = modelo local listo ("Listo
  local"), gris = cargando o sin modelo ("Sin modelo"); el significado va
  siempre tambien en texto, nunca solo en el color. En el chat, cabecera de
  "contacto" con avatar `:-)`, nombre del modelo, presencia y linea de
  motor/red/modo.
- **Botones glosados de epoca** (`MsnGlossButton`): degradados verticales
  azul/blanco (y rojo para acciones destructivas como borrar), borde oscuro,
  altura minima tactil de 48 dp, en chat (enviar/dictar/detener/nuevo),
  Biblioteca, Descargas, Historial, Ajustes y avisos de crisis.
- **Historial de chat tipo MSN:** panel blanco con mensajes como lineas
  "Tu dice:" (verde, alineado a la derecha, azul palido) y "XAUGUSTX AI
  dice:" (azul, a la izquierda), con modo/modelo en pequeno y los botones
  Escuchar/Detener voz reales dentro de cada respuesta.
- **Navegacion tipo taskbar XP:** la antigua barra inferior Material se
  sustituye por una taskbar azul degradada con pestanas glosadas
  (Chat `:-)`, Modelos, Descargas, Historial, Ajustes, Privacidad) que
  abren exactamente las mismas pantallas.
- Pantallas adaptadas: **Chat, Biblioteca/selector de modelos, Descargas,
  Historial, Configuracion y Privacidad/Seguridad**, con tarjetas de bordes
  XP (`MsnCard`), titulos en azul oscuro y campos de texto con fondo blanco
  de ventana. La fuente es la sans del sistema (lo mas parecido a Tahoma
  disponible en Android sin descargar fuentes; la app sigue offline).

Artefactos v1.1.0 en Downloads (firmados con la misma keystore del
propietario, leida fuera del proyecto; sin contrasenas impresas):

| Artefacto | Tamano | SHA-256 |
|---|---:|---|
| `XAUGUSTX-AI-1.1.0-release.apk` | 23.944.253 bytes | `1a47e2263db368286c6333326101f2cff9ee901f8d95f93bbac2227839bfbd55` |
| `XAUGUSTX-AI-1.1.0-release.aab` | 19.981.368 bytes | `823ed3f42f656d2c66cea15f7c4bc02c23c42898859da025afdbabfbe735860e` |

Verificado en esta maquina (2026-12-11): `:app:testDebugUnitTest` 17/17 OK,
`:app:lintVitalRelease` OK dentro de `:app:assembleRelease` +
`:app:bundleRelease` (BUILD SUCCESSFUL), `apksigner verify` = Verifies
(v2, 1 signer), `aapt2 dump badging` = `versionCode 2`, `versionName
1.1.0`, permisos identicos a v1.0.0, y el APK conserva las librerias
nativas llama.cpp para arm64-v8a y x86_64. **No verificado:** ejecucion
visual en Android (sin emulador en el SDK y sin dispositivos conectados:
`adb devices` vacio), por lo que no hay captura de la UI 1.1.0; la prueba
en dispositivo real sigue pendiente (ver §7).

## 9. Autodeteccion de GGUF + menu lateral (v1.2.0, 2026-12-11)

### Autodeteccion ("buscar solito", sin otra descarga)

- **Cuando:** al arrancar (en silencio, sin pedir permisos) y al pulsar
  **"Buscar GGUF en el dispositivo"** en Biblioteca (ahi si puede pedir el
  permiso minimo en API<=32; si se deniega, la busqueda sigue con las
  carpetas propias y lo explica en el resumen).
- **Fuentes, sin permisos amplios:** (a) carpetas propias de la app
  (`files/models` y `getExternalFilesDir`, profundidad limitada); (b)
  `MediaStore.Files` del volumen externo con nombre `%.gguf`; (c) el
  importador SAF existente queda como respaldo manual.
- **Registro:** a cada .gguf se le calcula el SHA-256 (en streaming) y se
  deduplica por SHA y por ruta ya registrada (tambien dentro del propio
  lote). Lo externo se copia a `files/models` para que persista, sin borrar
  el original. Si SHA+tamano coinciden con una entrada fijada del catalogo
  (en especial `Qwen3-4B-Q4_K_M.gguf`, 2.497.280.256 bytes,
  `7485fe6f…fdf5`) se marca **verificado** y queda usable/solicitable como
  activo sin descarga ni pantalla de descarga para ese modelo; si no
  coincide, se registra como **importado no verificado** (como el SAF),
  jamas fingiendo verificacion.
- **Limite honesto (scoped storage):** solo se puede autodetectar lo propio
  de la app o lo que MediaStore tenga indexado y accesible. Un .gguf en
  `Download/` no indexado (o denegado el permiso en API<=32, o en API 33+
  sin equivalente granular para .gguf genericos) **no** aparecera solo:
  para eso esta el importador SAF, y la UI de Biblioteca lo dice. No se
  promete deteccion universal ni se pide `MANAGE_EXTERNAL_STORAGE`.

### Menu lateral (side menu)

- En movil (<600 dp): drawer izquierdo estilo MSN 2003 abierto/cerrado con
  el boton ☰ (48 dp) de la barra de titulo; sin gesto de arrastre (no pelea
  con el chat). En pantallas anchas (>=600 dp): panel fijo de 264 dp y la
  barra de titulo no lleva boton de menu (ningun control muerto).
- Cabecera con el contacto: avatar `:-)`, modelo activo, punto de presencia
  (verde = listo local, gris = cargando/sin modelo, siempre con texto) y
  linea motor/modo. Debajo, las seis pantallas (Chat, Biblioteca/Modelos,
  Descargas, Historial, Configuracion, Privacidad/Seguridad) como botones
  glosados y acceso rapido funcional a Normal/Amigo/Psicologo (el mismo
  `selectChatMode` del chat). Enviar/dictar/escuchar siguen en la caja de
  escritura del chat; la navegacion inferior anterior ya no se usa.

### Artefactos y verificacion

| Artefacto | Tamano | SHA-256 |
|---|---:|---|
| `XAUGUSTX-AI-1.2.0-release.apk` | 23.960.693 bytes | `a8e5248857383a8e9d0822eeb5de0cc3aa9eb63b778e3c6357b7bb4917daae58` |
| `XAUGUSTX-AI-1.2.0-release.aab` | 20.001.829 bytes | `34efe703937f5d173d27b4c0d9138c3356878efa33e15aacaf314a0e4568fab6` |

Verificado en esta maquina (2026-12-11): `:app:testDebugUnitTest` **26/26
OK** (17 previos + 9 de `GgufDiscoveryTest`), `:app:lintVitalRelease` OK,
`:app:assembleRelease` + `:app:bundleRelease` BUILD SUCCESSFUL,
`apksigner verify` = Verifies (v2, 1 signer, misma keystore externa),
`aapt2 dump badging` = versionCode 3 / versionName 1.2.0, y permisos reales
del APK: `INTERNET`, `ACCESS_NETWORK_STATE`,
`READ_EXTERNAL_STORAGE maxSdkVersion='32'`, `RECORD_AUDIO` (+ permiso
interno de AndroidX). **No verificado en Android:** sin emulador en el SDK
ni dispositivos conectados (`adb devices` vacio), la autodeteccion y el
drawer quedan compilados y testeados en JVM pero pendientes de prueba real
— copiar el Qwen ya descargado en PC al telefono y comprobar que aparece
en Biblioteca verificado sin descargar otra vez (ver §7).

## 10. Mover en vez de copiar + tema Vista Dark MSN (v1.3.0, 2026-12-11)

### (A) Mover por defecto, copiar si eliges

Al autodetectar o importar (SAF) un GGUF externo, el ajuste persistido de
Configuracion **"Al encontrar un GGUF: Mover (borrar original) / Copiar
(conservar original)"** decide que pasa con el archivo del usuario. Por
defecto: **Mover** (si nunca se eligio nada, mover). La UI indica el
resultado por archivo en el resumen de busqueda/importacion ("movidos",
"copiados", "copia guardada y original conservado (sin permiso para
mover)").

Semantica segura de la transferencia (`data/GgufTransfer.kt`):

1. Se copia a un temporal `.part` **dentro de `files/models`**, calculando
   el SHA-256 mientras se copia.
2. Se verifica el tamano y que el SHA de lo escrito es **identico al SHA
   del origen** (y, si ese SHA corresponde a una entrada fijada del
   catalogo, tambien a ella). Si algo no coincide: se borra el `.part`, el
   **original queda intacto**, el borrador ni se invoca y se explica el
   error en el resumen (ningun modelo queda registrado como verificado por
   una copia mala).
3. Solo tras verificar se renombra `.part` -> `.gguf` y, en modo Mover,
   se intenta borrar el origen segun su procedencia:
   - **Carpetas propias** (privada o externa de la app): borrado directo.
   - **MediaStore:** `DocumentsContract.deleteDocument` sobre la Uri
     capturada en el escaneo (via del sistema). El dialogo de confirmacion
     `createDeleteRequest` (API 30+) requiere flujo con Activity y queda
     **pendiente de cablear/probar en dispositivo real**.
   - **SAF:** `DocumentsContract.deleteDocument` si el grant lo permite.
   Si el sistema deniega el borrado: quedan **copia verificada en la app +
   original intacto** y la UI avisa ("sin permiso para mover"). En modo
   Copiar nunca se intenta borrar. Si el archivo ya esta en
   `files/models`, ni se copia ni se mueve: solo se registra/verifica. La
   deduplicacion por SHA/ruta de v1.2.0 se mantiene intacta. Tampoco hay
   permisos nuevos: nada de `MANAGE_EXTERNAL_STORAGE`.

Limite honesto: mover/borrar de verdad depende del permiso que Android
conceda en cada origen (carpetas propias siempre; MediaStore/SAF segun
grant y OEM). Por eso el diseno es "verificar primero, borrar despues, y
ante la duda conservar": nunca se pierde el original sin copia verificada
previa en destino.

### (B) Tema opcional Vista Dark MSN

- **Como elegirlo:** Configuracion → "Tema visual" → `MSN 2003` /
  `Vista Dark MSN` (se aplica al pulsar Guardar) o acceso rapido en el
  menu lateral (se aplica al instante). Queda persistido en los ajustes
  existentes. Si nunca se eligio, el tema es **MSN 2003** (el historico).
- **Que es:** vidrio oscuro azul-negro tipo Windows Vista/Aero (paneles
  oscuros con brillo superior en botones y barra de titulo), acentos azul
  electrico/cian, botones glosados oscuros (rojo solo en acciones
  destructivas), historial oscuro con nicks coloreados ("Tu dice:" verde
  claro a la derecha, "XAUGUSTX AI dice:" azul claro a la izquierda) y
  presencia verde/gris siempre acompanada de texto legible.
- **Aplicacion:** todas las pantallas (Chat, Biblioteca, Descargas,
  Historial, Configuracion, Privacidad, menu lateral y avisos) mediante
  `MsnPalette` + `LocalMsnPalette` y esquemas Material claro/oscuro
  derivados; conmutacion **en vivo sin reiniciar**. Los ajustes de esta
  version (tema y mover/copiar) se ven en ambos temas.
- **Accesibilidad verificada por tests:** contraste de texto normal
  >= 4.5:1 sobre su fondo en ambas paletas (incluidos degradados de
  botones, nicks, avisos y barra de titulo; el texto deshabilitado queda
  fuera por ser control inactivo, como marca WCAG). Objetivos tactiles
  >= 48 dp donde aplica; ningun boton decorativo sin funcion.

### Artefactos y verificacion

| Artefacto | Tamano | SHA-256 |
|---|---:|---|
| `XAUGUSTX-AI-1.3.0-release.apk` | 23.977.077 bytes | `9f5d5f61b4eb4da610ee5eb295686609a6e71d56c885cd1eab4137f49f93b8ed` |
| `XAUGUSTX-AI-1.3.0-release.aab` | 20.018.690 bytes | `f04d084803e6cfc51b9ba1b0cec284cb492d5da50d8652992a1e9bd1f4671f97` |

Verificado en esta maquina (2026-12-11): `:app:testDebugUnitTest` **35/35
OK** (26 previos + 6 de `GgufTransferTest`: solo borrar tras verificar,
conservar original si el SHA destino difiere, conservar si el borrado
falla, no borrar nunca en modo Copiar, ya-en-destino sin copiar/borrar y
defecto Mover; + 3 de `ThemeSelectionTest`: defecto MSN 2003, persistencia
por nombre y contraste >=4.5:1 de ambas paletas),
`:app:lintVitalRelease` OK, `:app:assembleRelease` + `:app:bundleRelease`
BUILD SUCCESSFUL, `apksigner verify` = Verifies (v2, 1 signer, misma
keystore externa), `aapt2 dump badging` = versionCode 4 / versionName
1.3.0 y permisos **sin cambios** vs 1.2.0. **No verificado en Android:**
sin emulador ni dispositivos aqui, mover/borrar el original (incluidas
confirmaciones del sistema), el tema en vivo en pantalla real y la prueba
offline/TTS/STT/Psicologo quedan pendientes de dispositivo real (ver §7).

## 11. Agente-Oracle en segundo plano (v1.4.0, item 30, 2026-12-12)

Informe completo: `INFORME_ITEM30.md`. Resumen verificado en esta maquina:

- **Pantalla Agente-Oracle** en la misma app: perfil (RAM/almacenamiento/ABI/
  nucleos/bateria/termico), servicio en segundo plano, cola persistente
  (`files/agent_queue.json`), recordatorios locales y resultado con evidencia.
- **ForegroundService visible** iniciado solo por el usuario (notificacion
  permanente, tipo `dataSync`, wakelock parcial con timeout; sin WorkManager
  ni dependencias nuevas), governor honesto de RAM/termico/bateria, y ruta
  por tarea LOCAL/ORACLE (interruptor por tarea OFF por defecto).
- **Oracle solo lectura**: chequeo sin red `sin_configurar` con faltantes +
  firma OCI V1 RSA-SHA256 determinista (portada de AgentHub `oci.py`/
  `check_oracle`, solo lectura) + GET firmado solo con credenciales reales.
  Sin endpoint de inferencia inventado: la tarea ORACLE queda
  pendiente-de-nodo con el motivo exacto.
- **Fuentes Bogota + MCP interno de la app**: registro SISBEN verificado por red el
  2026-12-12 (4 URLs .gov.co HTTP 200) + servidor MCP Python stdio en `mcp/`
  (tools `buscar_fuentes`/`obtener_fuente`, ejercitado en vivo; salida en
  `docs/EVIDENCIA_MCP_ITEM30.jsonl`). En el telefono corre el espejo embebido
  offline o el endpoint HTTPS configurado, con evidencia por tarea. Ojo:
  este MCP interno es funcionalidad de la app y **no** cumple el criterio
  obligatorio de MCP de Think4Ever (conectar OpenCode/Orca con token del
  propietario + dos capturas); ese criterio queda pendiente exacto de la
  guia/token, con impacto 5/10 sin evidencia — ver `INFORME_ITEM30.md` §12
  y `evidencia/`.
- **IA con criterio**: toda respuesta cita `[id · verif. fecha]`; el validador
  local marca NO VERIFICADO lo que no cite fuentes del registro usadas.

Verificado: `:app:testDebugUnitTest` **56/56 OK** (35 + 21 nuevos de
governor/registro/validador/firma OCI/procesador), `:app:assembleRelease` +
`lintVitalRelease` OK, `apksigner verify` = Verifies (v2, 1 signer),
`aapt2` = versionCode 5 / 1.4.0 con los permisos nuevos del servicio
(FOREGROUND_SERVICE/_DATA_SYNC, WAKE_LOCK, POST_NOTIFICATIONS). APK en
Downloads `XAUGUSTX-AI-1.4.0-oracle-background.apk`. **No verificado en
Android** (sin dispositivo ni emulador aqui): el servicio en pantalla real,
el GET OCI con credenciales reales, el nodo MCP remoto y la aceptacion de
APK en T4E quedan como pendientes exactos del informe.

### Webapp T4E (correccion del propietario)

El APK solo no basta para T4E: debe ser una webapp acondicionable a app.
Nueva entrega principal: **webapp PWA estatica sin build en `webapp/`**
(manifest, service worker de shell, iconos, tema oscuro) con la demo Bogota
SISBEN jerarquizada por citas, endpoint MCP opcional guardado solo en el
navegador y resultado local etiquetado honesto si no hay endpoint; mas un
`index.html` en la raiz que redirige a `webapp/` por si el panel importa la
raiz. El APK queda como companero. Verificado por HTTP local (200 en `/`,
`/webapp/`, manifest, sw, css/js, iconos) y test Node de la logica pura;
pendiente exacto: abrirla en el panel T4E real del propietario e instalarla
(A2HS) en Android real. Detalle: `docs/T4E_WEBAPP.md` e
`INFORME_ITEM30.md` §13. Android no se recompilo por esta correccion.
