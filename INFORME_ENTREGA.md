# XAUGUSTX AI — Informe de entrega (2026-12-11)

Worker: orca_session_id:39cfd889-c777-403c-b787-db3903f563e3 · Task: task_eaae8d97d1fa
Proyecto: `C:\Users\HP\xaugustx-ai` (`com.xaugustx.ai`, v1.0.0 inicial — ver actualizacion v1.1.0 abajo, sin git por instruccion)

## Actualizacion v1.1.0 — Rediseno UI estilo MSN Messenger 2003 (2026-12-11)

Worker: orca_session_id:7ffc01c5-06c6-4531-9ead-5e18f236aa94 · Task: task_06a90642e907. Solo capa de presentacion en `app/src/main/java/com/xaugustx/ai/ui/MsnTheme.kt` (nuevo) reaplicada en `MainActivity.kt`, `ui/ChatScreen.kt`, `ui/ModelsScreen.kt`, `ui/MoreScreens.kt` y `res/values/themes.xml`; version subida a **1.1.0 (versionCode 2)** en `app/build.gradle.kts`. **No cambia funcionalmente nada**: misma logica de `AppState`, motor llama.cpp, descarga con verificacion SHA-256, importacion SAF, historial, ajustes (3 prompts por modo), voz TTS/STT del sistema con sus permisos en el momento de uso, selector Normal/Amigo/Psicologo con limites y guia de crisis, progreso de descarga y estados de carga/error. Sin dependencias, permisos ni red nuevos (superficie clara azul-grisacea Luna, barra de titulo azul degradada con presencia verde=local listo/gris=cargando o sin modelo, botones glosados >=48 dp —rojos solo en borrar—, taskbar inferior estilo XP, historial tipo MSN con nicks en color «Tu dice:»/«XAUGUSTX AI dice:», glifos de ventana superiores puramente visuales no enfocables ni clicables, fuente sans del sistema como sustituto de Tahoma sin descargar fuentes).

Verificado con salida real en esta maquina: `:app:testDebugUnitTest` **17/17 OK** (CatalogTest 4 + ChatTemplateTest 3 + CompatibilityTest 5 + ConversationModeTest 5, 0 fallos), `:app:lintVitalRelease` OK, `:app:assembleRelease` y `:app:bundleRelease` **BUILD SUCCESSFUL** (JDK 21 de `%TEMP%\ados-build\jdk-ext`), `apksigner verify` = **Verifies** (v2, 1 signer, misma keystore del propietario leida fuera del proyecto), `aapt2 dump badging` = versionCode 2 / versionName 1.1.0 y permisos identicos a v1.0.0 (`INTERNET`, `ACCESS_NETWORK_STATE`, `RECORD_AUDIO` + permiso interno autogenerado de AndroidX), y el APK conserva `libllama.so`/`libggml*.so`/`libxaugustx_llama.so` para arm64-v8a y x86_64. **Captura de UI: NO viable en esta maquina** — el SDK (`%TEMP%\ados-build\android-sdk`) no tiene paquete de emulador y `adb devices` no lista ningun dispositivo; lo visual de v1.1.0 queda verificado por compilacion/tests, no por ejecucion en Android, y asi se declara sin prometer prueba en dispositivo. Detalle completo del rediseno en `README.md` §8.

## Actualizacion v1.2.0 — Autodeteccion de GGUF + menu lateral (2026-12-11)

Worker: orca_session_id:7ffc01c5-06c6-4531-9ead-5e18f236aa94 · Task: task_8b15008e7d86. Version **1.2.0 (versionCode 3)**, mismo package/firma, tema MSN 2003 y toda la logica previa intactos (modos, voz, descarga verificada, historial, ajustes, cero telemetria/red nueva).

