# Run the example

From the repository root, with Maven and JDK 8+ installed (Linux/macOS):

```sh
mvn clean verify
mkdir -p target/examples
javac -encoding UTF-8 -cp "target/classes" -d target/examples examples/SalesReport.java
java -cp "target/examples:target/classes" SalesReport
```

Open `target/sales.xlsx`. Windows uses `;` instead of `:` as the classpath separator; you can also run `SalesReport.main` from an IDE with this Maven project on its classpath.

The template and stylesheet are shared with round-trip tests in `src/test/resources` to keep examples exercised by CI.

## One million rows

```sh
javac -encoding UTF-8 -cp target/classes -d target/examples examples/StreamingReport.java
java -Xmx32m -cp target/examples:target/classes StreamingReport XLSX
java -Xmx32m -cp target/examples:target/classes StreamingReport XLSB
```

Compare `target/large.xlsx` and `target/large.xlsb`. Each contains 1,000,001 data rows across two sheets. The first page ends with ID 999999. The second page includes ID 1000000 and the total.

## Component composition

Compile `examples/ComponentReport.java` as above. Include the examples directory for XML and SCSS resources.

```sh
javac -encoding UTF-8 -cp target/classes -d target/examples examples/ComponentReport.java
java -Xmx32m -cp target/examples:target/classes:examples ComponentReport 1000000
```

Omit the count for a twelve-row preview. Both formats use one compiled template and fresh inputs. Inspect `target/comparison.xlsx`, `target/comparison.xlsb` and the generated editor schemas under `target/schema/`.
