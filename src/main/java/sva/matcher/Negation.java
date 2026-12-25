package sva.matcher;

import java.util.regex.Pattern;

/**
 * Remove do texto os trechos em que o candidato nega conhecimento ("não tenho experiência com X",
 * "nunca usei X"), para que não contem como habilidade nem como similaridade.
 *
 * <p>O trecho vai da expressão de negação até o fim da frase, uma adversativa ("mas", "porém") ou o
 * início de uma afirmação. É uma heurística: só reconhece as expressões listadas em {@link #CUE}.
 */
final class Negation {

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;

    private static final String KNOWLEDGE = "(?:experi[eê]ncia|conhecimento|viv[eê]ncia|dom[ií]nio)s?";

    private static final String CUE = "(?<![\\p{L}\\p{N}])(?:"
            + "(?:n[aã]o\\s+(?:tenho|possuo)|sem)\\s+(?:(?:nenhum|nenhuma|qualquer)\\s+)?" + KNOWLEDGE
            + "|nenhum[a]?\\s+" + KNOWLEDGE
            + "|n[aã]o\\s+(?:conhe[cç]o|sei|domino|uso|utilizo|programo|usei|utilizei|trabalho\\s+com|trabalhei\\s+com)"
            + "|nunca\\s+(?:trabalhei|usei|utilizei|programei|atuei|mexi|estudei)"
            + "|desconhe[cç]o"
            + "|no\\s+experience\\s+(?:with|in)"
            + "|never\\s+(?:used|worked)"
            + ")(?![\\p{L}\\p{N}])";

    /** Onde a negação termina. Quebra de linha depois de vírgula ou conectivo não encerra (texto de PDF). */
    private static final String END = "(?=$"
            + "|[;!?•|]|\\.(?=\\s|$)"
            + "|(?<!,|\\be|\\bnem|\\bcom|\\bem|\\bde)[ \\t]*\\r?\\n"
            + "|(?<![\\p{L}])(?:mas|por[eé]m|contudo|entretanto|but)(?![\\p{L}])"
            + "|(?:,|(?<![\\p{L}])e(?![\\p{L}]))\\s*(?:j[aá]\\s+)?(?:tenho|possuo|domino|conhe[cç]o|sei|uso|utilizo"
            + "|trabalho|trabalhei|atuo|atuei|com\\s+experi[eê]ncia|experi[eê]ncia)(?![\\p{L}]))";

    private static final Pattern NEGATED = Pattern.compile(CUE + "[\\s\\S]*?" + END, FLAGS);

    private Negation() {
    }

    static String strip(String text) {
        return text == null ? "" : NEGATED.matcher(text).replaceAll(" . ");
    }
}
