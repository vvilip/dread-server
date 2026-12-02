package de.dread.books;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import javax.imageio.ImageIO;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import jakarta.enterprise.context.ApplicationScoped;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.jboss.logging.Logger;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.SAXException;

@ApplicationScoped
public class CoverExtractor {

    private static final Logger LOG = Logger.getLogger(CoverExtractor.class);
    private static final int COVER_WIDTH = 600;
    private static final long MAX_EMBEDDED_COVER_BYTES = 10L * 1024 * 1024;
    private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png", "image/webp");

    public Optional<ExtractedCover> extract(Path file, BookFormat format) {
        try {
            return format == BookFormat.PDF ? firstPage(file) : embeddedEpubCover(file);
        } catch (Exception | LinkageError e) {
            LOG.debugf(e, "no cover could be extracted from %s", file);
            return Optional.empty();
        }
    }

    private Optional<ExtractedCover> firstPage(Path file) throws IOException {
        try (PDDocument document = Loader.loadPDF(file.toFile(), IOUtils.createTempFileOnlyStreamCache())) {
            if (document.getNumberOfPages() == 0) {
                return Optional.empty();
            }
            PDRectangle box = document.getPage(0).getCropBox();
            float scale = COVER_WIDTH / Math.max(1f, box.getWidth());
            BufferedImage image = new PDFRenderer(document).renderImage(0, scale, ImageType.RGB);
            var bytes = new ByteArrayOutputStream();
            if (!ImageIO.write(image, "jpg", bytes)) {
                return Optional.empty();
            }
            return Optional.of(new ExtractedCover(bytes.toByteArray(), "image/jpeg"));
        }
    }

    private Optional<ExtractedCover> embeddedEpubCover(Path file)
            throws IOException, ParserConfigurationException, SAXException {
        try (var zip = new ZipFile(file.toFile())) {
            ZipEntry container = zip.getEntry("META-INF/container.xml");
            if (container == null) {
                return Optional.empty();
            }
            Element rootfile = first(parse(zip, container), "rootfile");
            if (rootfile == null) {
                return Optional.empty();
            }
            String opfPath = rootfile.getAttribute("full-path");
            ZipEntry opfEntry = zip.getEntry(opfPath);
            if (opfEntry == null) {
                return Optional.empty();
            }
            Document opf = parse(zip, opfEntry);
            Element item = coverItem(opf);
            if (item == null || !IMAGE_TYPES.contains(item.getAttribute("media-type"))) {
                return Optional.empty();
            }
            String base = opfPath.contains("/") ? opfPath.substring(0, opfPath.lastIndexOf('/') + 1) : "";
            ZipEntry image = zip
                    .getEntry(Path.of(base + item.getAttribute("href")).normalize().toString().replace('\\', '/'));
            if (image == null || image.getSize() > MAX_EMBEDDED_COVER_BYTES) {
                return Optional.empty();
            }
            try (InputStream in = zip.getInputStream(image)) {
                byte[] bytes = in.readNBytes((int) MAX_EMBEDDED_COVER_BYTES);
                return CoverTypes.sniff(new ByteArrayInputStream(bytes)).map(type -> new ExtractedCover(bytes, type));
            }
        }
    }

    private static Element coverItem(Document opf) {
        NodeList items = opf.getElementsByTagNameNS("*", "item");
        for (int i = 0; i < items.getLength(); i++) {
            Element item = (Element) items.item(i);
            if (item.getAttribute("properties").contains("cover-image")) {
                return item;
            }
        }
        String coverId = null;
        NodeList metas = opf.getElementsByTagNameNS("*", "meta");
        for (int i = 0; i < metas.getLength(); i++) {
            Element meta = (Element) metas.item(i);
            if ("cover".equals(meta.getAttribute("name"))) {
                coverId = meta.getAttribute("content");
            }
        }
        for (int i = 0; i < items.getLength(); i++) {
            Element item = (Element) items.item(i);
            String id = item.getAttribute("id");
            boolean image = item.getAttribute("media-type").startsWith("image/");
            if (image && (id.equals(coverId) || (coverId == null && id.toLowerCase().contains("cover")))) {
                return item;
            }
        }
        return null;
    }

    private static Document parse(ZipFile zip, ZipEntry entry)
            throws IOException, ParserConfigurationException, SAXException {
        var factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setExpandEntityReferences(false);
        try (InputStream in = zip.getInputStream(entry)) {
            return factory.newDocumentBuilder().parse(in);
        }
    }

    private static Element first(Document document, String localName) {
        NodeList nodes = document.getElementsByTagNameNS("*", localName);
        return nodes.getLength() > 0 ? (Element) nodes.item(0) : null;
    }
}
