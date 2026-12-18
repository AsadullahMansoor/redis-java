import java.io.ByteArrayInputStream;
import java.io.BufferedInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;

public final class RedisServerTest {
    private static void assertEquals(Object expected, Object actual, String msg) {
        if (!expected.equals(actual)) {
            throw new AssertionError(msg + " — expected: " + expected + ", got: " + actual);
        }
    }

    private static void testRespParser() throws Exception {
        String raw = "*3\r\n$3\r\nSET\r\n$3\r\nfoo\r\n$3\r\nbar\r\n";
        BufferedInputStream in = new BufferedInputStream(
            new ByteArrayInputStream(raw.getBytes(StandardCharsets.UTF_8))
        );
        List<String> cmd = RespParser.readCommand(in);
        assertEquals(List.of("SET", "foo", "bar"), cmd, "RESP array parse");
    }

    private static void testStoreTtl() throws Exception {
        RedisStore store = new RedisStore();
        store.set("temp", "123", 60);
        assertEquals("123", store.get("temp"), "Key should exist before TTL");
        Thread.sleep(90);
        if (store.get("temp") != null) {
            throw new AssertionError("Key should expire after TTL");
        }
    }

    private static void testTcpServer() throws Exception {
        RedisServer server = new RedisServer(0);
        Thread t = new Thread(() -> {
            try {
                server.start();
            } catch (Exception ignored) {}
        });
        t.setDaemon(true);
        t.start();
        Thread.sleep(100);

        try (Socket socket = new Socket("127.0.0.1", server.getLocalPort());
             OutputStream out = socket.getOutputStream();
             InputStream in = socket.getInputStream()) {
            out.write("*1\r\n$4\r\nPING\r\n".getBytes(StandardCharsets.UTF_8));
            out.flush();
            byte[] buf = new byte[64];
            int n = in.read(buf);
            String reply = new String(buf, 0, n, StandardCharsets.UTF_8);
            assertEquals("+PONG\r\n", reply, "PING over TCP");
        } finally {
            server.stop();
        }
    }

    public static void main(String[] args) throws Exception {
        testRespParser();
        testStoreTtl();
        testTcpServer();
        System.out.println("All 3 redis-java tests passed.");
    }
}
