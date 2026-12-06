package id.kurasi.app.util;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Berkas terkunci kata sandi, dipakai untuk cadangan. Kuncinya diturunkan dari kata sandi dengan PBKDF2-HMAC-SHA256,
 * lalu isinya dienkripsi AES-GCM per potongan 64 KB, supaya cadangan berisi banyak foto tidak perlu dimuat utuh ke
 * memori. Urutan potongan dan akhir berkas ikut dikunci, jadi berkas yang dipotong atau diacak tidak lolos.
 *
 * <pre>
 * header : "KURASIENC" | versi (1 byte) | iterasi (int) | salt (16) | nonce (8)
 * potongan: penanda (1 byte, 1 = terakhir) | panjang (int) | AES-GCM(isi), IV = nonce | nomor potongan
 * </pre>
 */
public final class SealedFile {
    private SealedFile() {}

    private static final byte[] MAGIC = "KURASIENC".getBytes(StandardCharsets.US_ASCII);
    private static final int VERSION = 1;
    static final int ITERATIONS = 120_000;
    private static final int SALT = 16, NONCE = 8, TAG_BITS = 128, TAG = TAG_BITS / 8;
    private static final int HEADER = MAGIC.length + 1 + 4 + SALT + NONCE;
    static final int CHUNK = 64 * 1024;
    /** Batas iterasi yang diterima dari header, supaya berkas aneh tidak membuat HP bekerja berjam-jam. */
    private static final int MAX_ITERATIONS = 5_000_000;
    /** Kata sandi paling pendek yang diterima saat mengunci. */
    public static final int MIN_PASSWORD = 6;

    /** Kata sandi salah, atau berkasnya diubah sejak dikunci (keduanya tidak bisa dibedakan). */
    public static final class WrongPassword extends IOException {
        WrongPassword() {
            super("Kata sandi salah");
        }
    }

    /** Apakah [head] (byte awal berkas) adalah berkas terkunci. Butuh sedikitnya 9 byte. */
    public static boolean isSealed(byte[] head, int length) {
        if (head == null || length < MAGIC.length) return false;
        for (int i = 0; i < MAGIC.length; i++) if (head[i] != MAGIC[i]) return false;
        return true;
    }

    public static int magicLength() {
        return MAGIC.length;
    }

    /** Aliran yang mengunci semua yang ditulis ke [out]. Tutup aliran ini supaya potongan terakhir tertulis. */
    public static OutputStream seal(OutputStream out, char[] password) throws IOException {
        return seal(out, password, ITERATIONS);
    }

    static OutputStream seal(OutputStream out, char[] password, int iterations) throws IOException {
        SecureRandom rnd = new SecureRandom();
        byte[] salt = new byte[SALT], nonce = new byte[NONCE];
        rnd.nextBytes(salt);
        rnd.nextBytes(nonce);
        ByteBuffer h = ByteBuffer.allocate(HEADER);
        h.put(MAGIC).put((byte) VERSION).putInt(iterations).put(salt).put(nonce);
        byte[] header = h.array();
        out.write(header);
        return new Writer(out, key(password, salt, iterations), nonce, header);
    }

    /** Aliran yang membuka isi [in]. Kata sandi yang salah ketahuan saat potongan pertama dibaca. */
    public static InputStream open(InputStream in, char[] password) throws IOException {
        DataInputStream d = new DataInputStream(in);
        byte[] header = new byte[HEADER];
        try {
            d.readFully(header);
        } catch (EOFException e) {
            throw new IOException("Berkas terkunci tidak utuh");
        }
        if (!isSealed(header, header.length)) throw new IOException("Bukan berkas terkunci Kurasi");
        ByteBuffer h = ByteBuffer.wrap(header);
        h.position(MAGIC.length);
        int version = h.get();
        if (version != VERSION) throw new IOException("Versi berkas terkunci tidak dikenal");
        int iterations = h.getInt();
        if (iterations < 1 || iterations > MAX_ITERATIONS) throw new IOException("Berkas terkunci rusak");
        byte[] salt = new byte[SALT], nonce = new byte[NONCE];
        h.get(salt);
        h.get(nonce);
        return new Reader(d, key(password, salt, iterations), nonce, header);
    }

    // ------------------------------------------------------------------ kunci

