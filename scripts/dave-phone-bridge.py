#!/usr/bin/env python3
"""Puente local para escuchar el Servidor WiFi del celular en el reproductor web.

El reproductor web se sirve por HTTPS (GitHub Pages) y el navegador bloquea las
peticiones directas a `http://192.168.x.x`. Este puente escucha solo en
`127.0.0.1` y reenvía las peticiones autorizadas al Servidor WiFi del teléfono,
añadiendo CORS y soporte de rangos para el audio. No descarga ni guarda audio.
"""
import argparse
import http.client
import ipaddress
import json
import os
import re
import sys
import tempfile
import threading
import urllib.parse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

DEFAULT_PORT = 8788
DEFAULT_CONFIG_PATH = os.path.join(os.path.expanduser("~"), ".config", "dave-phone-bridge", "config.json")
ALLOWED_ORIGINS = {"https://davidchaparro780-wq.github.io"}
LOCAL_ORIGIN_RE = re.compile(r"^http://(?:127\.0\.0\.1|localhost)(?::\d{1,5})?$")
HOST_RE = re.compile(r"^(?:127\.0\.0\.1|localhost)(?::\d{1,5})?$")
ADDRESS_RE = re.compile(r"^([a-zA-Z0-9](?:[a-zA-Z0-9.-]*[a-zA-Z0-9])?)(?::(\d{1,5}))?$")
CODE_RE = re.compile(r"^\d{4}$")
ID_RE = re.compile(r"^\d{1,18}$")
MAX_ERROR_BYTES = 256 * 1024
CONFIG_LOCK = threading.Lock()


def config_path():
    """Ruta del archivo donde se recuerda la última dirección y código válidos."""
    return os.path.abspath(os.environ.get("DAVE_PHONE_BRIDGE_CONFIG") or DEFAULT_CONFIG_PATH)


def read_config():
    """Devuelve (address, code) recordados o None si no hay configuración válida."""
    try:
        with open(config_path(), "r", encoding="utf-8") as fh:
            raw = json.load(fh)
    except Exception:
        return None
    if not isinstance(raw, dict):
        return None
    try:
        host, port, code = parse_target(raw.get("address"), raw.get("code"))
    except ValueError:
        return None
    return f"{host}:{port}", code


def write_config(address, code):
    """Guarda la configuración con permisos 0600; un fallo de escritura no rompe el puente."""
    path = config_path()
    directory = os.path.dirname(path)
    tmp = None
    try:
        os.makedirs(directory, mode=0o700, exist_ok=True)
        fd, tmp = tempfile.mkstemp(prefix=".config-", suffix=".tmp", dir=directory)
        os.fchmod(fd, 0o600)
        with os.fdopen(fd, "w", encoding="utf-8") as fh:
            fh.write(json.dumps({"address": address, "code": code}, ensure_ascii=False) + "\n")
        os.replace(tmp, path)
        tmp = None
    except Exception:
        if tmp is not None:
            try:
                os.unlink(tmp)
            except OSError:
                pass


def remember_target(host, port, code):
    """Recuerda el celular tras una conexión manual correcta para reconectar al iniciar sesión."""
    address = f"{host}:{port}"
    with CONFIG_LOCK:
        if read_config() == (address, code):
            return
        write_config(address, code)


def parse_target(address, code):
    """Valida la dirección del teléfono y el código de 4 dígitos."""
    raw = str(address or "").strip()
    match = ADDRESS_RE.match(raw)
    if not match:
        raise ValueError("Dirección del celular no válida.")
    host = match.group(1)
    port = int(match.group(2) or 8080)
    if port < 1 or port > 65535:
        raise ValueError("Puerto del celular no válido.")
    # Solo redes locales/loopback: evita usar el puente como proxy a Internet.
    try:
        ip = ipaddress.IPv4Address(host)
        if not (ip.is_private or ip.is_loopback or ip.is_link_local):
            raise ValueError("El celular debe estar en la red local.")
    except ipaddress.AddressValueError:
        if "." in host and not host.lower().endswith(".local"):
            raise ValueError("Usa la IP local del celular (por ejemplo 192.168.0.161:8080).")
    if not CODE_RE.match(str(code or "")):
        raise ValueError("El código debe tener 4 dígitos.")
    return host, port, str(code)


