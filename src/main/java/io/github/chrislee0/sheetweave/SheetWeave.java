package io.github.chrislee0.sheetweave;

import java.io.*;
import java.nio.file.Path;
import java.util.*;
import javax.xml.validation.Schema;
import org.w3c.dom.Element;
import static io.github.chrislee0.sheetweave.TemplateXml.resource;

/** Entry point. Builders are not thread-safe; each build creates an independent workbook. */
public final class SheetWeave {
    public enum Mode { MEMORY, STREAMING, TEMP_FILE }

    private String template;
    private CompiledTemplate compiled;
    private final Components components = new Components();
    private static final Stylesheet EMPTY = Stylesheet.parse("");
    private Stylesheet stylesheet = EMPTY;
    private final Map<String,Stylesheet> resourceStyles = new HashMap<>();
    private final Map<String, Object> model = new HashMap<>();
    private final WorkbookExport output = workbook(book -> compiled.appendTo(book, model));

    private SheetWeave() {}
    public static WorkbookExport workbook(WorkbookExport.Report report) { return new WorkbookExport(report); }

    public static SheetWeave create() { return new SheetWeave(); }
    public SheetWeave template(String value) {
        editingLayout();
        template = Objects.requireNonNull(value, "template");
        return this;
    }
    public SheetWeave stylesheet(String source) {
        editingLayout();
        stylesheet = Stylesheet.parse(source);
        return this;
    }
    public SheetWeave templateResource(String name) throws IOException { return template(resource(name)); }
    public SheetWeave stylesheetResource(String name) throws IOException {
        editingLayout();
        stylesheet = loadStyles(name);
        return this;
    }

    private Stylesheet loadStyles(String name) throws IOException {
        Stylesheet result = resourceStyles.get(name);
        if (result == null) {
            result = Stylesheet.parse(resource(name));
            resourceStyles.put(name, result);
        }
        return result;
    }

    private void editingLayout() {
        if (compiled!=null && template==null)
            throw new IllegalStateException("Cannot edit a compiled layout. Create a new template builder.");
        compiled=null;
    }

    public SheetWeave component(String name, String xml, String css) {
        editingLayout();
        components.add(name, xml, Stylesheet.parse(css), null);
        return this;
    }
    public SheetWeave component(String name, String xml) { return component(name, xml, ""); }
    public SheetWeave componentResource(String name, String xml, String css) throws IOException {
        editingLayout();
        components.add(name, resource(xml), loadStyles(css), null);
        return this;
    }
    public SheetWeave componentResource(String name, String xml) throws IOException {
        return component(name, resource(xml));
    }
    public SheetWeave component(String name, Component factory) {
        editingLayout();
        components.add(name, null, EMPTY, Objects.requireNonNull(factory));
        return this;
    }
    public String componentSchema() { return components.schema(true); }

    /** One-shot classpath load. For repeated exports keep a CompiledTemplate or TemplateCache. */
    public static CompiledTemplate compile(String resourceName) throws IOException {
        return create().templateResource(resourceName).compile();
    }
    public CompiledTemplate compile() {
        if (compiled != null) return compiled;
        Schema grammar = TemplateXml.grammar(components.empty() ? null : components.schema(false));
        Element root = TemplateXml.parse(template, grammar);
        compiled = new CompiledTemplate(new TemplateRenderer(root, stylesheet, components, grammar));
        return compiled;
    }
    static SheetWeave using(CompiledTemplate plan) {
        SheetWeave builder = create();
        builder.compiled = plan;
        return builder;
    }

    public SheetWeave bind(String name, Object value) { model.put(Objects.requireNonNull(name, "name"), value); return this; }

    public SheetWeave bindAll(Map<String,?> bindings) { bindings.forEach(this::bind); return this; }
    public SheetWeave mode(Mode value) { output.mode(value); return this; }
    public SheetWeave format(ExcelFormat value) { output.format(value); return this; }
    public SheetWeave property(String name,String value) { output.property(name,value); return this; }
    public SheetWeave encrypt(String password) { output.encrypt(password); return this; }
    public SheetWeave tempDirectory(Path directory) { output.tempDirectory(directory); return this; }

    /** Validate before touching the destination or opening the source. */
    private WorkbookExport prepared() { compile(); return output; }

    public byte[] build() { return prepared().build(); }
    public TempWorkbook stage() throws IOException { return prepared().stage(); }
    public void writeTo(OutputStream destination) throws IOException { prepared().writeTo(destination); }
    public void writeTo(Path destination) throws IOException { prepared().writeTo(destination); }
    public void validateTemplate() { compile(); }
}
