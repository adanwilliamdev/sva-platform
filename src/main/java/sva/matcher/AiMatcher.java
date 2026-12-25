package sva.matcher;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Motor de compatibilidade candidato x vaga.
 *
 * <ul>
 *   <li>similaridade textual: TF-IDF (unigramas + bigramas) + cosseno, reproduzindo os defaults do
 *       {@code TfidfVectorizer} do scikit-learn (idf suavizado, tf bruto, norma L2);
 *   <li>habilidades: palavras inteiras e sinônimos ({@link SkillTerms}), procuradas no campo digitado e no
 *       texto do currículo; o matching difuso (limiar 0.75) cobre pequenos erros de digitação.
 * </ul>
 *
 * <p>Roda 100% local, sem API externa. Todas as funções são puras e sem estado.
 */
public final class AiMatcher {

    static final Set<String> PT_STOPWORDS = Set.copyOf(Arrays.asList((
            "a e o que de da do em um para com não uma os as seu sua seus suas por mais menos muito pouco "
            + "todo toda sempre nunca cada como quando onde quem porque então assim mas ou pois se já ainda "
            + "também apenas sob sobre após antes durante dentro fora sem entre através contra depois novo nova "
            + "antigo antiga grande pequeno melhor pior bom ruim ser estar ter haver poder dever querer fazer "
            + "ano anos trabalho empresa empresas cargo equipe projeto projetos nos na no às ao aos pelo pela "
            + "este esta isso aquele aquela the and for with").split(" ")));

    /** Quão parecidas (0-1) duas skills precisam ser para contar como a mesma. */
    public static final double FUZZY_MATCH_THRESHOLD = 0.75;

    /** Abaixo deste tamanho não há comparação difusa: uma letra de diferença muda a tecnologia. */
    private static final int MIN_FUZZY_LENGTH = 5;

    private static final double DBL_EPSILON = 2.220446049250313e-16;
    // Mesmo padrão do scikit-learn: palavras com 2+ caracteres (Unicode).
    private static final Pattern TOKEN = Pattern.compile("\\b\\w\\w+\\b", Pattern.UNICODE_CHARACTER_CLASS);
    private static final Pattern PUNCT = Pattern.compile("[^\\w\\s]", Pattern.UNICODE_CHARACTER_CLASS);

    private AiMatcher() {
    }

    // --- tipos -----------------------------------------------------------------------------------

    public record ResumeData(String skills, String experience, String education, String rawText) {
    }

    public record JobData(String title, String description, String skillsRequired, String requirements) {
    }

    public record Breakdown(
            double skillMatch,
            double textSimilarity,
            int matchedSkills,
            int totalSkills,
            List<String> matchedSkillNames,
            List<String> jobSkills,
            List<String> resumeSkills) {
    }

    public record MatchResult(double score, String feedback, Breakdown breakdown) {
    }

    // --- utilidades ------------------------------------------------------------------------------

    /** Arredonda em 2 casas com "meio para cima" (como o Math.round do JS), não o "banker's rounding". */
    public static double round2(double value) {
        return Math.floor((value + DBL_EPSILON) * 100 + 0.5) / 100;
    }

    /** Extrai palavras-chave relevantes (sem stopwords e sem palavras curtas). */
    public static List<String> extractKeywords(String text) {
        if (text == null || text.isEmpty()) {
            return List.of();
        }
        String cleaned = PUNCT.matcher(text.toLowerCase(Locale.ROOT)).replaceAll(" ");
        List<String> words = new ArrayList<>();
        for (String word : cleaned.trim().split("\\s+")) {
            if (word.codePointCount(0, word.length()) > 2 && !PT_STOPWORDS.contains(word)) {
                words.add(word);
            }
        }
        return words;
    }

    /** Converte campo JSON (ou string separada por vírgula) em lista de strings. */
    public static List<String> parseJsonField(String fieldValue) {
        if (fieldValue == null || fieldValue.isEmpty()) {
            return List.of();
        }
        Optional<Object> parsed = MiniJson.parse(fieldValue);
        if (parsed.isEmpty()) {
            List<String> items = new ArrayList<>();
            for (String item : fieldValue.split(",")) {
                if (!item.strip().isEmpty()) {
                    items.add(item.strip());
                }
            }
            return items;
        }
        Object data = parsed.get();
        if (data instanceof List<?> list) {
            List<String> out = new ArrayList<>();
            for (Object item : list) {
                out.add(pyStr(item));
            }
            return out;
        }
        if (data instanceof String s) {
            return List.of(s);
        }
        return List.of();
    }