def origin_allowed(origin):
    if not origin:
        return None
    if origin in ALLOWED_ORIGINS or LOCAL_ORIGIN_RE.match(origin):
        return origin
    return None


class BridgeHandler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    server_version = "DavePhoneBridge/1"

    def log_message(self, fmt, *args):
        # Silencio: el servicio corre en segundo plano.
        pass

    def host_allowed(self):
        return bool(HOST_RE.match((self.headers.get("Host") or "").strip().lower()))

    def cors_headers(self):
        origin = origin_allowed(self.headers.get("Origin"))
        if origin:
            self.send_header("Access-Control-Allow-Origin", origin)
            self.send_header("Vary", "Origin")
        self.send_header("Access-Control-Expose-Headers", "Content-Length, Content-Range, Accept-Ranges, Content-Type")
        self.send_header("Access-Control-Allow-Private-Network", "true")

    def send_json(self, status, payload):
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        self.send_response(status)
        self.cors_headers()
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("Connection", "close")
        self.end_headers()
        self.close_connection = True
        try:
            self.wfile.write(body)
        except (BrokenPipeError, ConnectionResetError):
            pass

    def do_OPTIONS(self):
        if not self.host_allowed():
            self.send_json(403, {"ok": False, "error": "Host no permitido."})
            return
        self.send_response(204)
        self.cors_headers()
        self.send_header("Access-Control-Allow-Methods", "GET, OPTIONS")
        self.send_header("Access-Control-Allow-Headers", "Range, Content-Type, Accept")
        self.send_header("Access-Control-Max-Age", "600")
        self.send_header("Content-Length", "0")
        self.send_header("Connection", "close")
        self.end_headers()
        self.close_connection = True

    def do_GET(self):
        if not self.host_allowed():
            self.send_json(403, {"ok": False, "error": "Host no permitido."})
            return
        parsed = urllib.parse.urlsplit(self.path)
        path = parsed.path
        query = urllib.parse.parse_qs(parsed.query)

        def arg(name):
            values = query.get(name)
            return values[0] if values else ""

        if path == "/health":
            self.send_json(200, {"ok": True, "service": "dave-phone-bridge", "version": 2})
            return

        if path == "/auto":
            if not origin_allowed(self.headers.get("Origin")):
                self.send_json(403, {"ok": False, "error": "Origen no permitido."})
                return
            remembered = read_config()
            if remembered:
                self.send_json(200, {"ok": True, "configured": True, "address": remembered[0], "code": remembered[1]})
            else:
                self.send_json(200, {"ok": True, "configured": False})
            return

        try:
            host, port, code = parse_target(arg("address"), arg("code"))
        except ValueError as exc:
            self.send_json(400, {"ok": False, "error": str(exc)})
            return

        if path == "/songs":
            self.proxy_songs(host, port, code)
            return
        if path.startswith("/stream/"):
            song_id = path[len("/stream/"):]
            if not ID_RE.match(song_id):
                self.send_json(400, {"ok": False, "error": "ID de canción no válido."})
                return
            self.proxy_stream(host, port, code, song_id)
            return
        self.send_json(404, {"ok": False, "error": "Ruta no encontrada."})

    def proxy_songs(self, host, port, code):
        conn = None
        resp = None
        try:
            conn = http.client.HTTPConnection(host, port, timeout=12)
            conn.request("GET", "/api/songs?code=" + urllib.parse.quote(code))
            resp = conn.getresponse()
            body = resp.read(4 * 1024 * 1024)
        except Exception:
            self.send_json(502, {"ok": False, "error": "No se pudo conectar con el celular. Revisa que siga abierto el Servidor WiFi y que ambos estén en la misma WiFi."})
            return
        finally:
            if conn is not None:
                try:
                    conn.close()
                except Exception:
                    pass
        if resp.status == 401:
            self.send_json(401, {"ok": False, "error": "Código incorrecto. Mira el código de 4 dígitos que muestra la app."})
            return
        if resp.status == 429:
            self.send_json(429, {"ok": False, "error": "Demasiados intentos fallidos. Espera unos minutos y vuelve a intentarlo."})
            return
        if resp.status != 200:
            self.send_json(502, {"ok": False, "error": "El Servidor WiFi del celular respondió con error (%d)." % resp.status})
            return
        try:
            songs = json.loads(body.decode("utf-8"))
        except Exception:
            self.send_json(502, {"ok": False, "error": "El Servidor WiFi del celular devolvió una lista no válida."})
            return
        if not isinstance(songs, list):
            self.send_json(502, {"ok": False, "error": "El Servidor WiFi del celular devolvió una lista no válida."})
            return
        if origin_allowed(self.headers.get("Origin")):
            remember_target(host, port, code)
        self.send_json(200, {"ok": True, "songs": songs})

    def proxy_stream(self, host, port, code, song_id):
        conn = None
        resp = None
        try:
            conn = http.client.HTTPConnection(host, port, timeout=30)
            headers = {"Accept": "audio/*,*/*"}
            range_header = self.headers.get("Range")
            if range_header:
                headers["Range"] = range_header
            conn.request("GET", "/stream/" + song_id + "?code=" + urllib.parse.quote(code), headers=headers)
            resp = conn.getresponse()
        except Exception:
            if conn is not None:
                try:
                    conn.close()
                except Exception:
                    pass
            self.send_json(502, {"ok": False, "error": "No se pudo conectar con el celular para transmitir el audio."})
            return

        try:
            if resp.status not in (200, 206):
                try:
                    detail = resp.read(MAX_ERROR_BYTES)
                except Exception:
                    detail = b""
                try:
                    payload = json.loads(detail.decode("utf-8"))
                    message = payload.get("error") or "No se pudo leer la canción."
                except Exception:
                    message = "No se pudo leer la canción."
                self.send_json(resp.status if resp.status in (400, 401, 403, 404, 416, 429) else 502,
                               {"ok": False, "error": message})
                return

            self.send_response(resp.status)
            self.cors_headers()
            content_type = resp.getheader("Content-Type") or "application/octet-stream"
            self.send_header("Content-Type", content_type)
            self.send_header("Cache-Control", "no-store")
            self.send_header("X-Content-Type-Options", "nosniff")
            for header in ("Content-Length", "Content-Range", "Accept-Ranges", "Last-Modified"):
                value = resp.getheader(header)
                if value:
                    self.send_header(header, value)
            self.send_header("Connection", "close")
            self.end_headers()
            self.close_connection = True
            try:
                while True:
                    chunk = resp.read(64 * 1024)
                    if not chunk:
                        break
                    self.wfile.write(chunk)
            except (BrokenPipeError, ConnectionResetError, TimeoutError, OSError):
                pass
        finally:
            try:
                resp.close()
            except Exception:
                pass
            if conn is not None:
                try:
                    conn.close()
                except Exception:
                    pass


class BridgeServer(ThreadingHTTPServer):
    daemon_threads = True
    allow_reuse_address = True


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--host", default="127.0.0.1", help="Interfaz local (por defecto 127.0.0.1)")
    parser.add_argument("--port", type=int, default=DEFAULT_PORT, help="Puerto local (por defecto 8788)")
    args = parser.parse_args()
    if args.host not in ("127.0.0.1", "localhost"):
        print("Aviso: el puente debe escuchar solo en loopback (127.0.0.1).", file=sys.stderr)
        return 2
    try:
        server = BridgeServer((args.host if args.host != "localhost" else "127.0.0.1", args.port), BridgeHandler)
    except OSError as exc:
        print(f"No se pudo abrir 127.0.0.1:{args.port}: {exc}", file=sys.stderr)
        return 1
    print(f"DaVE puente del celular listo en http://127.0.0.1:{args.port}", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()
    return 0


if __name__ == "__main__":
    sys.exit(main())
