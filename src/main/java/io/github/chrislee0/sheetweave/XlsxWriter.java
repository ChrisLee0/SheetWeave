package io.github.chrislee0.sheetweave;

import java.io.OutputStream;
import java.util.Map;
import static io.github.chrislee0.sheetweave.CellXml.escape;

/** Forward-only SpreadsheetML output. The destination stays open. */
public final class XlsxWriter extends WorkbookWriter {


    public XlsxWriter(OutputStream output) { super(output, ExcelFormat.XLSX); }

    @Override public XlsxWriter property(String name, String value) {
        super.property(name, value);
        return this;
    }

    @Override String contentType(String type) {
        return "application/vnd.openxmlformats-officedocument.spreadsheetml."+type+"+xml";
    }

    @Override void writeWorkbook() {
        emit("<workbook xmlns='"+MAIN+"' xmlns:r='"+REL+"'><bookViews><workbookView firstSheet='"
            +firstVisible()+"' activeTab='"+openingTab()+"'/></bookViews><sheets>");
        for (int i=1; i<=names.size(); i++) {
            Sheet.Visibility state = visibility.get(i-1);
            String attr = state == Sheet.Visibility.VISIBLE ? "" : " state='"+state.xml+"'";
            emit("<sheet name='"+escape(names.get(i-1))+"'"+attr+" sheetId='"+i+"' r:id='rId"+i+"'/>");
        }
        emit("</sheets>");
        if (!lists.names.isEmpty()) {
            emit("<definedNames>");
            for (DropdownLists.Name n:lists.names.values())
                emit("<definedName name='"+n.name+"'>"+escape(n.formula(names))+"</definedName>");
            emit("</definedNames>");
        }
        emit("</workbook>");
    }

    private static String rgb(String color) { return " rgb='FF"+color.substring(1)+"'/>"; }

    @Override void writeStyles() {
        emit("<styleSheet xmlns='"+MAIN+"'><numFmts count='"+styles.formats.size()+"'>");
        styles.formats.forEach((code,id)->emit("<numFmt numFmtId='"+id+"' formatCode='"+escape(code)+"'/>"));
        emit("</numFmts><fonts count='"+styles.fonts.size()+"'>");
        for (Styles.Font f : styles.fonts.keySet()) {
            emit("<font><name val='"+escape(f.name)+"'/>");
            if (f.color!=null) emit("<color"+rgb(f.color));
            if (f.italic) emit("<i/>");
            if (f.bold) emit("<b/>");
            emit("<sz val='"+f.size+"'/></font>");
        }
        emit("</fonts><fills count='"+styles.fills.size()+"'>");
        for (String fill : styles.fills.keySet()) {
            if (fill.startsWith("#")) {
                emit("<fill><patternFill patternType='solid'><fgColor"+rgb(fill)
                    +"<bgColor indexed='64'/></patternFill></fill>");
            } else emit("<fill><patternFill patternType='"+fill+"'/></fill>");
        }
        emit("</fills><borders count='"+styles.borders.size()+"'>");
        for (Styles.Border b : styles.borders.keySet()) {
            if (b.line.equals("none")) { emit("<border/>"); continue; }
            emit("<border>");
            for (String side : new String[]{"left","right","top","bottom"}) {
                String color=b.color(Character.toUpperCase(side.charAt(0)));
                if (color!=null)
                    emit("<"+side+" style='"+b.line+"'><color"+rgb(color)+"</"+side+">");
                else emit("<"+side+"/>");
            }
            emit("</border>");
        }
        emit("</borders><cellStyleXfs count='1'><xf numFmtId='0' fontId='0' fillId='0' borderId='0'/></cellStyleXfs>"
            +"<cellXfs count='"+styles.records.size()+"'>");
        for (Styles.Xf xf : styles.records) {
            emit("<xf xfId='0' fontId='"+xf.font+"' fillId='"+xf.fill+"' borderId='"+xf.border
                +"' applyBorder='1' numFmtId='"+xf.format+"' applyFont='1' applyFill='1' applyNumberFormat='1'"
                +" applyAlignment='1'"+(xf.unlocked ? " applyProtection='1'" : "")+"><alignment");
            if (xf.wrap!=null) emit(" wrapText='"+xf.wrap+"'");
            if (xf.indent!=0) emit(" indent='"+xf.indent+"'");
            if (xf.horizontal!=null) emit(" horizontal='"+xf.horizontal+"'");
            if (xf.vertical!=null) emit(" vertical='"+xf.vertical.replace("middle","center")+"'");
            emit(xf.unlocked ? "/><protection locked='0'/></xf>" : "/></xf>");
        }
        emit("</cellXfs><cellStyles count='1'><cellStyle name='Normal' xfId='0' builtinId='0'/></cellStyles>");
        if (!styles.differentials.isEmpty()) {
            emit("<dxfs count='"+styles.differentials.size()+"'>");
            for (java.util.List<String> colors:styles.differentials.keySet()) {
                emit("<dxf>");
                if (colors.get(1)!=null) emit("<font><color rgb='FF"+colors.get(1).substring(1)+"'/></font>");
                if (colors.get(0)!=null) emit("<fill><patternFill><bgColor rgb='FF"
                    +colors.get(0).substring(1)+"'/></patternFill></fill>");
                emit("</dxf>");
            }
            emit("</dxfs>");
        }
        emit("</styleSheet>");
    }

    @Override SheetData sheetData() {
        emit("<worksheet xmlns='"+MAIN+"' xmlns:r='"+REL+"'>");
        return new XmlSheet(styles);
    }

