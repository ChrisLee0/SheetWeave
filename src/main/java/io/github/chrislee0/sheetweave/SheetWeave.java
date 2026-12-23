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
    private CompiledTemplate compiled;
    private final Components components = new Components();

    private void editingLayout() {
        if (compiled!=null && template==null)
            throw new IllegalStateException("Cannot edit a compiled layout. Create a new template builder.");
        compiled=null;
    }

    public SheetWeave component(String name, String xml, String css) {
        editingLayout();
        components.add(name, xml, css, null);
        return this;
    }
    public SheetWeave component(String name, String xml) { return component(name, xml, ""); }
    public SheetWeave componentResource(String name, String xml, String css) throws IOException {
        return component(name, resource(xml), resource(css));
    }
    public SheetWeave componentResource(String name, String xml) throws IOException {
        return component(name, resource(xml));
    }
    public SheetWeave component(String name, Component factory) {
        editingLayout();
        components.add(name, null, "", Objects.requireNonNull(factory));
        return this;
    }
    public String componentSchema() { return components.schema(true); }

    public static CompiledTemplate compile(String resourceName) throws IOException {
        return create().templateResource(resourceName).compile();
    }
    public CompiledTemplate compile() {
        if (compiled != null) return compiled;
        Schema grammar = components.empty() ? Grammar.SCHEMA : Grammar.load(components.schema(false));
        Element root = parse(template, grammar);
        compiled = new CompiledTemplate(new TemplateRenderer(root, stylesheet, components, grammar));
        return compiled;
    }
    static SheetWeave using(CompiledTemplate plan) {
        SheetWeave builder = create();
        builder.compiled = plan;
        return builder;
    }
    private final Map<String,String> properties=new LinkedHashMap<>();
    public SheetWeave property(String name,String value) {
        properties.put(Objects.requireNonNull(name),Objects.requireNonNull(value));
        return this;
    }
    private Stylesheet stylesheet = Stylesheet.parse("");
    private final Map<String, Object> model = new HashMap<String, Object>();
    private SheetWeave() {}
    public static SheetWeave create() { return new SheetWeave(); }
    public SheetWeave template(String template) { editingLayout(); this.template = Objects.requireNonNull(template, "template"); return this; }
    public SheetWeave stylesheet(String source) { editingLayout(); this.stylesheet = Stylesheet.parse(source); return this; }
    public SheetWeave templateResource(String name) throws IOException { return template(resource(name)); }
    public SheetWeave stylesheetResource(String name) throws IOException { return stylesheet(resource(name)); }
    public SheetWeave bind(String name, Object value) { model.put(Objects.requireNonNull(name, "name"), value); return this; }

    public enum Mode { MEMORY, STREAMING, TEMP_FILE }
    private Mode mode = Mode.MEMORY;
    public SheetWeave mode(Mode value) { mode = Objects.requireNonNull(value); return this; }

    private ExcelFormat format = ExcelFormat.XLSX;
    public SheetWeave format(ExcelFormat value) { format = Objects.requireNonNull(value); return this; }

    private Path tempDirectory;
    private String openPassword;

    /** Office Agile file-open encryption. Supply at render time, never in template XML. */
    public SheetWeave encrypt(String password) {
        OfficePassword.validate(password);
        openPassword=password;
        return this;
    }

    /** Optional staging directory. Defaults to the JVM temporary directory. */
    public SheetWeave tempDirectory(Path directory) {
        tempDirectory = Objects.requireNonNull(directory);
        return this;
    }

    /** Render now and transfer later. The caller must close the returned file. */
    public TempWorkbook stage() throws IOException {
        return TempWorkbook.generate(tempDirectory, format, out -> render(out, Mode.TEMP_FILE));
    }

    /** Materialize a reusable workbook snapshot. */
    public byte[] build() {
        try { return buffer().toByteArray(); }
        catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private ByteArrayOutputStream buffer() throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        render(buffer, Mode.MEMORY);
        return buffer;
    }

    public void writeTo(OutputStream output) throws IOException {
        Objects.requireNonNull(output);
        if (mode == Mode.MEMORY) buffer().writeTo(output);
        else if (mode == Mode.STREAMING) render(output, Mode.STREAMING);
        else {
            try (TempWorkbook file = stage()) {
                file.writeTo(output);
            }
        }
    }

    private static final class Grammar {
        static final Schema SCHEMA = load(null);
        private static Schema load(String ui) {
            SchemaFactory factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            try (InputStream in = SheetWeave.class.getResourceAsStream("/sheetweave.xsd")) {
                if (in == null) throw new IllegalStateException("Missing sheetweave.xsd on classpath");
                factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
                factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
                StreamSource core = new StreamSource(in);
                return ui == null ? factory.newSchema(core) : factory.newSchema(new StreamSource[]{
                    core, new StreamSource(new StringReader(ui))});
            } catch (IOException | SAXException e) {
                throw new IllegalStateException("Cannot load bundled sheetweave.xsd", e);
            }
        }
    }

    /** Check template structure without opening the data source or creating a workbook. */
    public void validateTemplate() { compile(); }

    static Element parse(String template, Schema schema) {
        if (template == null) throw new SheetWeaveException("A template is required");
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setSchema(schema);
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
            return builder.parse(new InputSource(new StringReader(template))).getDocumentElement();
        } catch (SAXParseException e) {
            throw new SheetWeaveException("Invalid XML template at line " + e.getLineNumber()
                + ", column " + e.getColumnNumber() + ": " + e.getMessage(), e);
        } catch (Exception ex) { throw new SheetWeaveException("Invalid XML template: " + ex.getMessage(), ex); }
    }

    private void render(OutputStream output, Mode delivery) throws IOException {
        CompiledTemplate plan = compile();
        if (openPassword==null) renderPackage(plan,output,delivery);
        else AgileEncryption.write(output,openPassword,format,tempDirectory,delivery==Mode.MEMORY,
            sink -> renderPackage(plan,sink,delivery==Mode.MEMORY ? Mode.MEMORY : Mode.STREAMING));
    }

    private void renderPackage(CompiledTemplate plan,OutputStream output,Mode delivery) throws IOException {
        try (WorkbookWriter workbook = format.writer(output, delivery, tempDirectory)) {
            properties.forEach(workbook::property);
            plan.renderer.render(workbook, model);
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
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }
}