**Autodeteccion de GGUF** (`data/GgufDiscovery.kt` puro + `data/GgufScanner.kt` Android + registro en `ModelStore.registerDiscoveredFile` + `AppState.scanForGguf`, boton **"Buscar GGUF en el dispositivo"** en Biblioteca y escaneo silencioso al arrancar sin prompt): fuentes (a) carpetas propias (`files/models` + `getExternalFilesDir`, sin permisos), (b) `MediaStore.Files` buscando `%.gguf`, (c) importador SAF mantenido como respaldo. Cada hallazgo se registra con tamano y SHA-256 calculado, deduplicado por SHA/ruta (tambien dentro del lote; ruta rapida sin re-hash si ya estaba en `files/models` con SHA+tamano). Lo externo se copia a `files/models` solo para que persista, sin borrar el original. Si SHA+tamano coinciden con el catalogo fijado —en especial `Qwen3-4B-Q4_K_M.gguf` (2.497.280.256 bytes, `7485fe6f11af29433bc51cab58009521f205840f5b4ae3a32fa7f92e8534fdf5`)— queda **verificado y usable/solicitable como activo sin volver a descargarlo ni mostrar flujo de descarga para ese modelo**; si no coincide, queda importado **no verificado** (nunca se finge verificacion). **Limites declarados en UI y README:** con scoped storage solo se autodetecta lo propio o lo indexado/accesible via MediaStore; en API<=32 el permiso minimo `READ_EXTERNAL_STORAGE` (maxSdkVersion=32) se pide solo al pulsar Buscar y si se deniega degrada a carpetas propias + SAF con explicacion; en API 33+ no hay permiso granular equivalente para .gguf genericos y no se pide nada amplio (nunca `MANAGE_EXTERNAL_STORAGE`).

**Menu lateral MSN 2003:** drawer izquierdo en movil (<600 dp, abierto con el boton ☰ real de 48 dp de la barra de titulo, sin gesto de arrastre) y panel fijo de 264 dp en pantallas anchas (sin boton de menu muerto); cabecera con contacto (modelo activo + presencia verde=local listo/gris=cargando o sin modelo, siempre con texto), navegacion a Chat/Biblioteca/Descargas/Historial/Configuracion/Privacidad y acceso rapido funcional a Normal/Amigo/Psicologo. Enviar/dictar/TTS siguen en la caja de escritura del chat. Sin controles decorativos: los glifos de ventana de la barra de titulo siguen siendo solo visuales no enfocables.

Verificado con salida real: `:app:testDebugUnitTest` **26/26 OK** (17 previos + 9 nuevos `GgufDiscoveryTest`: verificado por catalogo, tamano distinto no verifica, desconocido importado, dedup por SHA, dedup por ruta+SHA, re-registro en ruta sin SHA, dedup dentro del lote con fakes, permiso solo API<=32, nombre .gguf), `:app:lintVitalRelease` OK, `:app:assembleRelease` + `:app:bundleRelease` **BUILD SUCCESSFUL**, `apksigner verify` = **Verifies** (v2, 1 signer), `aapt2 dump badging` = versionCode 3 / versionName 1.2.0 con permisos reales `INTERNET`, `ACCESS_NETWORK_STATE`, `READ_EXTERNAL_STORAGE maxSdkVersion='32'`, `RECORD_AUDIO` (+ interno de AndroidX) y **sin** `MANAGE_EXTERNAL_STORAGE`. **No ejecutado en Android:** aqui no hay emulador en el SDK (`%TEMP%\ados-build\android-sdk` sin paquete emulator) ni dispositivos (`adb devices` vacio): autodeteccion y drawer estan compilados/testeados en JVM pero **pendientes de prueba en dispositivo real** con el Qwen ya descargado en PC (copiarlo al telefono y comprobar que aparece en Biblioteca verificado sin descargar otra vez). Detalle en `README.md` §9.

## Actualizacion v1.3.0 — Mover GGUF por defecto + tema Vista Dark MSN (2026-12-11)

Worker: orca_session_id:7ffc01c5-06c6-4531-9ead-5e18f236aa94 · Task: task_d94390b15594. Version **1.3.0 (versionCode 4)**, mismo package/firma, permisos **sin cambios** vs 1.2.0, y todo lo demas intacto (menu lateral, modos, voz, seguridad, offline).

