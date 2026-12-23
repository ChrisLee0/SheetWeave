import io.github.chrislee0.sheetweave.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Collections;
import java.util.stream.IntStream;

/** Run from the repository root with examples on the classpath. */
public class ComponentReport {
    public static void main(String[] args) throws IOException {
        int count = args.length == 0 ? 12 : Integer.parseInt(args[0]);
        SheetWeave builder = SheetWeave.create()
            .componentResource("List", "components/List.sw.xml", "components/List.scss")
            .componentResource("Section", "components/Section.sw.xml")
            .component("Footer", (data, context) ->
                Collections.singletonList(new Object[]{"Source", data}).iterator())
            .templateResource("components/Report.sw.xml");
        CompiledTemplate report = builder.compile();
        Path schemas = Files.createDirectories(Paths.get("target/schema"));
        Files.write(schemas.resolve("components.xsd"), builder.componentSchema().getBytes(StandardCharsets.UTF_8));
        Files.copy(Paths.get("src/main/resources/sheetweave.xsd"), schemas.resolve("sheetweave.xsd"),
            StandardCopyOption.REPLACE_EXISTING);
        for (ExcelFormat format : ExcelFormat.values()) {
            Path path = Paths.get("target/comparison." + format.extension());
            try (OutputStream out = Files.newOutputStream(path)) {
                report.render().format(format).mode(SheetWeave.Mode.STREAMING)
                    .bind("left", (Iterable<Integer>) () -> IntStream.range(0, count).iterator())
                    .bind("right", (Iterable<Integer>) () -> IntStream.range(0, count / 2).iterator())
                    .bind("source", "Synthetic").writeTo(out);
            }
        }
    }
}
