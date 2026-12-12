# XAUGUSTX-AI â€” llama.cpp fijado

| Campo | Valor |
|---|---|
| Repositorio | https://github.com/ggml-org/llama.cpp |
| Tag / version | `v1.1.1` |
| Commit | `1579b02545274244eb159d204218d8dfab37baf0` |
| Origen de fijado | GitHub API `repos/ggml-org/llama.cpp/releases/latest` (tag_name v1.1.1, target_commitish anterior), verificado el 2026-12-11 |
| Como se obtuvo | ZIP del commit via `https://github.com/ggml-org/llama.cpp/archive/1579b02545274244eb159d204218d8dfab37baf0.zip` (curl). Un `git clone --depth 1` previo quedo colgado a 0 bytes en `index-pack` y se descarto; el ZIP es la fuente usada en esta maquina. |
| ZIP descargado | 43.204.780 bytes |
| SHA-256 del ZIP | `67a9a937ba5b4545e480368cdd0a700cecdc61cd043b3d35ccdaf9aede3922af` |
| Licencia | MIT (ver `third_party/llama.cpp/LICENSE`) |

La app NO descarga llama.cpp en runtime ni ejecuta scripts de este repositorio:
se compila en el build con NDK/CMake y solo se enlaza la libreria `llama`
(`app/src/main/cpp/CMakeLists.txt` desactiva server/tools/examples/tests/app).

**Verificacion de build (2026-12-11, esta maquina):** `:app:assembleRelease`
BUILD SUCCESSFUL con NDK 27.0.12077973; el APK release contiene
`libllama.so`, `libggml.so`, `libggml-base.so`, `libggml-cpu.so` y
`libxaugustx_llama.so` para arm64-v8a y x86_64 (verificado con `jar tf`).
La generacion real con un GGUF sigue pendiente de dispositivo/modelo
autorizado (ver INFORME_ENTREGA.md).

Toolchain nativo en esta maquina (TEMP\ados-build):
- NDK 27.0.12077973 (`android-ndk-r27-windows.zip`, 781.482.169 bytes, extruido con tar; `source.properties` verificado).
- CMake 3.22.1 del SDK. JDK 21 para Gradle.

> Cierre de verificacion ejecutado el 2026-12-11: `assembleRelease` OK,
> `lintVitalRelease` OK, `apksigner verify` = Verifies (v2). Pendiente:
> conversacion real con GGUF en dispositivo/emulador (sin modelo autorizado
> descargado en esta corrida) — ver `../INFORME_ENTREGA.md`.