**(A) Mover en vez de copiar** (`data/GgufTransfer.kt` + `ModelStore.registerDiscoveredFile`/`importFromUri` + ajuste persistido en `AppSettings.ggufTransferMode`, defecto **Mover** tambien si nunca se eligio): selector en Configuracion "Al encontrar un GGUF: Mover (borrar original) / Copiar (conservar original)" y resumen en UI de movidos/copiados/conservados. Seguridad critica cumplida en codigo: copia a `.part` en `files/models` calculando SHA-256 durante la copia; verificacion de tamano y SHA destino == SHA origen (y == catalogo fijado si aplica); renombre a `.gguf` solo tras verificar; el origen solo se borra despues del renombre en modo Mover. Si la copia/verificacion falla (incompleta, SHA distinto, sin espacio/permiso): `.part` borrado, **original intacto**, sin registro verificado por esa copia y error explicado en el resumen. Borrado segun origen: carpetas propias directo; MediaStore y SAF via `DocumentsContract.deleteDocument` (con la Uri capturada en el escaneo MediaStore de v1.2.0); si el sistema deniega quedan copia verificada + original con aviso "sin permiso para mover". El dialogo `createDeleteRequest` (API 30+, requiere flujo con Activity) queda declarado pendiente de cableado/prueba real. Si el archivo ya esta en destino: ni copiar ni mover, solo registrar/verificar. Dedup por SHA/ruta intacta. Nada de `MANAGE_EXTERNAL_STORAGE` ni permisos nuevos.

**(B) Tema opcional Vista Dark MSN** (`ui/MsnTheme.kt` refactorizado a `MsnPalette` + `LocalMsnPalette`, `data/AppTheme.kt`): selector en Configuracion (al guardar) y acceso rapido en el menu lateral (al instante), persistido en los ajustes existentes (`AppSettings.theme`); sin eleccion previa el tema es **MSN 2003** historico. Vista Dark = Aero oscuro azul-negro tipo Vista/MSN (vidrio oscuro, brillo superior, acentos azul electrico/cian, botones glosados oscuros, texto claro, historial oscuro con nicks coloreados y presencia siempre con texto). Aplicado a todas las pantallas/menu/avisos con conmutacion **en vivo sin reiniciar** (MaterialTheme se construye en la raiz leyendo el ajuste). Accesibilidad: contraste de texto normal >=4.5:1 en ambas paletas **verificado por tests** (incl. paradas de degradados, nicks, avisos y barra de titulo; texto deshabilitado exento WCAG), targets >=48 dp, sin botones decorativos nuevos. Los controles de esta version se ven en ambos temas.

Verificado con salida real: `:app:testDebugUnitTest` **35/35 OK** (26 previos verdes + `GgufTransferTest` 6: borrado solo tras copia verificada presente, SHA destino distinto conserva original y borra `.part` sin invocar el borrador, borrado fallido conserva original+copia, modo Copiar nunca borra, ya-en-destino sin copiar/borrar, defecto Mover; + `ThemeSelectionTest` 3: defecto MSN 2003, persistencia/seleccion por nombre y contraste de ambas paletas), `:app:lintVitalRelease` OK, `:app:assembleRelease` + `:app:bundleRelease` **BUILD SUCCESSFUL**, `apksigner verify` = **Verifies** (v2, 1 signer), `aapt2 dump badging` = versionCode 4 / versionName 1.3.0 con permisos identicos a 1.2.0. **No ejecutado en Android:** sin emulador en el SDK ni dispositivos (`adb devices` vacio) quedan pendientes en dispositivo real el mover/borrar el original (incl. confirmaciones del sistema), el tema en vivo en pantalla y la prueba offline/TTS/STT/Psicologo. Detalle en `README.md` §10.

## Hecho y verificado (con salida real en esta maquina)

