import java.io.*;
import java.net.InetSocketAddress;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import com.auraplayer.data.repository.*;
import kotlin.Unit;

class Exchange {
    public static void main(String[] args) throws Exception {
        var server = new InetSocketAddress("127.0.0.1", Integer.parseInt(args[0]));
        var folder = Path.of(args[1]);
        byte[] audio = Files.readAllBytes(folder.resolve("android.wav"));
        try (var client = new DirectSoulseek("android", "test", server)) {
            var chat = new CompletableFuture<String>();
            client.setMessage((peer, text) -> { chat.complete(peer + "/" + text); return Unit.INSTANCE; });
            client.login();
            client.share(Map.of("Audio 1\\android.wav",new SharedAudio(audio.length, () -> new ByteArrayInputStream(audio))));
            if (!"pc/hola móvil".equals(chat.get(12, TimeUnit.SECONDS))) throw new AssertionError();
            client.chat("pc","hola PC");
            var files = client.search("desktop", 10, 1500);
            if (files.size() != 1) throw new AssertionError(files);
            var part = folder.resolve("received-on-android.wav");
            try (var out = new FileOutputStream(part.toFile(), true)) {
                client.download(files.get(0), out, (n, total) -> Unit.INSTANCE, Files.size(part));
            }
            Files.createFile(folder.resolve("android-ready"));
            for (int i=0; i<300 && !Files.exists(folder.resolve("pc-ready")); i++) Thread.sleep(100);
            client.share(Map.of());
        }
    }
}
