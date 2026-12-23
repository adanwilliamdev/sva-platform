package sva.matcher;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Comparação de habilidades por <b>palavras inteiras</b>, com tabela de sinônimos.
 *
 * <p>Para cadastrar um sinônimo, acrescente uma linha em {@link #SYNONYMS}: a primeira forma é a
 * canônica e as demais são equivalentes a ela.
 */
final class SkillTerms {

    private static final String[][] SYNONYMS = {
        {"javascript", "js", "java script", "ecmascript"},
        {"typescript", "ts"},
        {"kubernetes", "k8s"},
        {"postgresql", "postgres"},
        {"node.js", "nodejs"},
        {"react", "react.js", "reactjs"},
        {"vue", "vue.js", "vuejs"},
        {"angular", "angularjs", "angular.js"},
        {"spring boot", "springboot", "spring-boot"},
        {"go", "golang"},
        {"c#", "csharp", "c sharp"},
        {"c++", "cpp"},
        {".net", "dotnet"},
        {"aws", "amazon web services"},
        {"gcp", "google cloud platform", "google cloud"},
        {"ci/cd", "cicd", "ci cd"},
        {"machine learning", "ml", "aprendizado de máquina"},
        {"power bi", "powerbi"},
        {"rest", "restful"},
        {"microsserviços", "microsserviço", "microservices", "microserviços"},
    };

    /** Letras, números e os sinais que fazem parte de nomes técnicos (C++, C#, Node.js, .NET). */
    private static final Pattern SEPARATOR = Pattern.compile("[^\\p{L}\\p{M}\\p{N}+#._-]+");
    private static final Pattern EDGES = Pattern.compile("^(?:[_-]|\\.(?!net\\b))+|[._-]+$");
    /** Pontuação que encerra um trecho: uma habilidade composta não atravessa vírgula ou fim de frase. */
    private static final Pattern SEGMENT = Pattern.compile("[,;|•()\\[\\]]|[.!?:](?=\\s)");

    /**
     * "R", "C" e "Go" soltos num texto corrido geram ruído ("R$ 4.000", "João R. Silva",
     * "CNH categoria C"). Só contam em maiúscula e em contexto de lista ou após "em", "com" etc.
     */
    private static final Pattern SHORT_NAME =
            Pattern.compile("(?<![\\p{L}\\p{N}_.+#-])(?:R|C|Go|GO)(?![\\p{L}\\p{N}_+#-])", Pattern.CASE_INSENSITIVE);
    private static final Pattern LIST_BEFORE = Pattern.compile(
            "(?:^|[,;/|•:(\\n-]|(?<![\\p{L}])(?:e|em|com|linguagem|linguagens|and|in))[ \\t]*$");
    private static final Pattern LIST_AFTER = Pattern.compile(
            "^(?:[ \\t]*(?:$|[,;/|•)\\r\\n])|\\.(?![ \\t]*\\p{Lu})|[ \\t]+(?:e|and)[ \\t])");

    private static final Map<List<String>, List<String>> CANONICAL = new HashMap<>();
    private static final int LONGEST_VARIANT;

    static {
        int longest = 1;
        for (String[] group : SYNONYMS) {
            List<String> canonical = words(group[0]);
            for (String variant : group) {
                List<String> key = words(variant);
                CANONICAL.put(key, canonical);
                longest = Math.max(longest, key.size());
            }
        }
        LONGEST_VARIANT = longest;
    }

    private SkillTerms() {
    }

    /** Palavras de um nome de habilidade, já com os sinônimos trocados pela forma canônica. */
    static List<String> normalize(String text) {
        List<String> words = words(text);
        List<String> out = new ArrayList<>();
        for (int i = 0; i < words.size(); ) {
            int size = Math.min(LONGEST_VARIANT, words.size() - i);
            while (size > 1 && !CANONICAL.containsKey(words.subList(i, i + size))) {
                size--;
            }
            List<String> piece = words.subList(i, i + size);
            out.addAll(CANONICAL.getOrDefault(piece, piece));
            i += size;
        }
        return out;
    }

    /** {@code true} se {@code part} aparece em {@code whole} como sequência de palavras inteiras. */
    static boolean containsWords(List<String> whole, List<String> part) {
        return !part.isEmpty() && Collections.indexOfSubList(whole, part) >= 0;
    }

    /** Texto do currículo preparado para procurar várias habilidades. */
    static List<List<String>> index(String text) {
        List<List<String>> segments = new ArrayList<>();
        if (text == null) {
            return segments;
        }
        var matcher = SHORT_NAME.matcher(text);
        StringBuilder clean = new StringBuilder();
        while (matcher.find()) {
            boolean keep = Character.isUpperCase(matcher.group().charAt(0))
                    && LIST_BEFORE.matcher(text.substring(Math.max(0, matcher.start() - 20), matcher.start())).find()
                    && LIST_AFTER.matcher(text.substring(matcher.end(), Math.min(text.length(), matcher.end() + 20))).find();
            matcher.appendReplacement(clean, keep ? matcher.group() : " , ");
        }
        matcher.appendTail(clean);
        for (String segment : SEGMENT.split(clean)) {
            List<String> words = normalize(segment);
            if (!words.isEmpty()) {
                segments.add(words);
            }
        }
        return segments;
    }

    private static List<String> words(String text) {
        List<String> words = new ArrayList<>();
        for (String raw : SEPARATOR.split(text.toLowerCase(Locale.ROOT))) {
            String word = EDGES.matcher(raw).replaceAll("");
            if (!word.isEmpty()) {
                words.add(word);
            }
        }
        return words;
    }
}
