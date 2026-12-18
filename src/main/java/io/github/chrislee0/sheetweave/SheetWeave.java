package io.github.chrislee0.sheetweave;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import javax.xml.XMLConstants;
import javax.xml.parsers.*;
import org.w3c.dom.*;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;
import javax.xml.validation.*;
import javax.xml.transform.stream.StreamSource;


/** Entry point. Builders are not thread-safe; each build creates an independent workbook. */
public final class SheetWeave {
    private String template;
    private final Map<String,String> properties=new LinkedHashMap<>();
    public SheetWeave property(String name,String value) {
        properties.put(Objects.requireNonNull(name),Objects.requireNonNull(value));
        return this;
    }
    private Stylesheet stylesheet = Stylesheet.parse("");
    private final Map<String, Object> model = new HashMap<String, Object>();
    private SheetWeave() {}
    public static SheetWeave create() { return new SheetWeave(); }
    public SheetWeave template(String template) { this.template = Objects.requireNonNull(template, "template"); return this; }
    public SheetWeave stylesheet(String source) { this.stylesheet = Stylesheet.parse(source); return this; }
    public SheetWeave templateResource(String name) throws IOException { return template(resource(name)); }
    public SheetWeave stylesheetResource(String name) throws IOException { return stylesheet(resource(name)); }
    public SheetWeave bind(String name, Object value) { model.put(Objects.requireNonNull(name, "name"), value); return this; }

    public enum Mode { MEMORY, STREAMING, TEMP_FILE }
    private Mode mode = Mode.MEMORY;
    public SheetWeave mode(Mode value) { mode = Objects.requireNonNull(value); return this; }

    private Path tempDirectory;

    /** Optional staging directory. Defaults to the JVM temporary directory. */
    public SheetWeave tempDirectory(Path directory) {
        tempDirectory = Objects.requireNonNull(directory);
        return this;
    }

    /** Render now and transfer later. The caller must close the returned file. */
    public TempWorkbook stage() throws IOException {
        return TempWorkbook.generate(tempDirectory, this::render);
    }

    /** Materialize a reusable XLSX snapshot. */
    public byte[] build() {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        try { render(buffer); } catch (IOException e) { throw new UncheckedIOException(e); }
        return buffer.toByteArray();
    }

    public void writeTo(OutputStream output) throws IOException {
        Objects.requireNonNull(output);
        if (mode == Mode.MEMORY) output.write(build());
        else if (mode == Mode.STREAMING) render(output);
        else {
            try (TempWorkbook file = stage()) {
                file.writeTo(output);
            }
        }
    }

    private static final class Grammar {
        static final Schema SCHEMA = load();
        private static Schema load() {
            SchemaFactory factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            try (InputStream in = SheetWeave.class.getResourceAsStream("/sheetweave.xsd")) {
                if (in == null) throw new IllegalStateException("Missing sheetweave.xsd on classpath");
                factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
                factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
                return factory.newSchema(new StreamSource(in));
            } catch (IOException | SAXException e) {
                throw new IllegalStateException("Cannot load bundled sheetweave.xsd", e);
            }
        }
    }

    /** Check template structure without opening the data source or creating a workbook. */
    public void validateTemplate() { parseTemplate(); }

    private Document parseTemplate() {
        if (template == null) throw new SheetWeaveException("A template is required");
        Document document;
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setSchema(Grammar.SCHEMA);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new DefaultHandler() {
                @Override public void error(SAXParseException e) throws SAXException { throw e; }
                @Override public void fatalError(SAXParseException e) throws SAXException { throw e; }
            });
            document = builder.parse(new InputSource(new StringReader(template)));
        } catch (SAXParseException e) {
            throw new SheetWeaveException("Invalid XML template at line " + e.getLineNumber()
                + ", column " + e.getColumnNumber() + ": " + e.getMessage(), e);
        } catch (Exception ex) { throw new SheetWeaveException("Invalid XML template: " + ex.getMessage(), ex); }
        // The renderer and selectors use canonical sw: names regardless of XML prefix.
        NodeList elements = document.getElementsByTagNameNS("*", "*");
        for (int i=0; i<elements.getLength(); i++) {
            Node node = elements.item(i);
            if ("urn:sheetweave".equals(node.getNamespaceURI())) node.setPrefix("sw");
            NamedNodeMap attrs = node.getAttributes();
            for (int j=0; j<attrs.getLength(); j++) {
                Node attr = attrs.item(j);
                if ("urn:sheetweave".equals(attr.getNamespaceURI())) attr.setPrefix("sw");
            }
        }
        return document;
    }

    private void render(OutputStream output) throws IOException {
        Document document = parseTemplate();
        try (XlsxWriter workbook = new XlsxWriter(output)) {
            properties.forEach(workbook::property);
            new TemplateRenderer(workbook, stylesheet).render(document.getDocumentElement(), new HashMap<>(model));
        } catch (UncheckedIOException e) { throw e.getCause(); }
    }
    private static String resource(String name) throws IOException {
        String path = name.startsWith("/") ? name.substring(1) : name;
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (loader == null) loader = SheetWeave.class.getClassLoader();
        try (InputStream input = loader.getResourceAsStream(path)) {
            if (input == null) throw new FileNotFoundException("Classpath resource: " + name);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192]; int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