    /** Equivalente a {@code " ".join(str(i) for i in lista)} quando o texto é uma lista JSON; senão o próprio texto. */
    public static String textFromSkills(String skills) {
        Optional<Object> parsed = MiniJson.parse(skills);
        if (parsed.isPresent() && parsed.get() instanceof List<?> list) {
            List<String> parts = new ArrayList<>();
            for (Object item : list) {
                parts.add(pyStr(item));
            }
            return String.join(" ", parts);
        }
        return skills;
    }

    private static String pyStr(Object value) {
        if (value instanceof String s) {
            return s;
        }
        if (value instanceof Boolean b) {
            return b ? "True" : "False";
        }
        if (value instanceof MiniJson.JsonNull) {
            return "None";
        }
        return String.valueOf(value);
    }

    /**
     * Similaridade entre dois nomes de skill (0-1).
     *
     * <p>1.0 quando são iguais, sinônimos ou um contém o outro em <b>palavras inteiras</b> ("Spring" em
     * "Spring Boot", mas nunca "Java" em "JavaScript"). Fora isso, a comparação difusa serve apenas para
     * erros de digitação.
     */
    public static double skillsSimilar(String a, String b) {
        List<String> x = SkillTerms.normalize(a);
        List<String> y = SkillTerms.normalize(b);
        if (x.isEmpty() || y.isEmpty()) {
            return 0.0;
        }
        if (SkillTerms.containsWords(x, y) || SkillTerms.containsWords(y, x)) {
            return 1.0;
        }
        String left = String.join(" ", x);
        String right = String.join(" ", y);
        // Nomes curtos (SQL/NoSQL) ou um dentro do outro (React/Preact) são tecnologias diferentes.
        if (Math.min(left.length(), right.length()) < MIN_FUZZY_LENGTH
                || left.contains(right) || right.contains(left)) {
            return 0.0;
        }
        return SequenceRatio.ratio(left, right);
    }

    /** Percentual de habilidades da vaga cobertas pelo currículo (com matching difuso) e quais casaram. */
    public static SkillMatch calculateSkillMatch(List<String> resumeSkills, List<String> jobSkills) {
        return calculateSkillMatch(resumeSkills, "", jobSkills);
    }

    /**
     * Como acima, procurando também cada habilidade no texto extraído do currículo (somente palavras
     * inteiras e sinônimos, sem comparação difusa).
     */
    public static SkillMatch calculateSkillMatch(List<String> resumeSkills, String resumeText, List<String> jobSkills) {
        if (jobSkills.isEmpty()) {
            return new SkillMatch(0.0, List.of());
        }
        List<List<String>> segments = SkillTerms.index(resumeText);
        List<String> matched = new ArrayList<>();
        for (String jobSkill : jobSkills) {
            double best = 0.0;
            for (String resumeSkill : resumeSkills) {
                best = Math.max(best, skillsSimilar(jobSkill, resumeSkill));
            }
            List<String> wanted = SkillTerms.normalize(jobSkill);
            if (best >= FUZZY_MATCH_THRESHOLD
                    || segments.stream().anyMatch(s -> SkillTerms.containsWords(s, wanted))) {
                matched.add(jobSkill);
            }
        }
        return new SkillMatch((double) matched.size() / jobSkills.size() * 100, matched);
    }

    public record SkillMatch(double percent, List<String> matched) {
    }

    // --- TF-IDF + cosseno (equivalente ao TfidfVectorizer(ngram_range=(1, 2)) do sklearn) --------

    /** Unigramas + bigramas, formados depois da remoção das stopwords (como no sklearn). */
    private static List<String> analyze(String text) {
        List<String> tokens = new ArrayList<>();
        var matcher = TOKEN.matcher(text.toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            String token = matcher.group();
            if (!PT_STOPWORDS.contains(token)) {
                tokens.add(token);
            }
        }
        List<String> terms = new ArrayList<>(tokens);
        for (int i = 0; i + 1 < tokens.size(); i++) {
            terms.add(tokens.get(i) + " " + tokens.get(i + 1));
        }
        return terms;
    }

