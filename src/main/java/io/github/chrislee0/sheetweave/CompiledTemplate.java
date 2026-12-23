package io.github.chrislee0.sheetweave;

import java.util.Map;

/** Reusable layout. Each render has its own bindings, cursors, style IDs and destination. */
public final class CompiledTemplate {
    private final TemplateRenderer renderer;
    CompiledTemplate(TemplateRenderer renderer) { this.renderer = renderer; }
    public SheetWeave render() { return SheetWeave.using(this); }
    public SheetWeave render(String name, Object value) { return render().bind(name,value); }

    /** Append these sheets to an open workbook, e.g. before paged Java detail sheets. */
    public void appendTo(WorkbookWriter book, Map<String,?> bindings) {
        renderer.render(book, bindings);
    }
}
