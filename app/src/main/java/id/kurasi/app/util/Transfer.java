package id.kurasi.app.util;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.Locale;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Pindah ke HP baru lewat Wi-Fi yang sama, tanpa internet. HP lama membuka sambungan di jaringan lokal dan
 * menampilkan QR berisi alamat dan kunci acak. HP baru memindai QR itu, membuktikan bahwa ia memegang kuncinya,
 * lalu menerima cadangan yang dienkripsi AES-GCM per potongan. Siapa pun di Wi-Fi yang sama tanpa QR itu tidak bisa
 * mengambil atau membaca isinya.
 */
public final class Transfer {
    private Transfer() {}

    public static final String PREFIX = "kurasi-pindah:";
    private static final byte[] MAGIC = {'K', 'R', 'S', '1'};
    private static final int NONCE = 16, TAG_BITS = 128, CHUNK = 64 * 1024, KEY = 16;
    private static final int READ_TIMEOUT_MS = 30_000, HANDSHAKE_TIMEOUT_MS = 10_000;
    /** Percobaan sambung dengan kunci salah sebelum HP lama berhenti menunggu. */
    private static final int MAX_BAD = 30;

    /** Isi QR: alamat HP lama dan kuncinya. */
    public static final class Ticket {
        public final String host;
        public final int port;
        final byte[] key;

        public Ticket(String host, int port, byte[] key) {
            this.host = host;
            this.port = port;
            this.key = key.clone();
        }

        public String encode() {
            return PREFIX + "1:" + host + ":" + port + ":" + hex(key);
        }

        /** null kalau [text] bukan QR pindah HP dari Kurasi. */
        public static Ticket parse(String text) {
            if (text == null) return null;
            String t = text.trim();
            if (!t.toLowerCase(Locale.ROOT).startsWith(PREFIX)) return null;
            String[] p = t.substring(PREFIX.length()).split(":");
            if (p.length != 4 || !"1".equals(p[0])) return null;
            try {
                int port = Integer.parseInt(p[2]);
                byte[] key = unhex(p[3]);
                if (key == null || port <= 0 || port > 65535 || key.length != KEY || !p[1].matches("[0-9.]{7,15}")) return null;
                return new Ticket(p[1], port, key);
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
    }

    static String hex(byte[] b) {
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format(Locale.ROOT, "%02x", x));
        return sb.toString();
    }

    /** null kalau bukan heksadesimal yang utuh. */
    static byte[] unhex(String s) {
        if (s == null || s.length() % 2 != 0) return null;
        byte[] out = new byte[s.length() / 2];
        for (int i = 0; i < out.length; i++) {
            int hi = Character.digit(s.charAt(i * 2), 16), lo = Character.digit(s.charAt(i * 2 + 1), 16);
            if (hi < 0 || lo < 0) return null;
            out[i] = (byte) (hi * 16 + lo);
        }
        return out;
    }

    public interface Source {
        /** Tulis seluruh isi ke [out]; boleh menutupnya. */
        void writeTo(OutputStream out) throws Exception;
    }

    public interface Progress {
        void bytes(long total);
    }

    public static byte[] newKey() {
        byte[] k = new byte[KEY];
        new SecureRandom().nextBytes(k);
        return k;
    }

