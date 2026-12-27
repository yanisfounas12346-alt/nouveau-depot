package fr.mangavoice.app;

import java.io.*;
import java.net.URI;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.zip.*;

/** One bounded import. Archive paths are labels only, never filesystem paths. */
final class ChapterPages {
    static final int LIMIT = 300;
    private static final long MIB = 1024L * 1024;
    private final File dir;
    private final BooleanSupplier cancelled;
    private final List<Page> pages = new ArrayList<>();
    private long remaining = 300 * MIB;
    private int entries;

    static final class Page {
        final File file;
        final String label;
        Page(File file, String label) { this.file = file; this.label = label; }
    }

    ChapterPages(File dir, BooleanSupplier cancelled) {
        this.dir = dir;
        this.cancelled = cancelled;
    }

    void add(InputStream input, String label) throws IOException {
        if (input == null) throw new IOException("Fichier inaccessible");
        String lower = label.toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".zip") && !lower.endsWith(".cbz")) {
            consume(input, label, true);
            return;
        }
        try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(input))) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                boolean page = !entry.isDirectory() && !name.contains("__MACOSX")
                        && name.toLowerCase(Locale.ROOT).matches(".*\\.(png|jpe?g|webp|bmp)$");
                // Even hidden files and metadata count towards the decompression limit.
                consume(zip, name, page);
            }
        }
    }

    private void consume(InputStream stream, String label, boolean keep) throws IOException {
        if (++entries > 2000 || label.length() > 1024) throw new IOException("Archive trop complexe");
        if (keep && pages.size() >= LIMIT) throw new IOException("Limite de 300 pages");
        File file = new File(dir, "page-" + pages.size());
        try (OutputStream out = keep ? new FileOutputStream(file) : null) {
            byte[] buffer = new byte[32768];
            long size = 0;
            while (true) {
                if (cancelled.getAsBoolean()) throw new IOException("Annulé");
                int n = stream.read(buffer);
                if (n < 0) break;
                size += n;
                remaining -= n;
                if (remaining < 0 || size > 32 * MIB)
                    throw new IOException("Limites de 32 Mio par fichier et 300 Mio par chapitre");
                if (out != null) out.write(buffer, 0, n);
            }
            if (keep) {
                if (size == 0) throw new IOException("Page vide");
                pages.add(new Page(file, label));
            }
        }
    }

    List<Page> sorted() {
        pages.sort((a, b) -> natural(a.label, b.label));
        return pages;
    }

    private static int natural(String a, String b) {
        String split = "(?<=\\D)(?=\\d)|(?<=\\d)(?=\\D)";
        String[] x = a.toLowerCase(Locale.ROOT).split(split);
        String[] y = b.toLowerCase(Locale.ROOT).split(split);
        for (int i = 0; i < Math.min(x.length, y.length); i++) {
            int c = x[i].matches("[0-9]+") && y[i].matches("[0-9]+")
                    ? new java.math.BigInteger(x[i]).compareTo(new java.math.BigInteger(y[i]))
                    : x[i].compareTo(y[i]);
            if (c != 0) return c;
        }
        return Integer.compare(x.length, y.length);
    }

    static boolean endpoint(String value) {
        return https(value) && !value.contains("?") && !value.contains("#");
    }

    static boolean https(String value) {
        try {
            URI uri = URI.create(value);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                    && uri.getUserInfo() == null && uri.getPort() != 0 && uri.getPort() <= 65535;
        } catch (IllegalArgumentException | NullPointerException e) {
            return false;
        }
    }
}