| Fase | Resultado verificado |
|---|---|
| 1 Auditoria | ZIP inicial **inexistente** tras rebuscar en `C:\Users\HP`, Downloads, home del bot, `%TEMP%`. Proyecto creado desde cero. Solo existia `xaugustx-spec.txt` (texto del encargo). |
| Catalogo/modelos | SHA-256 y tamanos reales de Qwen3-4B (Q4_K_M/Q5_K_M/Q8_0), Qwen2.5-7B q4_k_m (2 partes), Qwen2.5-3B/1.5B obtenidos por HEAD a Hugging Face oficial (organizacion Qwen) el 2026-12-11, sin descargar modelos. DeepSeek/Gemma/mi_amigo evaluados: NO ofrecidos como descarga (sin GGUF oficial fijable / gated / procedencia desconocida), solo importacion SAF. |
| 2 Base Android | Kotlin+Compose, Gradle 8.9/AGP 8.7.3/Kotlin 2.0.21, JDK 21, compileSdk/target 35, minSdk 26. `compileDebugKotlin` OK. |
| 3 Motor llama.cpp | **Integrado de verdad**: llama.cpp v1.1.1 (commit `1579b025…`) en `third_party/llama.cpp` (ZIP verificado, SHA en su README), compilado con NDK 27/CMake 3.22.1. El APK contiene `libllama.so`, `libggml*.so`, `libggml-cpu.so` y `libxaugustx_llama.so` (JNI propio) para **arm64-v8a y x86_64** (listado `jar tf` del APK). JNI usa API publica de esa version (carga GGUF, tokenize del vocab del modelo, decode, sampler, streaming por callback, stop real). |
| 4 Administrador modelos | Descarga HTTPS solo a URLs fijadas Qwen (hosts validados, `.part` -> tamano+SHA-256 -> usable), importacion SAF con SHA calculado, metadatos JSON, borrado (incl. partes split), verificacion SHA en UI, compatibilidad RAM/almacenamiento/ABI bloqueante antes de cargar. |
| 5 UI | Chat (+selector Normal/Amigo/Psicologo, limites visibles Psicologo, guia de crisis local, Escuchar TTS, Dictar STT), Biblioteca, Descargas, Historial etiquetado por modo, Configuracion (3 prompts por modo + contexto/tokens/temp/hilos/red de pago), Privacidad. Sin botones decorativos: todo control ejecuta accion real o muestra error explicito. |
| Voz offline (ampliacion) | `VoiceEngine`/`AndroidVoiceEngine` **real del sistema Android**: TTS espanol (es-ES/es) con boton Escuchar; dictado SpeechRecognizer con `EXTRA_PREFER_OFFLINE`, permiso `RECORD_AUDIO` solo al pulsar Dictar. Si no disponible: deshabilitado con motivo, nunca simulado. whisper.cpp evaluado y NO integrado (riesgo/modelo de voz sin autorizar). |
| 6 Seguridad | Ver `SECURITY_AUDIT.md`. `aapt2 dump permissions` del APK: solo INTERNET + ACCESS_NETWORK_STATE + RECORD_AUDIO (+ permiso interno autogenerado de AndroidX). `lintVitalRelease` paso dentro del build. Sin contrasenas en el proyecto (la firma lee el fichero externo del propietario solo en build). |
| 7 Tests + build | `:app:testDebugUnitTest` **17/17 OK** (compatibilidad, catalogo/SHA, ChatML, modos Amigo/Psicologo y detector de crisis). `:app:assembleRelease` **BUILD SUCCESSFUL** (14m17s, incluye nativo). `:app:bundleRelease` OK. `apksigner verify`: **Verifies** (v2), 1 signer, clave RSA 2048 de la keystore existente del propietario. |

## Artefactos en Downloads

