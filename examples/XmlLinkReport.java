import io.github.chrislee0.sheetweave.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public final class XmlLinkReport {
    private static Map<String,String> order(String id, String name, String region) {
        Map<String,String> row=new HashMap<>();
        row.put("id",id);
        row.put("name",name);
        row.put("region",region);
        row.put("url","https://example.org/orders/"+id);
        return row;
    }

    public static void main(String[] args) throws IOException {
        CompiledTemplate plan=SheetWeave.create().templateResource("links/Report.sw.xml")
            .stylesheet("th, td { border-color: #94A8BC; } .bold { font-weight: bold; }").compile();
        List<Map<String,String>> orders=Arrays.asList(
            order("ORD-001","Desk lamp","North West"), order("ORD-002","Chair","广州"));
        for (ExcelFormat format:ExcelFormat.values()) {
            Path path=Paths.get("target","xml-links."+format.extension());
            plan.render("summary", orders.subList(0,1)).bind("orders", orders).writeTo(path);
        }
    }
}
