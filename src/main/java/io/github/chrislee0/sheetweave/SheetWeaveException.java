package io.github.chrislee0.sheetweave;

/** Invalid report configuration, layout, expression or input value. */
public final class SheetWeaveException extends IllegalArgumentException {
    private static final long serialVersionUID = 1L;

    private String location;

    void locate(Diagnostic event) {
        if (location==null) location = event.toString();
    }

    @Override public String getMessage() {
        return location==null ? super.getMessage() : super.getMessage()+" ("+location+")";
    }

    static void check(boolean ok, String message) {
        if (!ok) throw new SheetWeaveException(message);
    }

    public SheetWeaveException(String message) { super(message); }
    public SheetWeaveException(String message, Throwable cause) { super(message, cause); }
}
