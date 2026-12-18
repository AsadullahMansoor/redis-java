import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Minimal RESP2 parser supporting arrays, bulk strings, and inline commands.
 */
public final class RespParser {
    private RespParser() {}

    public static List<String> readCommand(BufferedInputStream in) throws IOException {
        int first = in.read();
        if (first == -1) {
            return null;
        }
        while (first == '\r' || first == '\n') {
            first = in.read();
            if (first == -1) return null;
        }

        if (first == '*') {
            int count = Integer.parseInt(readLine(in));
            if (count <= 0) return List.of();
            List<String> args = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                int prefix = in.read();
                if (prefix != '$') {
                    throw new IOException("Expected bulk string '$' but got: " + (char) prefix);
                }
                int len = Integer.parseInt(readLine(in));
                if (len < 0) {
                    args.add(null);
                } else {
                    byte[] buf = in.readNBytes(len);
                    if (buf.length < len) throw new EOFException("Unexpected EOF in bulk string");
                    expectCrlf(in);
                    args.add(new String(buf, StandardCharsets.UTF_8));
                }
            }
            return args;
        }

        // Inline command fallback (e.g. from nc/telnet)
        String rest = readLine(in);
        String line = ((char) first) + rest;
        String[] parts = line.trim().split("\\s+");
        return List.of(parts);
    }

    private static String readLine(BufferedInputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int prev = -1;
        int cur;
        while ((cur = in.read()) != -1) {
            if (prev == '\r' && cur == '\n') {
                byte[] bytes = out.toByteArray();
                return new String(bytes, 0, bytes.length - 1, StandardCharsets.UTF_8);
            }
            out.write(cur);
            prev = cur;
        }
        throw new EOFException("Unexpected EOF while reading line");
    }

    private static void expectCrlf(BufferedInputStream in) throws IOException {
        int r = in.read();
        int n = in.read();
        if (r != '\r' || n != '\n') {
            throw new IOException("Expected CRLF after bulk string");
        }
    }

    public static byte[] simpleString(String s) {
        return ("+" + s + "\r\n").getBytes(StandardCharsets.UTF_8);
    }

    public static byte[] error(String msg) {
        return ("-ERR " + msg + "\r\n").getBytes(StandardCharsets.UTF_8);
    }

    public static byte[] integer(long n) {
        return (":" + n + "\r\n").getBytes(StandardCharsets.UTF_8);
    }

    public static byte[] bulkString(String s) {
        if (s == null) {
            return "$-1\r\n".getBytes(StandardCharsets.UTF_8);
        }
        byte[] data = s.getBytes(StandardCharsets.UTF_8);
        byte[] header = ("$" + data.length + "\r\n").getBytes(StandardCharsets.UTF_8);
        byte[] crlf = "\r\n".getBytes(StandardCharsets.UTF_8);
        byte[] out = new byte[header.length + data.length + crlf.length];
        System.arraycopy(header, 0, out, 0, header.length);
        System.arraycopy(data, 0, out, header.length, data.length);
        System.arraycopy(crlf, 0, out, header.length + data.length, crlf.length);
        return out;
    }

    public static byte[] array(List<String> items) {
        StringBuilder sb = new StringBuilder();
        sb.append('*').append(items.size()).append("\r\n");
        for (String item : items) {
            byte[] data = item.getBytes(StandardCharsets.UTF_8);
            sb.append('$').append(data.length).append("\r\n").append(item).append("\r\n");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }
}
