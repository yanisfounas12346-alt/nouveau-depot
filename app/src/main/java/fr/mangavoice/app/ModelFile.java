package fr.mangavoice.app;

import java.io.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;

/** Accept only the reviewed, pinned LiteRT export, never a generic native model from a URL. */
final class ModelFile {
    static final String NAME = "qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm";
    static final String SOURCE = "https://huggingface.co/litert-community/Qwen3-0.6B-int4";
    static final String DOWNLOAD = SOURCE + "/resolve/677c3daa175e7950962460ef052355a7f92e3049/" + NAME;
    static final long BYTES = 347251840L;
    static final String SHA256 = "2df6821ec12702dafd33915e7a1a1adc7c4b053f3672fd9555dfaf3a114c4139";

    static void copy(InputStream input, OutputStream output, BooleanSupplier cancel, IntConsumer progress)
            throws IOException {
        MessageDigest digest;
        try { digest = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IOException("Vérification indisponible.", e); }
        byte[] buffer = new byte[131072];
        long total = 0;
        int previous = 0, n;
        while ((n = input.read(buffer)) != -1) {
            if (cancel.getAsBoolean()) throw new InterruptedIOException();
            total += n;
            if (total > BYTES) throw new IOException("Ce fichier dépasse la taille du modèle attendu.");
            digest.update(buffer, 0, n);
            output.write(buffer, 0, n);
            int pct = (int) (total * 100 / BYTES);
            if (pct != previous) progress.accept(pct);
            previous = pct;
        }
        if (total != BYTES) throw new IOException("Fichier incomplet ou modèle différent.");
        StringBuilder actual = new StringBuilder();
        for (byte b : digest.digest()) actual.append(Integer.toHexString((b & 255) | 256).substring(1));
        if (!SHA256.contentEquals(actual)) throw new IOException("Empreinte invalide. Import refusé.");
    }
}
