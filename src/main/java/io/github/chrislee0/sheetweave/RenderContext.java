package io.github.chrislee0.sheetweave;

/** Read-only layout snapshot. No cursor, writer or live sheet is exposed. */
public final class RenderContext {
    public final String sheetName, logicalSheetName, path;
    public final int page;
    public final ExcelFormat format;
    public final Theme theme;
    public final Style bodyStyle, headerStyle, rowStyle;
    public final MeasureContext measure;

    RenderContext(RowFlow.Lane lane) {
        Sheet sheet = lane.sheet;
        sheetName = sheet.name;
        logicalSheetName = sheet.logicalName;
        page = sheet.page;
        path = lane.path;
        format = sheet.book.format();
        theme = sheet.theme;
        rowStyle = lane.manual;
        bodyStyle = theme.body.derive(lane.body);
        headerStyle = theme.header.derive(lane.header);
        measure = new MeasureContext(lane.offset+1,lane.columns);
    }
}
