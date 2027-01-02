package sva.service;

/** Tamanhos máximos dos textos enviados pelos usuários. */
public final class Limits {
    public static final int SHORT_TEXT = 2_000;
    public static final int LONG_TEXT = 10_000;
    /** Texto extraído de um arquivo é cortado (não recusado) neste tamanho. */
    public static final int RAW_TEXT = 100_000;

    private Limits() {}

    public static void check(String field, String value, int max) {
        if (value != null && value.length() > max) {
            throw ApiException.unprocessable(field + ": no máximo " + max + " caracteres");
        }
    }
}