    private final class XmlSheet extends SheetData {
        private final StringBuilder merges = new StringBuilder();
        private final StringBuilder cells = new StringBuilder(), prefix = new StringBuilder();

        XmlSheet(Styles styles) { super(styles); }

        @Override void start(boolean gridlines, int x, int y, Map<Integer,Double> columns) {
            if (declared!=null) emit("<dimension ref='"+declared.address+"'/>");
            if (!gridlines || x+y>0 || currentSelected()) {
                emit("<sheetViews><sheetView workbookViewId='0' showGridLines='"+(gridlines?1:0)+"'"
                    +(currentSelected() ? " tabSelected='1'" : "")+">");
                if (x+y>0) {
                    String pane = x==0 ? "bottomLeft" : y==0 ? "topRight" : "bottomRight";
                    emit("<pane xSplit='"+x+"' ySplit='"+y
                        +"' topLeftCell='"+ref(y,x)+"' activePane='"+pane+"' state='frozen'/>");
                }
                emit("</sheetView></sheetViews>");
            }
            if (!columns.isEmpty()) {
                emit("<cols>");
                columns.forEach((i,w)->emit("<col min='"+i+"' max='"+i+"'"
                    +(w==0 ? "" : " width='"+w+"' customWidth='1'")
                    +(hiddenColumns.contains(i) ? " hidden='1'" : "")+"/>"));
                emit("</cols>");
            }
            emit("<sheetData>");
        }

        @Override void cell(int row, int col, Object value, Map<String,String> style, int id) {
            CellXml.append(cells, row, col, value, style, id);
        }

        @Override void merge(int top, int left, int bottom, int right) {
            merges.append("<mergeCell ref='").append(ref(top, left)).append(':')
                .append(ref(bottom, right)).append("'/>");
        }

        @Override void row(int index, int height) {
            prefix.setLength(0);
            prefix.append("<row r='").append(index + 1).append("'");
            if (height != 0) prefix.append(" ht='").append(height).append("' customHeight='1'");
            emit(prefix.append('>'));
            emit(cells);
            emit("</row>");
            cells.setLength(0);
        }

        @Override void finish(int mergeCount, Map<String,Range> ignored) {
            emit("</sheetData>");
            if (protectedSheet) {
                emit("<sheetProtection sheet='1' objects='1' scenarios='1' autoFilter='"
                    +(filter == null ? "1" : "0")+"'");
                if (!selectLocked) emit(" selectLockedCells='1'");
                if (protection != null) emit(" algorithmName='SHA-512' spinCount='"+OfficePassword.SPINS
                    +"' saltValue='"+OfficePassword.base64(protection.salt)
                    +"' hashValue='"+OfficePassword.base64(protection.hash)+"'");
                emit("/>");
            }
            if (filter != null) emit("<autoFilter ref='"+filter.address+"'/>");
            if (mergeCount>0) {
                emit("<mergeCells count='"+mergeCount+"'>");
                emit(merges);
                emit("</mergeCells>");
            }
            int priority=0;
            for (ConditionalFormat f:formats) {
                emit("<conditionalFormatting sqref='"+f.range.address+"'><cfRule type='expression' dxfId='"
                    +f.id+"' priority='"+(++priority)+"'><formula>"+escape(f.expression)
                    +"</formula></cfRule></conditionalFormatting>");
            }
            if (validationCount()>0) {
                emit("<dataValidations count='"+validationCount()+"'>");
                for (DropdownLists.Rule rule:lists) {
                    Dropdown d=rule.dropdown;
                    java.util.StringJoiner refs=new java.util.StringJoiner(" ");
                    for (Range r:rule.ranges) refs.add(r.address);
                    emit("<dataValidation type='list' errorStyle='stop' showErrorMessage='1' allowBlank='"
                        +(d.allowBlank ? 1 : 0)+"' sqref='"+refs+"'");
                    if (d.message!=null) emit(" errorTitle='"+escape(d.title)+"' error='"+escape(d.message)+"'");
                    String source=rule.name==null ? d.source.inline : rule.name.name;
                    if (d.condition!=null) source="IF("+d.condition+","+source+","+rule.blank.name+")";
                    emit("><formula1>"+escape(source)+"</formula1></dataValidation>");
                }
                for (Validation v:validations) {
                    emit("<dataValidation type='custom' errorStyle='stop' showErrorMessage='1' allowBlank='"
                        +(v.allowBlank ? 1 : 0)+"' sqref='"+v.range.address+"'");
                    if (v.message!=null) emit(" errorTitle='"+escape(v.title)+"' error='"+escape(v.message)+"'");
                    emit("><formula1>"+escape(v.expression)+"</formula1></dataValidation>");
                }
                emit("</dataValidations>");
            }
            if (links!=null) {
                emit("<hyperlinks>");
                links.replay((row,col,id,url,location) -> {
                    emit("<hyperlink ref='"+ref(row,col)+"'");
                    if (!id.isEmpty()) emit(" r:id='"+id+"'");
                    if (!location.isEmpty()) emit(" location='"+escape(location)+"'");
                    emit("/>");
                });
                emit("</hyperlinks>");
            }
            if (!ignored.isEmpty()) {
                emit("<ignoredErrors>");
                ignored.forEach((range,entry)->{
                    emit("<ignoredError sqref='"+range+"'");
                    for (IgnoredError e:entry.checks) emit(" "+e.xml+"='1'");
                    emit("/>");
                });
                emit("</ignoredErrors>");
            }
            emit("</worksheet>");
        }
    }
}
