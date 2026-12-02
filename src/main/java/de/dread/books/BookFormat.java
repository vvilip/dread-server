package de.dread.books;

public enum BookFormat {
    PDF("application/pdf"), EPUB("application/epub+zip");

    private final String mediaType;

    BookFormat(String mediaType) {
        this.mediaType = mediaType;
    }

    public String mediaType() {
        return mediaType;
    }
}
