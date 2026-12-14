import java.io.*;
import java.net.InetSocketAddress;
import java.util.List;
import com.auraplayer.data.repository.*;
import kotlin.Unit;

// Runs the Android build's actual transport classes against the local fixture.
class Probe {
    public static void main(String[] args) throws Exception {
        var address = new InetSocketAddress("127.0.0.1", Integer.parseInt(args[0]));
        List<PeerFile> files;
        try (var client = new DirectSoulseek("listener", "test", address)) {
            files = client.search("dave test", 25, args.length > 2 ? 4000 : 900);
        }
        if (files.size() != 1 || args.length == 2 && files.get(0).getDuration() != 2) throw new AssertionError(files);
        for (int i = 0; i < (args.length > 2 ? 1 : 3); i++) {
            try (var client = new DirectSoulseek("listener", "test", address);
                 var out = new ByteArrayOutputStream()) {
                client.download(files.get(0), out, (done, size) -> Unit.INSTANCE);
                if (i == 2) throw new AssertionError("truncated stream accepted");
                try (var f = new FileOutputStream(args[1] + "/" + i + ".wav")) { out.writeTo(f); }
            } catch (IOException e) {
                if (i != 2 || !e.getMessage().contains("incompleto")) throw e;
            }
        }
    }
}
