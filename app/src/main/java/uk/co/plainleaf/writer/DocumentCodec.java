package uk.co.plainleaf.writer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/** Byte-preserving UTF-8 codec for ordinary Markdown and plain text. */
public final class DocumentCodec {
    public static final int MAX_BYTES = 2 * 1024 * 1024;
    public record Document(String text, boolean bom, String newline, String hash) {}

    private DocumentCodec() {}

    public static byte[] read(InputStream in) throws IOException {
        if (in == null) throw new IOException("File could not be opened");
        try (InputStream source = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = source.read(buffer)) != -1) {
                if (out.size() + n > MAX_BYTES) throw new IOException("File exceeds the 2 MiB editor limit");
                out.write(buffer, 0, n);
            }
            return out.toByteArray();
        }
    }

    public static Document decode(byte[] raw) throws IOException {
        boolean bom = raw.length >= 3 && raw[0] == (byte)0xef &&
                raw[1] == (byte)0xbb && raw[2] == (byte)0xbf;
        int start = bom ? 3 : 0;
        String original = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(raw, start, raw.length - start)).toString();
        if (original.indexOf(0) >= 0) throw new IOException("This does not look like a text file");
        int crlf = 0, lf = 0, cr = 0;
        for (int i = 0; i < original.length(); i++) {
            char c = original.charAt(i);
            if (c == '\r') {
                if (i+1 < original.length() && original.charAt(i+1) == '\n') { crlf++; i++; }
                else cr++;
            } else if (c == '\n') lf++;
        }
        // Mixed line endings cannot round-trip through a normalised text editor.
        if ((crlf > 0 ? 1 : 0) + (lf > 0 ? 1 : 0) + (cr > 0 ? 1 : 0) > 1)
            throw new IOException("Mixed line endings: open in another editor to avoid changing the original");
        String newline = crlf > 0 ? "\r\n" : cr > 0 ? "\r" : "\n";
        return new Document(original.replace("\r\n", "\n").replace('\r','\n'), bom, newline, hash(raw));
    }

    public static byte[] encode(String text, boolean bom, String newline) throws IOException {
        String normal = text.replace("\r\n", "\n").replace('\r','\n');
        try {
            ByteBuffer bytes = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(normal.replace("\n", newline)));
            int offset = bom ? 3 : 0;
            if (bytes.remaining() + offset > MAX_BYTES)
                throw new IOException("Document exceeds the 2 MiB limit");
            byte[] out = new byte[bytes.remaining()+offset];
            if (bom) { out[0]=(byte)0xef; out[1]=(byte)0xbb; out[2]=(byte)0xbf; }
            bytes.get(out,offset,bytes.remaining());
            return out;
        } catch (java.nio.charset.CharacterCodingException ex) {
            throw new IOException("Invalid Unicode text",ex);
        }
    }

    public static String hash(byte[] raw) {
        try {
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(raw);
            StringBuilder s=new StringBuilder(64);
            for(byte b:digest) s.append(String.format(Locale.ROOT,"%02x", b & 0xff));
            return s.toString();
        } catch(NoSuchAlgorithmException ex) { throw new AssertionError(ex); }
    }

    public static boolean unchanged(String baseline, byte[] latest) {
        return baseline != null && baseline.equals(hash(latest));
    }

    public static boolean isTextName(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".md") || lower.endsWith(".markdown") ||
                lower.endsWith(".txt") || lower.endsWith(".mdown") || lower.endsWith(".text");
    }
}
