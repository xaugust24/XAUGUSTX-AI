# Webapp PWA XAUGUSTX AI para Think4Ever (ítem 30, corrección)

Orden de entregables tras la corrección del propietario:

1. **Webapp PWA en Think4Ever** — entrada principal: se detecta como webapp que se acondiciona a app.
2. **APK Android compañero** (opcional): conserva chat local GGUF, voz y ForegroundService real.

## Qué es

PWA **estática sin build** (HTML/CSS/JS vanilla, sin frameworks, sin fuentes externas) en `webapp/`:

```
index.html                  entrada (la detecta el panel)
manifest.webmanifest        instalable / A2HS
sw.js                       service worker de shell (cache solo de estáticos propios)
css/styles.css              tema oscuro coherente con XAUGUST AI (Vista Dark)
js/fuentes.js               registro embebido + búsqueda/validador puros (espejo de mcp/fuentes_bogota.json)
js/app.js                   UI: consulta, cola local, modo remoto MCP opcional, avisos
icons/icon-192.png          iconos
icons/icon-512.png
tests/fuentes.test.js       test Node sin dependencias de la lógica pura
```

Y un `index.html` en la **raíz del repo** que redirige a `webapp/` (meta-refresh + enlace + script), por si el panel importa la raíz.

## Cómo abrirla en Think4Ever

1. En el panel/proyecto de Think4Ever del equipo, importa este repo/rama y elige como aplicación la webapp (`webapp/index.html` como entrada; si eliges la raíz, el redirect lleva a `webapp/`).
2. Publica/levanta la webapp estática servida por HTTPS (requisito para service worker e instalación).
3. En el endpoint MCP que el panel genere para el equipo (si lo genera), pégalo **en la propia webapp** (campo «Endpoint MCP»): se guarda solo en el `localStorage` del navegador, nunca en el repo. Bearer solo si el endpoint lo pide y solo si lo pegaste en tu navegador.

Probar en T4E real sigue dependiendo del panel/proyecto del propietario: esta ruta está verificada por servidor HTTP local (ver §Pruebas en `INFORME_ITEM30.md` §13), no por el panel real.

## Cómo instalarla en Android (A2HS)

1. Abre la URL publicada de la webapp en Chrome Android.
2. Menú ⋮ → «Instalar aplicación» (o el botón «Instalar app» si el navegador ofrece el prompt). Queda en el cajón como app, con icono y tema oscuro.
3. Ábrela desde el icono: funciona con el registro embebido sin red; el modo remoto solo si configuraste endpoint en esa misma instalación.

## Funcionamiento honesto

- **Demo Bogotá ficticia** (SISBÉN IV): texto → búsqueda en el registro embebido → respuesta con patrón *problema → documentos/pasos desde la fuente citada → siguiente paso verificable*. Cada afirmación cita `[id · verif. fecha]`; el validador visible marca **NO VERIFICADO** lo que no venga de una fuente usada.
- **Modo http-remoto (opcional):** con endpoint configurado, `POST` JSON-RPC `tools/call` (`id: 1`) a `buscar_fuentes` y `obtener_fuente`, con registro visible de cada llamada. Bearer por defecto ninguno; solo si lo pegaste. Sin endpoint o sin respuesta válida, la tarea queda **en cola local con el motivo exacto en pantalla** y el resultado determinista por reglas se etiqueta **organización local (NO IA generativa)**.
- **Segundo plano web:** cola persistente en `localStorage`, reintento al volver `online`/visible, notificaciones del navegador solo con tu permiso (botón explícito). **No es un ForegroundService Android**: la webapp no promete trabajo garantizado con la pestaña cerrada. El APK compañero conserva esa capacidad.
- Sin diagnósticos médicos, sin datos personales reales: la usuaria es ficticia y va etiquetada como demo.

## Relación con el MCP obligatorio de Think4Ever

El endpoint MCP de fuentes de esta webapp **no sustituye** la evidencia del criterio MCP obligatorio (herramienta conectada al MCP de Think4Ever con token + cambio hecho por MCP). Esa sigue **pendiente de la guía oficial/reglamento**; ver `INFORME_ITEM30.md` §12 y `evidencia/`.

## Prueba local (reproducible)

```sh
node --check webapp/js/fuentes.js && node --check webapp/js/app.js && node --check webapp/sw.js
node webapp/tests/fuentes.test.js
python -m http.server 8123 --bind 127.0.0.1
# curl 200 a /  /webapp/  /webapp/manifest.webmanifest  /webapp/sw.js  /webapp/css/styles.css  /webapp/js/*.js  /webapp/icons/*.png
```

Android no se toca salvo documentación en este ítem: no hace falta recompilar el APK.