    /** PBKDF2-HMAC-SHA256, 32 byte. Ditulis sendiri supaya hasilnya sama di semua versi Android. */
    static byte[] key(char[] password, byte[] salt, int iterations) throws IOException {
        byte[] pw = utf8(password);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            // HMAC butuh kunci tidak kosong; kata sandi kosong ditolak di layar sebelum sampai ke sini
            mac.init(new SecretKeySpec(pw.length == 0 ? new byte[1] : pw, "HmacSHA256"));
            byte[] block = new byte[salt.length + 4];
            System.arraycopy(salt, 0, block, 0, salt.length);
            block[salt.length + 3] = 1;
            byte[] u = mac.doFinal(block);
            byte[] out = u.clone();
            for (int i = 1; i < iterations; i++) {
                u = mac.doFinal(u);
                for (int k = 0; k < out.length; k++) out[k] ^= u[k];
            }
            return out;
        } catch (GeneralSecurityException e) {
            throw new IOException("Enkripsi tidak tersedia di HP ini", e);
        } finally {
            Arrays.fill(pw, (byte) 0);
        }
    }

    private static byte[] utf8(char[] password) {
        ByteBuffer b = StandardCharsets.UTF_8.encode(CharBuffer.wrap(password == null ? new char[0] : password));
        byte[] out = new byte[b.remaining()];
        b.get(out);
        if (b.hasArray()) Arrays.fill(b.array(), (byte) 0);
        return out;
    }

    private static byte[] crypt(int mode, byte[] key, byte[] nonce, int counter, byte[] header, int flag,
                                byte[] data, int off, int len) throws GeneralSecurityException {
        byte[] iv = new byte[12];
        System.arraycopy(nonce, 0, iv, 0, NONCE);
        ByteBuffer.wrap(iv, NONCE, 4).putInt(counter);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(TAG_BITS, iv));
        c.updateAAD(header);
        c.updateAAD(new byte[]{(byte) flag});
        return c.doFinal(data, off, len);
    }

    // ------------------------------------------------------------------ tulis

    private static final class Writer extends OutputStream {
        private final OutputStream out;
        private final byte[] key, nonce, header;
        private final byte[] buf = new byte[CHUNK];
        private int used, counter;
        private boolean closed;

        Writer(OutputStream out, byte[] key, byte[] nonce, byte[] header) {
            this.out = out;
            this.key = key;
            this.nonce = nonce;
            this.header = header;
        }

        @Override
        public void write(int b) throws IOException {
            write(new byte[]{(byte) b}, 0, 1);
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            if (closed) throw new IOException("Aliran sudah ditutup");
            while (len > 0) {
                // potongan penuh baru ditulis saat ada data berikutnya, supaya potongan terakhir selalu bertanda
                if (used == CHUNK) frame(0);
                int n = Math.min(len, CHUNK - used);
                System.arraycopy(b, off, buf, used, n);
                used += n;
                off += n;
                len -= n;
            }
        }

        private void frame(int flag) throws IOException {
            try {
                byte[] ct = crypt(Cipher.ENCRYPT_MODE, key, nonce, counter++, header, flag, buf, 0, used);
                out.write(flag);
                out.write(ByteBuffer.allocate(4).putInt(ct.length).array());
                out.write(ct);
                used = 0;
            } catch (GeneralSecurityException e) {
                throw new IOException("Gagal mengunci berkas", e);
            }
        }

        @Override
        public void flush() throws IOException {
            out.flush();
        }

        @Override
        public void close() throws IOException {
            if (closed) return;
            closed = true;
            try {
                frame(1);
                out.flush();
            } finally {
                Arrays.fill(key, (byte) 0);
                Arrays.fill(buf, (byte) 0);
                out.close();
            }
        }
    }

    // ------------------------------------------------------------------ baca

    private static final class Reader extends InputStream {
        private final DataInputStream in;
        private final byte[] key, nonce, header;
        private byte[] plain = new byte[0];
        private int pos, counter;
        private boolean last;

        Reader(DataInputStream in, byte[] key, byte[] nonce, byte[] header) {
            this.in = in;
            this.key = key;
            this.nonce = nonce;
            this.header = header;
        }

        private boolean fill() throws IOException {
            while (pos >= plain.length) {
                if (last) return false;
                int flag;
                int len;
                try {
                    flag = in.readUnsignedByte();
                    len = in.readInt();
                } catch (EOFException e) {
                    throw new IOException("Berkas terkunci terpotong");
                }
                if ((flag != 0 && flag != 1) || len < TAG || len > CHUNK + TAG) {
                    throw new IOException("Berkas terkunci rusak");
                }
                byte[] ct = new byte[len];
                try {
                    in.readFully(ct);
                } catch (EOFException e) {
                    throw new IOException("Berkas terkunci terpotong");
                }
                try {
                    plain = crypt(Cipher.DECRYPT_MODE, key, nonce, counter, header, flag, ct, 0, len);
                } catch (AEADBadTagException e) {
                    // potongan pertama gagal: hampir pasti kata sandinya salah
                    if (counter == 0) throw new WrongPassword();
                    throw new IOException("Berkas terkunci rusak");
                } catch (GeneralSecurityException e) {
                    throw new IOException("Gagal membuka berkas", e);
                }
                counter++;
                pos = 0;
                last = flag == 1;
            }
            return true;
        }

        @Override
        public int read() throws IOException {
            if (!fill()) return -1;
            return plain[pos++] & 0xFF;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (len == 0) return 0;
            if (!fill()) return -1;
            int n = Math.min(len, plain.length - pos);
            System.arraycopy(plain, pos, b, off, n);
            pos += n;
            return n;
        }

        @Override
        public void close() throws IOException {
            Arrays.fill(key, (byte) 0);
            in.close();
        }
    }

    /** Untuk uji: kunci lalu buka lagi dalam memori. */
    static byte[] roundTrip(byte[] data, char[] seal, char[] open, int iterations) throws IOException {
        ByteArrayOutputStream sealed = new ByteArrayOutputStream();
        try (OutputStream o = seal(sealed, seal, iterations)) {
            o.write(data);
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream i = open(new java.io.ByteArrayInputStream(sealed.toByteArray()), open)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = i.read(buf)) > 0) out.write(buf, 0, n);
        }
        return out.toByteArray();
    }
}
