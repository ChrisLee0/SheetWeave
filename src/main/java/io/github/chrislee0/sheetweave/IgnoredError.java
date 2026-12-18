package io.github.chrislee0.sheetweave;

/** Excel background error checks. Does not change values or calculation results. */
public enum IgnoredError {
    NUMBER_STORED_AS_TEXT("numberStoredAsText", 2), EVAL_ERROR("evalError", 0),
    TWO_DIGIT_TEXT_YEAR("twoDigitTextYear", 5), FORMULA("formula", 4),
    FORMULA_RANGE("formulaRange", 3), UNLOCKED_FORMULA("unlockedFormula", 6),
    EMPTY_CELL_REFERENCE("emptyCellReference", 1), LIST_DATA_VALIDATION("listDataValidation", 7),
    CALCULATED_COLUMN("calculatedColumn", 8);

    final String xml;
    final int mask;
    IgnoredError(String xml, int bit) { this.xml=xml; this.mask=1 << bit; }
    static IgnoredError parse(String name) {
        for (IgnoredError e:values()) if (e.xml.equals(name)) return e;
        throw new SheetWeaveException("Unknown error check "+name);
    }
}
