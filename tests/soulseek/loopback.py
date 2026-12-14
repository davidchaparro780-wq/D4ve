"""Run from the project root after compileDebugKotlin. No public accounts or network needed."""
import hashlib, io, math, os, socket, struct, subprocess, tempfile, wave, zlib
from pathlib import Path

LOCAL = '127.0.0.1'
def i(n): return struct.pack('<I', n)
def q(n): return struct.pack('<Q', n)
def s(text):
    raw = text.encode()
    return i(len(raw)) + raw

def frame(code, data, init=False):
    body = (bytes([code]) if init else i(code)) + data
    return i(len(body)) + body

def take(sock, n):
    data = b''
    while len(data) < n:
        chunk = sock.recv(n - len(data))
        if not chunk: raise EOFError('Incomplete TCP frame')
        data += chunk
    return data

def read(sock):
    size, = struct.unpack('<I', take(sock, 4))
    return take(sock, size)

def listen():
    server = socket.socket()
    server.settimeout(25)
    server.bind((LOCAL, 0))
    server.listen()
    return server

def port(server): return server.getsockname()[1]

def audio():
    buf = io.BytesIO()
    with wave.open(buf, 'wb') as w:
        w.setparams((1, 2, 44100, 0, 'NONE', ''))
        w.writeframes(b''.join(struct.pack('<h', int(8000*math.sin(n*440*math.tau/44100))) for n in range(88200)))
    return buf.getvalue()

WAV = audio()
PEER = s('peer')
NAME = s('Music\\DaVE + prueba – canción.wav')
ADDR = socket.inet_aton(LOCAL)[::-1]

def exercise(server, stage):
    with server.accept()[0] as conn, listen() as remote:
        conn.settimeout(15)
        assert read(conn) == i(1)+s('listener')+s('test')+i(177)+s(hashlib.md5(b'listenertest').hexdigest())+i(1)
        conn.sendall(frame(1,b'\x01'+s('welcome')+ADDR+s('')+i(0)))
        wait = read(conn)
        assert wait[:4] == i(2)
        client = (LOCAL, struct.unpack('<I',wait[4:])[0])
        req = read(conn)
        if stage == 0:
            assert req[:4] == i(26) and req[8:] == s('dave test')
            def response(token):
                raw = PEER+token+i(1)+b'\x01'+NAME+q(len(WAV))+s('')+i(1)+i(1)+i(2)+b'\x01'+i(10000)+i(0)
                return frame(9,zlib.compress(raw))
            with socket.create_connection(client) as direct:
                direct.sendall(frame(1,PEER+s('P')+i(0),True)+response(i(0xffffffff)))
            conn.sendall(frame(18,PEER+s('P')+ADDR+i(port(remote))+i(22)+b'\0'+i(0)+i(0)))
            with remote.accept()[0] as peer:
                assert read(peer) == b'\0'+i(22)
                msg = response(req[4:8])
                peer.sendall(msg[:3])
                peer.sendall(msg[3:])
            while conn.recv(1024): pass
            return
        assert req == i(3)+PEER
        reverse = stage == 2
        conn.sendall(frame(3,PEER+ADDR+i(0 if reverse else port(remote))+i(0)+i(0)))
        if reverse:
            ask = read(conn)
            assert ask[:4] == i(18) and ask[8:] == PEER+s('P')
            peer = socket.create_connection(client)
            peer.sendall(frame(0,ask[4:8],True))
        else:
            peer = remote.accept()[0]
            assert read(peer) == b'\1'+s('listener')+s('P')+i(0)
        with peer:
            peer.settimeout(8)
            assert read(peer) == i(43)+NAME
            peer.sendall(frame(40,i(1)+i(333)+NAME+q(len(WAV))))
            assert read(peer) == i(41)+i(333)+b'\1'
            if reverse:
                conn.sendall(frame(18,PEER+s('F')+ADDR+i(port(remote))+i(44)+b'\0'+i(0)+i(0)))
                stream = remote.accept()[0]
                assert read(stream) == b'\0'+i(44)
            else:
                stream = socket.create_connection(client)
                stream.sendall(frame(1,PEER+s('F')+i(0),True))
            with stream:
                stream.settimeout(8)
                stream.sendall(i(333))
                assert take(stream,8) == q(0)
                stream.sendall(WAV[:40000] if stage == 3 else WAV)
            while conn.recv(1024): pass

def run(cmd):
    with tempfile.TemporaryDirectory() as folder, listen() as server:
        proc = subprocess.Popen(cmd + [str(port(server)),folder])
        try:
            for stage in range(4): exercise(server, stage)
            assert proc.wait(timeout=10) == 0
            for n in range(2): assert (Path(folder)/f'{n}.wav').read_bytes() == WAV
            print(cmd[0], 'OK search, download, reverse download, truncated file rejected', hashlib.sha256(WAV).hexdigest())
        finally:
            if proc.poll() is None: proc.kill()
            proc.wait()

if __name__ == '__main__':
    lib = next((Path.home()/'.gradle/caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib/2.0.21').glob('*/kotlin-stdlib-2.0.21.jar'))
    run(['java', '-cp', 'app/build/tmp/kotlin-classes/debug'+os.pathsep+str(lib), 'tests/soulseek/Probe.java'])
    run(['node','tests/soulseek/probe.js'])
