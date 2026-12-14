"""Independent Nicotine+ peer, isolated profile, local rendezvous only. See README."""
from loopback import *
import sys, threading, time

def route(conn, peers, ready):
    with conn:
        login = read(conn)
        assert login[:4] == i(1)
        user = login[8:8+int.from_bytes(login[4:8],'little')].decode()
        conn.sendall(frame(1,b'\1'+s('welcome')+ADDR+s('')+b'\0'))
        while True:
            try: msg = read(conn)
            except (EOFError,ConnectionError): break
            code = int.from_bytes(msg[:4],'little')
            if code == 2:
                peers[user] = (conn, msg[4:8])
            elif code == 35 and user == 'peer' and msg[8:12] != i(0):
                ready.set()
            elif code == 26:
                peers['peer'][0].sendall(frame(26,s(user)+msg[4:]))
            elif code == 3:
                name = msg[8:].decode()
                if name in peers:
                    conn.sendall(frame(3,s(name)+ADDR+peers[name][1]+bytes(6)))
            elif code == 18:
                name = msg[12:12+int.from_bytes(msg[8:12],'little')].decode()
                peers[name][0].sendall(frame(18,s(user)+msg[12+len(name):]+ADDR+peers[user][1]+msg[4:8]+bytes(9)))

def check(cmd):
    with tempfile.TemporaryDirectory() as tmp, listen() as server:
        folder = Path(tmp)
        share = folder/'music'
        share.mkdir()
        (share/'dave test.wav').write_bytes(WAV)
        out = folder/'result'
        out.mkdir()
        with listen() as sock: peer_port = port(sock)
        config = folder/'config'
        config.write_text(f"""[server]
server = ('127.0.0.1', {port(server)})
login = peer
passw = test
portrange = ({peer_port}, {peer_port})
upnp = False
[transfers]
shared = [('Music', '{share}')]
""")
        env = dict(os.environ, HOME=tmp, XDG_CONFIG_HOME=tmp, XDG_DATA_HOME=tmp, PYTHONUNBUFFERED='1')
        peer = subprocess.Popen([sys.executable,'-m','pynicotine','-n','-b',LOCAL,'-c',str(config),'-u',tmp],
                                env=env, stdin=subprocess.DEVNULL)
        ready = threading.Event()
        peers = {}
        def accept():
            while True:
                try: conn = server.accept()[0]
                except OSError: return
                threading.Thread(target=route,args=(conn,peers,ready),daemon=True).start()
        threading.Thread(target=accept,daemon=True).start()
        try:
            assert ready.wait(12), 'Nicotine+ did not announce its share'
            time.sleep(.4)
            subprocess.run(cmd+[str(port(server)),str(out),'nicotine'],check=True,timeout=35)
            assert (out/'0.wav').read_bytes() == WAV
            print(cmd[0], 'OK Nicotine+ peer', hashlib.sha256(WAV).hexdigest())
        finally:
            peer.terminate()
            peer.wait(timeout=5)

if __name__ == '__main__':
    lib = next((Path.home()/'.gradle/caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib/2.0.21').glob('*/kotlin-stdlib-2.0.21.jar'))
    check(['java','-cp','app/build/tmp/kotlin-classes/debug'+os.pathsep+str(lib),'tests/soulseek/Probe.java'])
    check(['node','tests/soulseek/probe.js'])