    private static Map<String, Integer> count(List<String> terms) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String term : terms) {
            counts.merge(term, 1, Integer::sum);
        }
        return counts;
    }

    /**
     * Similaridade (0-100) entre o texto do currículo e o da vaga.
     *
     * <p>idf = ln((1 + n) / (1 + df)) + 1 (suavizado), tf = contagem bruta, vetores com norma L2.
     */
    public static double calculateTextSimilarity(String resumeText, String jobText) {
        String resume = resumeText == null ? "" : resumeText.strip();
        String job = jobText == null ? "" : jobText.strip();
        if (resume.isEmpty() || job.isEmpty()) {
            return 0.0;
        }

        Map<String, Integer> docA = count(analyze(resume));
        Map<String, Integer> docB = count(analyze(job));
        Set<String> vocabulary = new HashSet<>(docA.keySet());
        vocabulary.addAll(docB.keySet());
        if (vocabulary.isEmpty()) { // corpus vazio após remoção de stopwords
            return 0.0;
        }

        int n = 2;
        Map<String, Double> vecA = new LinkedHashMap<>();
        Map<String, Double> vecB = new LinkedHashMap<>();
        for (String term : vocabulary) {
            int df = (docA.containsKey(term) ? 1 : 0) + (docB.containsKey(term) ? 1 : 0);
            double idf = Math.log((double) (1 + n) / (1 + df)) + 1;
            Integer ca = docA.get(term);
            Integer cb = docB.get(term);
            if (ca != null) {
                vecA.put(term, ca * idf);
            }
            if (cb != null) {
                vecB.put(term, cb * idf);
            }
        }

        double normA = Math.sqrt(vecA.values().stream().mapToDouble(w -> w * w).sum());
        double normB = Math.sqrt(vecB.values().stream().mapToDouble(w -> w * w).sum());
        if (normA == 0 || normB == 0) {
            return 0.0;
        }
        double dot = 0.0;
        for (Map.Entry<String, Double> e : vecA.entrySet()) {
            dot += e.getValue() * vecB.getOrDefault(e.getKey(), 0.0);
        }
        return round2(dot / (normA * normB) * 100);
    }

    // --- score final -----------------------------------------------------------------------------

    /** Score de compatibilidade completo entre currículo e vaga (0-100). */
    public static MatchResult calculateCompatibility(ResumeData resume, JobData job) {
        List<String> resumeSkills = parseJsonField(resume.skills());
        List<String> jobSkills = parseJsonField(job.skillsRequired());
        List<String> resumeExperience = parseJsonField(resume.experience()).stream().map(Negation::strip).toList();
        List<String> resumeEducation = parseJsonField(resume.education()).stream().map(Negation::strip).toList();
        String resumeRawText = Negation.strip(resume.rawText());

        String resumeFullText = String.join(" ",
                String.join(" ", resumeSkills),
                String.join(" ", resumeExperience),
                String.join(" ", resumeEducation),
                resumeRawText);
        String jobFullText = String.join(" ",
                nullToEmpty(job.title()),
                nullToEmpty(job.description()),
                String.join(" ", jobSkills),
                nullToEmpty(job.requirements()));

        SkillMatch skills = calculateSkillMatch(resumeSkills, resumeRawText, jobSkills);
        double textScore = calculateTextSimilarity(resumeFullText, jobFullText);

        double finalScore = round2(Math.min(skills.percent() * 0.6 + textScore * 0.4, 100));

        int total = jobSkills.size();
        int matched = skills.matched().size();
        String feedback;
        if (finalScore >= 80) {
            feedback = "Excelente compatibilidade! O candidato é altamente recomendado.";
        } else if (finalScore >= 60) {
            feedback = "Boa compatibilidade. " + matched + "/" + total + " habilidades correspondentes.";
        } else if (finalScore >= 40) {
            feedback = "Compatibilidade moderada. " + matched + "/" + total + " habilidades correspondem.";
        } else {
            feedback = "Baixa compatibilidade. O candidato pode não ser adequado.";
        }

        return new MatchResult(finalScore, feedback, new Breakdown(
                round2(skills.percent()), round2(textScore), matched, total,
                skills.matched(), jobSkills, resumeSkills));
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
