package de.dread.books;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Optional;
import java.util.zip.ZipFile;

public final class FormatDetector {

    private static final byte[] PDF_MAGIC = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] ZIP_MAGIC = { 'P', 'K', 3, 4 };
    private static final String EPUB_MIMETYPE = "application/epub+zip";

    private FormatDetector() {
    }

    public static Optional<BookFormat> detect(Path file) throws IOException {
        byte[] head;
        try (InputStream in = Files.newInputStream(file)) {
            head = in.readNBytes(PDF_MAGIC.length);
        }
        if (startsWith(head, PDF_MAGIC)) {
            return Optional.of(BookFormat.PDF);
        }
        if (startsWith(head, ZIP_MAGIC) && isEpub(file)) {
            return Optional.of(BookFormat.EPUB);
        }
        return Optional.empty();
    }

    private static boolean isEpub(Path file) {
        try (var zip = new ZipFile(file.toFile())) {
            var entry = zip.getEntry("mimetype");
            if (entry == null) {
                return false;
            }
            try (InputStream in = zip.getInputStream(entry)) {
                return EPUB_MIMETYPE.equals(new String(in.readNBytes(64), StandardCharsets.US_ASCII).trim());
            }
        } catch (IOException e) {
            return false;
        }
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        return data.length >= prefix.length && Arrays.equals(data, 0, prefix.length, prefix, 0, prefix.length);
    }
}