| Artefacto | Tamano | Fecha | SHA-256 |
|---|---:|---|---|
| `XAUGUSTX-AI-1.0.0-release.apk` | 23.927.833 bytes | 2026-12-11 04:33:09 | `3698c66c18a96e76817cd424eeded4c16d82dff382922539dde3141617e638c6d5` |
| `XAUGUSTX-AI-1.0.0-release.aab` | 19.968.935 bytes | 2026-12-11 04:33:34 | `33a670a3da31ec2f729083d02d61a1fa12a71bf0ff273b8411871945471fb315` |
| `XAUGUSTX-AI-1.1.0-release.apk` (rediseno MSN 2003, vigente) | 23.944.253 bytes | 2026-12-11 13:34:34 | `1a47e2263db368286c6333326101f2cff9ee901f8d95f93bbac2227839bfbd55` |
| `XAUGUSTX-AI-1.1.0-release.aab` (rediseno MSN 2003, vigente) | 19.981.368 bytes | 2026-12-11 13:34:44 | `823ed3f42f656d2c66cea15f7c4bc02c23c42898859da025afdbabfbe735860e` |
| `XAUGUSTX-AI-1.2.0-release.apk` (autodeteccion GGUF + menu lateral, vigente) | 23.960.693 bytes | 2026-12-11 15:11:51 | `a8e5248857383a8e9d0822eeb5de0cc3aa9eb63b778e3c6357b7bb4917daae58` |
| `XAUGUSTX-AI-1.2.0-release.aab` (autodeteccion GGUF + menu lateral, vigente) | 20.001.829 bytes | 2026-12-11 15:11:54 | `34efe703937f5d173d27b4c0d9138c3356878efa33e15aacaf314a0e4568fab6` |
| `XAUGUSTX-AI-1.3.0-release.apk` (mover GGUF + Vista Dark MSN, vigente) | 23.977.077 bytes | 2026-12-11 15:43:18 | `9f5d5f61b4eb4da610ee5eb295686609a6e71d56c885cd1eab4137f49f93b8ed` |
| `XAUGUSTX-AI-1.3.0-release.aab` (mover GGUF + Vista Dark MSN, vigente) | 20.018.690 bytes | 2026-12-11 15:43:24 | `f04d084803e6cfc51b9ba1b0cec284cb492d5da50d8652992a1e9bd1f4671f97` |

Firma: keystore existente `%TEMP%\ados-apk-orig\android\my-release-key.jks` (alias `adosmanos`), leida fuera del proyecto. No se imprimen ni guardan contrasenas.

## Motores realmente integrados

- **llama.cpp: SI**, nativo JNI/NDK, carga GGUF y generacion por streaming implementadas y compiladas en el APK.
- **LiteRT-LM: NO.** Interfaz presente con estado no-disponible y error claro. Sin ruta verificable compatible en esta entrega; nunca se simula.
- **Voz: SI (sistema Android)**, TTS+STT reales segun disponibilidad del equipo.

## Offline

- Por diseno y por codigo: inferencia, historial, voz TTS y ajustes no usan red; la red solo entra en `ModelDownloader` tras accion expresa.
- **No verificado en dispositivo**: el modelo inicial ya esta descargado y probado en PC (seccion siguiente), pero sigue sin emulador viable aqui (`emulator -accel-check`: hypervisor driver no instalado; system-image de otro SDK incompleta, solo `.installer`). La conversacion real en Android queda pendiente exacta (abajo). La app se niega a simular respuestas sin modelo: muestra el error en el chat.

## Prueba del modelo inicial en PC (2026-12-11, con autorizacion expresa del propietario)

| Campo | Resultado verificado |
|---|---|
| Archivo final | `C:\Users\HP\xaugustx-ai\models\Qwen3-4B-Q4_K_M.gguf` (promovido desde `.gguf.part` solo tras verificar tamano+SHA completos; ya no queda `.part`) |
| Tamano | **2.497.280.256 bytes** (exacto al fijado en `ModelCatalog.kt`) |
| SHA-256 calculado (`.part` y re-verificado sobre el `.gguf` final) | `7485fe6f11af29433bc51cab58009521f205840f5b4ae3a32fa7f92e8534fdf5` |
| SHA-256 fijado en catalogo | `7485fe6f11af29433bc51cab58009521f205840f5b4ae3a32fa7f92e8534fdf5` — **coincide** |
| Magic header | `GGUF` v3 (`47-47-55-46-03-00-00-00-...`), metadato `general.architecture` presente |
| Fuente (URL construida por `qwenResolve(...)`) | `https://huggingface.co/Qwen/Qwen3-4B-GGUF/resolve/main/Qwen3-4B-Q4_K_M.gguf` (repo oficial `Qwen/Qwen3-4B-GGUF`; ningun otro modelo descargado) |
| Descarga | `curl.exe` 8.13.0 (Windows): `curl.exe -L --fail --retry 5 --retry-delay 10 --retry-all-errors -C - -o ...\Qwen3-4B-Q4_K_M.gguf.part <url>`; inicio 04:39:47, fin 05:06:48, **1621 s** (~27 min), HTTP 200, `size_download=2497280256`, velocidad media 1.540.308 B/s. Un solo intento, sin cortes ni reanudacion necesaria (la opcion `-C -` reanudable quedo armada por si habia corte). Hash del `.part` en 45 s: coincidio, y solo entonces se renombro a `.gguf`. |

