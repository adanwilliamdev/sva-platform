package sva.service;

import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Interpreta a faixa salarial digitada em texto livre (ex.: "R$ 8.000 - R$ 12.000", "8 a 12 mil", "10k"). */
public final class Salary {
    private static final String NUMBER = "(\\d+(?:[.,]\\d+)*)";
    private static final String THOUSAND = "(\\s*(?:mil|k)(?!\\p{L}))?";
    /** Primeiro valor e, se for uma faixa, o segundo. */
    private static final Pattern VALUES = Pattern.compile(
            NUMBER + THOUSAND + "(?:\\s*(?:-|–|—|a|até)\\s*(?:r\\$\\s*)?" + NUMBER + THOUSAND + ")?",
            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern CURRENCY = Pattern.compile("r\\$", Pattern.CASE_INSENSITIVE);
    private static final BigDecimal THOUSAND_VALUE = BigDecimal.valueOf(1000);
    private static final BigDecimal MAX = BigDecimal.valueOf(1_000_000_000_000L);

    private Salary() {}

    /** Piso da faixa em reais; 0 se o texto não informa valor. */
    public static long floor(String text) {
        if (text == null) {
            return 0;
        }
        Matcher m = VALUES.matcher(text);
        Matcher currency = CURRENCY.matcher(text);
        // havendo "R$", ignora números anteriores ("13º + R$ 5.000")
        if (!(currency.find() && m.find(currency.start())) && !m.find(0)) {
            return 0;
        }
        BigDecimal value = number(m.group(1));
        // em "8 a 12 mil" o "mil" vale para os dois lados
        boolean thousands = m.group(2) != null
                || (m.group(4) != null && value.compareTo(THOUSAND_VALUE) < 0);
        if (thousands) {
            value = value.multiply(THOUSAND_VALUE);
        }
        return value.min(MAX).longValue();
    }

    private static BigDecimal number(String s) {
        if (s.matches("\\d{1,3}(\\.\\d{3})+(,\\d+)?")) { // 8.000,50
            s = s.replace(".", "").replace(',', '.');
        } else if (s.matches("\\d{1,3}(,\\d{3})+(\\.\\d+)?")) { // 8,000.50
            s = s.replace(",", "");
        } else if (s.matches("\\d+([.,]\\d+)?")) { // 8000 ou 8,5
            s = s.replace(',', '.');
        } else {
            s = s.split("[.,]")[0];
        }
        return new BigDecimal(s);
    }
}
