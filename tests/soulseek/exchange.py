"""Cross-client test. Local coordination only, real P2P sockets and disk writes."""
from loopback import *
import threading, time
peers, announced, ack = {}, set(), set()

def serve(conn):
    with conn:
        login = read(conn)
        user = login[8:8+int.from_bytes(login[4:8],'little')].decode()
        other = 'pc' if user == 'android' else 'android'
        conn.sendall(frame(1,b'\1'+s('welcome')+ADDR+s('')+b'\0'))
        while True:
            try: msg = read(conn)
            except (EOFError,ConnectionError): return
            code = int.from_bytes(msg[:4],'little')
            if code == 2:
                peers[user] = conn,msg[4:8]
            elif code == 35 and msg[8:12] == i(1):
                announced.add(user)
            elif code == 22:
                assert msg[4:].startswith(s(other))
                peers[other][0].sendall(frame(22,i(44)+i(0)+s(user)+msg[4+len(s(other)):]+b'\1'))
            elif code == 23 and msg[4:] == i(44):
                ack.add(user)
            elif code == 26:
                peers[other][0].sendall(frame(93,b'\3'+i(49)+s(user)+msg[4:]))
            elif code == 3:
                assert msg[4:] == s(other)
                conn.sendall(frame(3,s(other)+ADDR+peers[other][1]+bytes(6)))

def accept(server):
    while True:
        try: conn=server.accept()[0]
        except OSError: return
        threading.Thread(target=serve,args=(conn,),daemon=True).start()

with tempfile.TemporaryDirectory() as tmp, listen() as server:
    folder=Path(tmp)
    music=folder/'music'
    music.mkdir()
    (folder/'android.wav').write_bytes(WAV)
    (music/'desktop.wav').write_bytes(WAV)
    (music/'.hidden.wav').write_bytes(WAV)
    (music/'desktop.txt').write_bytes(WAV)
    (folder/'received-on-android.wav').write_bytes(WAV[:40000])
    threading.Thread(target=accept,args=(server,),daemon=True).start()
    lib = next((Path.home()/'.gradle/caches/modules-2/files-2.1/org.jetbrains.kotlin/kotlin-stdlib/2.0.21').glob('*/kotlin-stdlib-2.0.21.jar'))
    args=[str(port(server)),tmp]
    mobile=subprocess.Popen(['java','-cp','app/build/tmp/kotlin-classes/debug'+os.pathsep+str(lib),'tests/soulseek/Exchange.java']+args)
    try:
        for _ in range(100):
            if 'android' in announced: break
            time.sleep(.05)
        assert 'android' in announced
        subprocess.run(['node','tests/soulseek/exchange.js']+args, check=True, timeout=35)
        assert mobile.wait(5)==0
        assert ack==announced=={'pc','android'}
        for user in ack:
            assert (folder/f'received-on-{user}.wav').read_bytes()==WAV
        print('OK bidirectional chat, ACK, indexed shares, searches, uploads, PC pause/restart, resume at 40000 and 65536, both WAVs identical')
    finally:
        if mobile.poll() is None: mobile.kill()
        mobile.wait()
