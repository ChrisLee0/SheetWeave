package io.github.chrislee0.sheetweave;

/** Build a row plan once when this occurrence opens. Do not iterate the data to measure it. */
@FunctionalInterface
public interface Component {
    RowBlock render(RenderContext context);
}
