package io.github.chrislee0.sheetweave;

/** Excel background error checks. Does not change values or calculation results. */
public enum IgnoredError {
    NUMBER_STORED_AS_TEXT("numberStoredAsText"), EVAL_ERROR("evalError"),
    TWO_DIGIT_TEXT_YEAR("twoDigitTextYear"), FORMULA("formula"),
    FORMULA_RANGE("formulaRange"), UNLOCKED_FORMULA("unlockedFormula"),
    EMPTY_CELL_REFERENCE("emptyCellReference"), LIST_DATA_VALIDATION("listDataValidation"),
    CALCULATED_COLUMN("calculatedColumn");

    final String xml;
    IgnoredError(String xml) { this.xml=xml; }
    static IgnoredError parse(String name) {
        for (IgnoredError e:values()) if (e.xml.equals(name)) return e;
        throw new SheetWeaveException("Unknown error check "+name);
    }
}
