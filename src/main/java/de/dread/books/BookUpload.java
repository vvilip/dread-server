package de.dread.books;

import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;

public class BookUpload {

    @RestForm
    public FileUpload file;

    @RestForm
    public FileUpload cover;

    @RestForm
    public String title;

    @RestForm
    public String author;
}
