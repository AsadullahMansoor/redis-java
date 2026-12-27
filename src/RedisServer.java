import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Minimal Redis-compatible TCP server using Java 21 virtual threads.
 */
public final class RedisServer {
    private final int port;
    private final RedisStore store = new RedisStore();
    private volatile boolean running = true;
    private ServerSocket serverSocket;

    public RedisServer(int port) {
        this.port = port;
    }

    public int getLocalPort() {
        return serverSocket != null ? serverSocket.getLocalPort() : port;
    }

    public void start() throws IOException {
        serverSocket = new ServerSocket(port);
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            while (running) {
                try {
                    Socket client = serverSocket.accept();
                    executor.submit(() -> handleClient(client));
                } catch (IOException e) {
                    if (running) throw e;
                }
            }
        }
    }

    public void stop() throws IOException {
        running = false;
        if (serverSocket != null && !serverSocket.isClosed()) {
            serverSocket.close();
        }
    }

    private void handleClient(Socket client) {
        try (client;
             BufferedInputStream in = new BufferedInputStream(client.getInputStream());
             OutputStream out = client.getOutputStream()) {
            List<String> args;
            while ((args = RespParser.readCommand(in)) != null) {
                if (args.isEmpty()) continue;
                byte[] response = execute(args);
                out.write(response);
                out.flush();
                if ("QUIT".equalsIgnoreCase(args.get(0))) {
                    break;
                }
            }
        } catch (IOException ignored) {
            // Client disconnected
        }
    }

    byte[] execute(List<String> args) {
        String cmd = args.get(0).toUpperCase(Locale.ROOT);
        return switch (cmd) {
            case "PING" -> args.size() > 1
                ? RespParser.bulkString(args.get(1))
                : RespParser.simpleString("PONG");
            case "ECHO" -> args.size() >= 2
                ? RespParser.bulkString(args.get(1))
                : RespParser.error("wrong number of arguments for 'echo' command");
            case "SET" -> handleSet(args);
            case "GET" -> args.size() == 2
                ? RespParser.bulkString(store.get(args.get(1)))
                : RespParser.error("wrong number of arguments for 'get' command");
            case "DEL" -> args.size() >= 2
                ? RespParser.integer(store.del(args.subList(1, args.size())))
                : RespParser.error("wrong number of arguments for 'del' command");
            case "EXISTS" -> args.size() >= 2
                ? RespParser.integer(store.exists(args.subList(1, args.size())))
                : RespParser.error("wrong number of arguments for 'exists' command");
            case "TTL" -> args.size() == 2
                ? RespParser.integer(store.ttlSeconds(args.get(1)))
                : RespParser.error("wrong number of arguments for 'ttl' command");
            case "KEYS" -> RespParser.array(store.keys());
            case "QUIT" -> RespParser.simpleString("OK");
            default -> RespParser.error("unknown command '" + args.get(0) + "'");
        };
    }

    private byte[] handleSet(List<String> args) {
        if (args.size() < 3) {
            return RespParser.error("wrong number of arguments for 'set' command");
        }
        long ttlMillis = 0;
        if (args.size() == 5) {
            String opt = args.get(3).toUpperCase(Locale.ROOT);
            long val;
            try {
                val = Long.parseLong(args.get(4));
            } catch (NumberFormatException e) {
                return RespParser.error("value is not an integer or out of range");
            }
            if ("PX".equals(opt)) {
                ttlMillis = val;
            } else if ("EX".equals(opt)) {
                try {
                    ttlMillis = Math.multiplyExact(val, 1000L);
                } catch (ArithmeticException e) {
                    return RespParser.error("invalid expire time in 'set' command");
                }
            } else {
                return RespParser.error("syntax error");
            }
            if (ttlMillis <= 0 ||
                ttlMillis > Long.MAX_VALUE - System.currentTimeMillis()) {
                return RespParser.error("invalid expire time in 'set' command");
            }
        } else if (args.size() != 3) {
            return RespParser.error("syntax error");
        }
        store.set(args.get(1), args.get(2), ttlMillis);
        return RespParser.simpleString("OK");
    }

    public static void main(String[] args) throws IOException {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : 6379;
        System.out.println("redis-java listening on port " + port);
        new RedisServer(port).start();
    }
}