### Smoke test en PC con el llama.cpp del proyecto (inferencia real, no simulada)

- **Bloqueo inicial de entorno y resolucion**: en PATH no habia `cmake` ni compilador host (`cl`/`gcc`) ni distro WSL instalada. Si existian CMake 3.22.1+Ninja en el SDK Android TEMP (`%TEMP%\ados-build\android-sdk\cmake\3.22.1\bin`, sin tocarlo) y se instalo por winget el toolchain MinGW-w64 WinLibs (`BrechtSanders.WinLibs.POSIX.UCRT` 16.2.0-14.0.0-r3): winget extrajo el paquete pero fallo al registrarlo (instalador anidado `premake5.exe` ausente, exit `-1978335141`); el toolchain extraido en `%TEMP%\WinGet\...\extracted\mingw64\bin` se verifico ejecutable (GCC/G++ 16.2.0, CMake 4.4.4, Ninja 1.13.2) y se uso desde ahi, sin modificar el SDK existente.
- **Build host**: CMake/Ninja en `%TEMP%\opencode\llama-host-build` sobre `third_party\llama.cpp`, `Release`, CPU-only (`GGML_CUDA/VULKAN=OFF`, `LLAMA_CURL=OFF`), `-j 4`. Primer intento (380 s) fallo en `vendor/cpp-httplib` (87/192): MinGW no declara `CreateFile2`/`CREATEFILE2_EXTENDED_PARAMETERS` sin `_WIN32_WINNT>=0x0A00`. Reconfigurado con `-DCMAKE_C_FLAGS=-D_WIN32_WINNT=0x0A00 -DCMAKE_CXX_FLAGS=-D_WIN32_WINNT=0x0A00`, el segundo `cmake --build ... --target llama-cli` termino **OK en 669 s**: `llama-cli.exe` de 22.091.146 bytes (`version: 1.1.1-dev (build 0, commit unknown)`, `built with GNU 16.2.0 for Windows AMD64`); unico aviso no bloqueante: `.rsrc merge failure: multiple non-default manifests` al enlazar. Nota: en esta version `tools/cli` solo se configura con `LLAMA_BUILD_SERVER=ON` (con OFF, Ninja ni siquiera conoce el target `llama-cli`).
- **Comando de inferencia** (33 s, timeout generoso de 900 s no alcanzado; contexto 1024 y maximo 64 tokens en una PC con ~8 GB de RAM):

  ```
  llama-cli.exe -m C:\Users\HP\xaugustx-ai\models\Qwen3-4B-Q4_K_M.gguf -p "Explica en una frase breve y en espanol que es una inteligencia artificial local." -n 64 -c 1024 -t 4 --temp 0.7 --single-turn --reasoning off --no-warmup
  ```

- **Salida (extracto real, exit 0)**: el CLI cargo el modelo como `ftype: Q4_K - Medium`, `modalities: text`, y respondio: "Una inteligencia artificial local es un sistema de IA que procesa y gestiona datos y tareas dentro de un entorno específico, sin enviar la información a servidores externos." Rendimiento medido: `[ Prompt: 9.9 t/s | Generation: 4.5 t/s ]`. Es decir: el GGUF es valido y genera texto en espanol en PC; no se afirma nada sobre Android hasta probarlo en dispositivo.
- **Codigo de la app**: sin cambios (el smoke test no revelo ningun problema del archivo).

