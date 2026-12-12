#!/usr/bin/env python3
"""Servidor MCP (stdio, JSON-RPC por lineas) del registro de fuentes de Bogota.

XAUGUSTX AI item 30 (Hack4thon 2.0). Tools:
  - buscar_fuentes(query): fuentes del registro ordenadas por relevancia.
  - obtener_fuente(id):    fuente completa por id.

Registro: fuentes_bogota.json (mismo dir), espejo del embebido en la app
(app/.../data/BogotaSources.kt). Solo stdlib: sin red, sin claves.

Uso cliente MCP (Claude Code / Cursor / el propio nodo del propietario):
  python mcp/fuentes_bogota_mcp.py
Protocolo: una peticion JSON por linea en stdin, una respuesta JSON por
linea en stdout (sin logs a stdout; los avisos van a stderr).
"""
from __future__ import annotations

import json
import sys
import unicodedata
from pathlib import Path

HERE = Path(__file__).resolve().parent
REGISTRY_PATH = HERE / "fuentes_bogota.json"
SERVER_NAME = "xaugustx-fuentes-bogota"
SERVER_VERSION = "1.0.0"
PROTOCOL_VERSION = "2024-11-05"


def _load_sources() -> list[dict]:
    data = json.loads(REGISTRY_PATH.read_text(encoding="utf-8"))
    return list(data["fuentes"])


def _normalize(text: str) -> str:
    decomposed = unicodedata.normalize("NFD", str(text).lower())
    stripped = "".join(ch for ch in decomposed if unicodedata.category(ch) != "Mn")
    return " ".join(stripped.split())


def buscar_fuentes(query: str, sources: list[dict]) -> list[dict]:
    words = [w for w in _normalize(query).split(" ") if len(w) >= 3]
    if not words:
        return []
    scored: list[tuple[int, str, dict]] = []
    for src in sources:
        haystack = _normalize(" ".join([
            src["id"], src["title"], src["entity"], src["summary"],
            " ".join(src["keywords"]), " ".join(src["checklist"]),
        ]))
        kw = _normalize(" ".join(src["keywords"]))
        title = _normalize(src["title"])
        score = 0
        for w in words:
            if w in haystack:
                score += 1
            if w in kw:
                score += 2
            if w in title:
                score += 2
        if score > 0:
            scored.append((-score, src["id"], src))
    scored.sort(key=lambda t: (t[0], t[1]))
    return [s for _, _, s in scored]


def obtener_fuente(source_id: str, sources: list[dict]) -> dict | None:
    wanted = str(source_id or "").strip()
    for src in sources:
        if src["id"] == wanted:
            return src
    return None


TOOLS = [
    {
        "name": "buscar_fuentes",
        "description": "Busca fuentes oficiales de Bogota en el registro (titulo, entidad, URL, resumen, checklist).",
        "inputSchema": {
            "type": "object",
            "properties": {
                "query": {"type": "string", "description": "Texto de busqueda, p. ej. 'encuesta sisben documentos'"},
            },
            "required": ["query"],
        },
    },
    {
        "name": "obtener_fuente",
        "description": "Devuelve una fuente completa del registro por su id.",
        "inputSchema": {
            "type": "object",
            "properties": {
                "id": {"type": "string", "description": "Id exacto de la fuente, p. ej. 'sisben-sdp-metodologia-4'"},
            },
            "required": ["id"],
        },
    },
]


def _result(req_id, result: dict) -> dict:
    return {"jsonrpc": "2.0", "id": req_id, "result": result}


def _error(req_id, code: int, message: str) -> dict:
    return {"jsonrpc": "2.0", "id": req_id, "error": {"code": code, "message": message}}


def _tool_text(payload) -> dict:
    return {"content": [{"type": "text", "text": json.dumps(payload, ensure_ascii=False)}]}


def handle(req: dict, sources: list[dict]) -> dict | None:
    method = str(req.get("method", ""))
    req_id = req.get("id")
    if req_id is None:  # notificacion (p. ej. notifications/initialized)
        return None
    if method == "initialize":
        return _result(req_id, {
            "protocolVersion": PROTOCOL_VERSION,
            "capabilities": {"tools": {}},
            "serverInfo": {"name": SERVER_NAME, "version": SERVER_VERSION},
        })
    if method == "ping":
        return _result(req_id, {})
    if method == "tools/list":
        return _result(req_id, {"tools": TOOLS})
    if method == "tools/call":
        params = req.get("params") or {}
        name = str(params.get("name", ""))
        args = params.get("arguments") or {}
        if name == "buscar_fuentes":
            found = buscar_fuentes(str(args.get("query", "")), sources)
            return _result(req_id, _tool_text({
                "tool": name, "count": len(found),
                "fuentes": [s["id"] for s in found],
                "detalle": found,
            }))
        if name == "obtener_fuente":
            src = obtener_fuente(str(args.get("id", "")), sources)
            if src is None:
                return _result(req_id, _tool_text({
                    "tool": name, "error": f"fuente no encontrada: {args.get('id', '')}",
                }))
            return _result(req_id, _tool_text({"tool": name, "fuente": src}))
        return _error(req_id, -32602, f"tool desconocida: {name}")
    return _error(req_id, -32601, f"metodo no soportado: {method}")


def main() -> int:
    sources = _load_sources()
    for line in sys.stdin:
        line = line.strip()
        if not line:
            continue
        try:
            req = json.loads(line)
        except json.JSONDecodeError as exc:
            sys.stdout.write(json.dumps(
                _error(None, -32700, f"JSON invalido: {exc}"), ensure_ascii=False) + "\n")
            sys.stdout.flush()
            continue
        resp = handle(req, sources)
        if resp is not None:
            sys.stdout.write(json.dumps(resp, ensure_ascii=False) + "\n")
            sys.stdout.flush()
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
