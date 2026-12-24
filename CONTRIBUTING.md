# Contributing to SheetWeave

Use Java 8 language features and APIs. Keep runtime dependencies limited to the JDK.
Start with the [architecture](docs/architecture.md) and choose the smallest layer that owns the behavior.

## Before opening a pull request

1. Run `mvn clean verify`. CI tests JDK 8, 17 and 21.
2. Compile [all examples](examples/README.md) and run the ones affected by your change.
3. Prioritize XLSX display and interaction in desktop office applications. Keep XLSB smoke coverage. For writer changes, inspect generated XLSX parts and XLSB records. Cover invalid inputs and failures as well as successful writes. For hot paths, rerun the [benchmark](benchmarks/README.md).
4. Update both READMEs and the [AI guide](docs/SheetWeave-AI-Guide.md) for public behavior changes. Include a migration note for breaking changes. Keep the profile grammar, validation and examples consistent.
5. Run `git diff --check` and review the staged files. Use fictional data. Keep generated reports, credentials and IDE files out of Git.

Describe the problem, the new behavior, limitations and checks in the pull request. Say which spreadsheet readers you actually tested.