### Como llevar el modelo al telefono

Requisitos: dejar >2,5 GB libres y, segun el catalogo, >=6 GB de RAM recomendados para este modelo.

- **Opcion A — copiar este archivo e importar por SAF (sin volver a descargarlo)**: copia `Qwen3-4B-Q4_K_M.gguf` al almacenamiento del telefono (USB/cable, p. ej. en `Download/`), abre la app → **Biblioteca** → **"Importar .gguf desde el dispositivo (SAF)"** → elige el archivo con el selector del sistema. La app lo copia a su espacio interno y calcula su SHA-256 (en importados SAF el origen queda marcado como "no certificado por la app"). Despues selecciónalo y pulsa **Cargar**; desde ese momento el chat ya no necesita red.
- **Opcion B — descargar desde la propia app**: abre la app → **Biblioteca** → entrada **"Qwen3 4B (Q4_K_M)"** → **"Descargar y verificar (SHA-256)"**. Necesita internet/datos solo para esa descarga (2,5 GB); la app guarda primero en `.part` y solo lo marca usable si coinciden tamano y SHA-256 fijados. Elige UNA sola opcion (A o B), no ambas, para no duplicar 2,5 GB.

## Pendientes exactos

1. **Prueba en dispositivo/emulador real (unica parte que sigue pendiente, tambien con la UI v1.3.0)**: instalar el APK/AAB **1.3.0** de arriba, copiar `Qwen3-4B-Q4_K_M.gguf` al telefono (ya descargado y verificado en PC) y comprobar la **autodeteccion con movimiento** (debe aparecer en Biblioteca verificado sin descargar otra vez y el original solo debe desaparecer tras la copia verificada —o quedar conservado con aviso si el sistema deniega el borrado—; si MediaStore no lo ve por scoped storage, importarlo por SAF esta documentado como limite), abrir el **menu lateral**, alternar **MSN 2003/Vista Dark MSN** en vivo, cargar el modelo y conversar offline de ida/vuelta en modo Normal/Amigo, TTS espanol offline y dictado (algunos OEM ignoran `EXTRA_PREFER_OFFLINE`: comprobar si su servicio exige red), modo Psicologo con texto de riesgo. Nada de esto se ha ejecutado en Android todavia (sin emulador en el SDK ni dispositivos conectados en esta maquina).
2. **LiteRT-LM**: integrar solo con artefactos verificables compatibles; hoy pendiente explicito.
3. **whisper.cpp**: solo con autorizacion para su modelo de voz y build NDK propio; hoy no integrado a proposito.
4. Escaneo de vulnerabilidades de dependencias (SBOM/OWASP): no ejecutado en esta corrida; el grafo runtime resuelto se reviso (`:app:dependencies`, solo AndroidX/Compose/Kotlin stdlib, versiones fijadas por BOM 2024.10.01). `lintVitalRelease` si paso como parte del build.
5. Instalar hypervisor del emulador + imagen completa si se quiere verificar en emulador x86_64 en esta maquina.

## Incidencias de entorno resueltas (con evidencia)

- Un primer `sdkmanager` en background llego al 38% de descarga del NDK y se corto al diagnosticar (error mio); se reinstalo el NDK r27 por ZIP oficial (781.482.169 bytes) con `tar` y `source.properties` verificado (27.0.12077973).
- `git clone` de llama.cpp quedo colgado a 0 bytes en `index-pack`; se uso el ZIP del commit fijado (43.204.780 bytes, SHA-256 registrado) extraido con `tar` (Expand-Archive fallo por rutas largas en `ui/`, no critico para el build).
- `platforms;android-35` y `platform-tools` se copiaron localmente desde el otro SDK de la maquina; CMake 3.22.1 ya estaba en el SDK TEMP.
- 3 tests iniciales fallaron por valores esperados erroneos en mis propias aserciones (verificados con calculo independiente en Python/shell) y se corrigieron sin tocar la logica de produccion. Un error de compilacion inicial (`NET_CAPABILITY_METERED` no presente en este SDK) se resolvio derivando "medida" de `NOT_METERED`.