    /** Alamat IPv4 HP ini di jaringan lokal (Wi-Fi atau hotspot), null kalau tidak tersambung ke jaringan lokal. */
    public static String localIp() {
        String fallback = null;
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback()) continue;
                String name = ni.getName().toLowerCase(Locale.ROOT);
                for (InetAddress a : Collections.list(ni.getInetAddresses())) {
                    if (!(a instanceof Inet4Address) || !a.isSiteLocalAddress()) continue;
                    String ip = a.getHostAddress();
                    if (name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan")) return ip;
                    if (fallback == null) fallback = ip;
                }
            }
        } catch (Exception ignored) {
            // tanpa izin membaca jaringan atau tidak ada jaringan
        }
        return fallback;
    }

    // ------------------------------------------------------------ kunci

    private static byte[] derive(byte[] key, String label) throws GeneralSecurityException {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        md.update(label.getBytes(StandardCharsets.US_ASCII));
        md.update(key);
        return md.digest();
    }

    private static byte[] mac(byte[] key, String label, byte[] a, byte[] b) throws GeneralSecurityException {
        Mac m = Mac.getInstance("HmacSHA256");
        m.init(new SecretKeySpec(derive(key, "kurasi-mac"), "HmacSHA256"));
        m.update(label.getBytes(StandardCharsets.US_ASCII));
        m.update(a);
        m.update(b);
        return m.doFinal();
    }

    private static SecretKeySpec encKey(byte[] key) throws GeneralSecurityException {
        byte[] d = derive(key, "kurasi-enc");
        return new SecretKeySpec(d, 0, 16, "AES");
    }

    private static byte[] iv(long counter) {
        return ByteBuffer.allocate(12).putInt(0).putLong(counter).array();
    }

    private static byte[] aad(byte[] serverNonce, byte[] clientNonce, boolean last) {
        byte[] out = new byte[NONCE * 2 + 1];
        System.arraycopy(serverNonce, 0, out, 0, NONCE);
        System.arraycopy(clientNonce, 0, out, NONCE, NONCE);
        out[NONCE * 2] = (byte) (last ? 1 : 0);
        return out;
    }

    // ------------------------------------------------------------ HP lama

    /** Sambungan di HP lama yang menunggu satu HP baru. Tutup kapan saja untuk berhenti. */
    public static final class Server implements Closeable {
        private final ServerSocket socket;
        private final byte[] key;
        private volatile boolean closed;

        public Server(byte[] key) throws IOException {
            this.key = key.clone();
            socket = new ServerSocket();
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(0));
        }

        public int port() {
            return socket.getLocalPort();
        }

        /**
         * Tunggu HP baru sampai [timeoutMs], lalu kirim isi [src]. true kalau terkirim utuh; false kalau waktu habis,
         * ditutup, atau terlalu banyak percobaan dengan kunci salah. Sambungan yang gagal di tengah melempar IOException.
         */
        public boolean serve(Source src, long timeoutMs, Progress progress) throws IOException {
            long deadline = System.currentTimeMillis() + timeoutMs;
            int bad = 0;
            socket.setSoTimeout(1000);
            while (!closed && System.currentTimeMillis() < deadline && bad < MAX_BAD) {
                Socket s;
                try {
                    s = socket.accept();
                } catch (SocketTimeoutException e) {
                    continue;
                } catch (IOException e) {
                    if (closed) return false;
                    throw e;
                }
                try (Socket client = s) {
                    // sambungan asing tidak boleh menahan HP baru terlalu lama
                    client.setSoTimeout(HANDSHAKE_TIMEOUT_MS);
                    byte[][] nonces;
                    try {
                        nonces = handshake(client);
                    } catch (IOException e) {
                        nonces = null;
                    }
                    if (nonces == null) {
                        bad++;
                        continue;
                    }
                    client.setSoTimeout(READ_TIMEOUT_MS);
                    send(client, nonces, src, progress);
                    return true;
                } catch (GeneralSecurityException e) {
                    throw new IOException("Enkripsi tidak tersedia", e);
                }
            }
            return false;
        }

        /** {nonce server, nonce klien} kalau klien memegang kunci yang benar; null kalau tidak. */
        private byte[][] handshake(Socket client) throws IOException, GeneralSecurityException {
            DataInputStream in = new DataInputStream(client.getInputStream());
            OutputStream out = client.getOutputStream();
            byte[] magic = new byte[MAGIC.length];
            byte[] clientNonce = new byte[NONCE];
            try {
                in.readFully(magic);
                if (!MessageDigest.isEqual(magic, MAGIC)) return null;
                in.readFully(clientNonce);
                byte[] serverNonce = new byte[NONCE];
                new SecureRandom().nextBytes(serverNonce);
                out.write(serverNonce);
                out.flush();
                byte[] proof = new byte[32];
                in.readFully(proof);
                if (!MessageDigest.isEqual(proof, mac(key, "auth", serverNonce, clientNonce))) return null;
                out.write(mac(key, "ok", clientNonce, serverNonce));
                out.flush();
                return new byte[][]{serverNonce, clientNonce};
            } catch (EOFException | SocketTimeoutException e) {
                return null;
            }
        }

        private void send(Socket client, byte[][] nonces, Source src, Progress progress)
                throws IOException, GeneralSecurityException {
            FrameOutput frames = new FrameOutput(new DataOutputStream(client.getOutputStream()), encKey(key),
                    nonces[0], nonces[1], progress);
            try {
                src.writeTo(frames);
            } catch (IOException e) {
                throw e;
            } catch (Exception e) {
                throw new IOException("Cadangan gagal dibuat", e);
            }
            frames.close();
            // tunggu HP baru menutup sambungan, tanda semua potongan sudah terbaca
            try {
                //noinspection ResultOfMethodCallIgnored
                client.getInputStream().read();
            } catch (IOException ignored) {
                // HP baru sudah menutup sambungan
            }
        }

        @Override
        public void close() {
            closed = true;
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    /** Memotong isi menjadi bagian terenkripsi; potongan terakhir yang kosong menandai isinya sudah utuh. */
    private static final class FrameOutput extends OutputStream {
        private final DataOutputStream out;
        private final SecretKeySpec key;
        private final byte[] serverNonce, clientNonce;
        private final Progress progress;
        private final ByteArrayOutputStream buf = new ByteArrayOutputStream(CHUNK);
        private long counter, total;
        private boolean finished;

        FrameOutput(DataOutputStream out, SecretKeySpec key, byte[] serverNonce, byte[] clientNonce, Progress p) {
            this.out = out;
            this.key = key;
            this.serverNonce = serverNonce;
            this.clientNonce = clientNonce;
            this.progress = p;
        }

        @Override
        public void write(int b) throws IOException {
            write(new byte[]{(byte) b}, 0, 1);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            if (finished) throw new IOException("Sudah selesai");
            while (len > 0) {
                int n = Math.min(len, CHUNK - buf.size());
                buf.write(b, off, n);
                off += n;
                len -= n;
                if (buf.size() == CHUNK) frame(false);
            }
        }

        private void frame(boolean last) throws IOException {
            try {
                Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv(counter++)));
                c.updateAAD(aad(serverNonce, clientNonce, last));
                byte[] plain = buf.toByteArray();
                byte[] sealed = c.doFinal(plain);
                out.writeByte(last ? 1 : 0);
                out.writeInt(sealed.length);
                out.write(sealed);
                total += plain.length;
                buf.reset();
                if (progress != null) progress.bytes(total);
            } catch (GeneralSecurityException e) {
                throw new IOException("Enkripsi gagal", e);
            }
        }

        @Override
        public void flush() throws IOException {
            out.flush();
        }

        @Override
        public void close() throws IOException {
            if (finished) return;
            if (buf.size() > 0) frame(false);
            frame(true);
            finished = true;
            out.flush();
        }
    }

    // ------------------------------------------------------------ HP baru

    /**
     * Sambung ke HP lama di [t], lalu tulis isinya ke [out]. Mengembalikan jumlah byte yang diterima.
     * Melempar IOException kalau tidak tersambung, kuncinya ditolak, isinya rusak, atau sambungan putus sebelum utuh.
     */
    public static long receive(Ticket t, OutputStream out, Progress progress, int connectTimeoutMs) throws IOException {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(t.host, t.port), connectTimeoutMs);
            s.setSoTimeout(READ_TIMEOUT_MS);
            DataInputStream in = new DataInputStream(s.getInputStream());
            OutputStream o = s.getOutputStream();
            byte[] clientNonce = new byte[NONCE];
            new SecureRandom().nextBytes(clientNonce);
            o.write(MAGIC);
            o.write(clientNonce);
            o.flush();
            byte[] serverNonce = new byte[NONCE];
            in.readFully(serverNonce);
            o.write(mac(t.key, "auth", serverNonce, clientNonce));
            o.flush();
            byte[] ok = new byte[32];
            try {
                in.readFully(ok);
            } catch (EOFException e) {
                throw new IOException("HP lama menolak sambungan. Pindai ulang QR terbarunya.");
            }
            if (!MessageDigest.isEqual(ok, mac(t.key, "ok", clientNonce, serverNonce))) {
                throw new IOException("Jawaban HP lama tidak cocok dengan QR-nya");
            }
            SecretKeySpec key = encKey(t.key);
            long counter = 0, total = 0;
            while (true) {
                int flag, len;
                byte[] sealed;
                try {
                    flag = in.readUnsignedByte();
                    len = in.readInt();
                    if (flag > 1 || len < TAG_BITS / 8 || len > CHUNK + TAG_BITS / 8) throw new IOException("Data rusak");
                    sealed = new byte[len];
                    in.readFully(sealed);
                } catch (EOFException e) {
                    throw new IOException("Sambungan terputus sebelum semua data terkirim");
                }
                // tanda potongan terakhir ikut dikunci lewat AAD, jadi tidak bisa dipalsukan untuk memotong isinya
                boolean last = flag == 1;
                byte[] plain;
                try {
                    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
                    c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv(counter)));
                    c.updateAAD(aad(serverNonce, clientNonce, last));
                    plain = c.doFinal(sealed);
                } catch (javax.crypto.BadPaddingException e) {
                    throw new IOException("Data rusak atau bukan dari HP lama itu");
                }
                counter++;
                if (last) {
                    if (plain.length != 0) throw new IOException("Data rusak");
                    out.flush();
                    return total;
                }
                out.write(plain);
                total += plain.length;
                if (progress != null) progress.bytes(total);
            }
        } catch (GeneralSecurityException e) {
            throw new IOException("Enkripsi tidak tersedia", e);
        }
    }

    /** Teks ukuran: "820 KB", "12,4 MB". */
    public static String size(long bytes) {
        if (bytes < 1024 * 1024) return Math.max(1, bytes / 1024) + " KB";
        return String.format(new Locale("id", "ID"), "%.1f MB", bytes / (1024.0 * 1024));
    }
}
