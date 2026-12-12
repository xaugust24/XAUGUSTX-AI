# MCP de fuentes de Bogotá — XAUGUSTX AI item 30

Servidor MCP funcional del registro de fuentes oficiales de Bogotá/SISBÉN
usado por el Agente-Oracle (Hack4thon 2.0, item 30).

## Qué hay

| Fichero | Qué es |
|---|---|
| `fuentes_bogota_mcp.py` | Servidor MCP en Python (solo stdlib) por **stdio**, JSON-RPC 2.0 por líneas: `initialize`, `ping`, `tools/list`, `tools/call`. |
| `fuentes_bogota.json` | Registro de fuentes (título, entidad, URL oficial .gov.co, fecha de verificación 2026-12-12, resumen, checklist, siguiente paso). Espejo del registro embebido `app/.../data/BogotaSources.kt` (mismos ids; mantener en sincronía). |
| `../docs/EVIDENCIA_MCP_ITEM30.jsonl` | Salida cruda real de una sesión stdio de verificación en esta corrida. |

## Tools

- `buscar_fuentes(query)` — puntúa por palabras contra título/resumen/keywords/checklist normalizados (sin acentos) y devuelve las fuentes ordenadas.
- `obtener_fuente(id)` — fuente completa por id exacto; error controlado si no existe.

## Cómo ejecutarlo / probarlo

```sh
python mcp/fuentes_bogota_mcp.py
# y enviar por stdin, una petición JSON por línea:
# {"jsonrpc":"2.0","id":1,"method":"initialize","params":{...}}
# {"jsonrpc":"2.0","id":2,"method":"tools/list"}
# {"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"buscar_fuentes","arguments":{"query":"encuesta sisben documentos bogota"}}}
# {"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"obtener_fuente","arguments":{"id":"sisben-sdp-metodologia-4"}}}
```

Cualquier cliente MCP (Claude Code, Cursor, el nodo del propietario) puede
conectarse por stdio. Sin red, sin claves, sin logs a stdout (avisos a stderr).

## Cómo lo usa la app Android (límite exacto)

Android no puede lanzar un intérprete Python stdio sin incrustarlo, por lo
que el flujo en el teléfono es de dos niveles, ambos reales y con evidencia
por tarea (`files/agent_queue.json` guarda tool, parámetros, modo y resultado):

1. **Endpoint configurado (nodo del propietario):** si en Agente-Oracle se
   configuró una URL **HTTPS**, la app invoca `tools/call` por JSON-RPC sobre
   HTTPS (`agent/HttpFuentesMcpClient.kt`, timeout 15 s) contra ese nodo
   (p. ej. un puente HTTP al servidor stdio de esta carpeta).
2. **Embebido offline (por defecto):** sin endpoint, se ejecuta el registro
   espejo embebido (`agent/FuentesMcpClient.kt`, `EmbeddedFuentesMcpClient`),
   100 % offline, con la misma semántica de tools. La evidencia de la tarea
   marca `mode="embebido"` / `mode="http-remoto"` según el caso: nada se
   presenta como remoto si fue local.

No hay botón MCP decorativo: toda tarea del Agente-Oracle pasa por
`buscar_fuentes` y por `obtener_fuente` antes de generar su respuesta.
