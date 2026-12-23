package io.github.chrislee0.sheetweave;

/** Reusable layout. Each render has its own bindings, cursors, style IDs and destination. */
public final class CompiledTemplate {
    final TemplateRenderer renderer;
    CompiledTemplate(TemplateRenderer renderer) { this.renderer = renderer; }
    public SheetWeave render() { return SheetWeave.using(this); }
}
