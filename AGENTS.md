# Working on SheetWeave

For **using the library** in an application, start with [the report generation guide](docs/SheetWeave-AI-Guide.md). Verify methods against the checkout or the consuming project's exact dependency. The snapshot version alone cannot identify an API.

For **changing the library**, follow [CONTRIBUTING.md](CONTRIBUTING.md). Keep generated workbooks in `target/`. Read the [architecture](docs/architecture.md) before changing the writers.

- Keep sources lazy and single-pass. Test empty input, exact page boundaries, failure cleanup and ownership of streams.
- Keep format-independent normalization and layout shared. Prioritize XLSX in office applications. Smoke-test XLSB and document known differences.
- Keep execution state per rendering. Only share immutable styles, profiles and repeatable sources across jobs.
- Test public examples with Java 8. Keep business-specific calculations in example or application code.
