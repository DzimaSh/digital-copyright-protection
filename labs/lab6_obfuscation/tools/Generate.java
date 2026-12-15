import com.intellij.psi.tree.IElementType;
import org.jetbrains.kotlin.lexer.KotlinLexer;
import org.jetbrains.kotlin.lexer.KtTokens;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Воспроизводимые преобразования пяти конкретных файлов из лабораторной №3. */
public class Generate {
    private static final List<String> FILES = List.of(
        "Arithmetic.kt", "Rsa.kt", "Storage.kt", "Main.kt", "Demo.kt"
    );
    private static final Map<String, String> NAMES = new LinkedHashMap<>();

    // Одинаковое написание во всех этих файлах заменяется одинаково.
    // main, get/contains, внешние API и имена с неоднозначным контекстом оставлены.
    static {
        group("C", 0, "Bezout PublicKey KeyPair Encoding HashParameters Signed Verified SignatureFile Options");
        group("f", 0, "extendedGcd inverse powMod blocks hash sign verify strictUtf8 decimal readLimited"
            + " readFile writeNew publicText privateText exportKeys fields readPublic readPrivate"
            + " signatureText readSignature demo menu execute create generate parse privateKey publicKey params number");
        group("v", 0, "dispatcher factor power result modulus exponent base trace digest signature recovered"
            + " parameters signed valid encoding h0 phi state next sum key quotient nextR nextX nextY oldR oldX oldY"
            + " index points bits option options command allowed answer choice source names reader collision accepted"
            + " original changed changedSignature publicPath privatePath secret header expected attributes created"
            + " buffer channel lines pair path pub random input args");
        group("K", 0, "ALPHABET MAX_BITS MAX_INPUT HELP ALPHABET33 BYTES");
    }

    private static void group(String prefix, int start, String words) {
        for (String word : words.split(" ")) {
            String alias = String.format(Locale.ROOT, "%s%02d", prefix, start++);
            if (NAMES.putIfAbsent(word, alias) != null) throw new IllegalStateException(word);
        }
    }

    // Диспетчер заменяет только цикл двоичной степени. Остальная арифметика не меняется.
    private static String flatten(String source) {
        String loop = """
                while (power != ZERO) {
                    if (power.testBit(0)) result = (result * factor).mod(modulus)
                    trace?.add("$power | $factor | $result")
                    factor = (factor * factor).mod(modulus)
                    power = power.shiftRight(1)
                }
            """;
        String machine = """
                var dispatcher = 41
                while (true) {
                    when (dispatcher) {
                        26 -> {
                            trace?.add("$power | $factor | $result")
                            factor = (factor * factor).mod(modulus)
                            power = power.shiftRight(1)
                            dispatcher = 41
                        }
                        73 -> break
                        12 -> dispatcher = if (power.testBit(0)) 57 else 26
                        41 -> dispatcher = if (power == ZERO) 73 else 12
                        57 -> {
                            result = (result * factor).mod(modulus)
                            dispatcher = 26
                        }
                        else -> error("Недопустимое состояние")
                    }
                }
            """;
        int pos = source.indexOf(loop);
        if (pos < 0 || pos != source.lastIndexOf(loop)) {
            throw new IllegalStateException("Изменился исходный цикл powMod. Проверьте шаблон.");
        }
        return source.replace(loop, machine);
    }

    private record Token(IElementType type, String text) {
        boolean whitespace() { return type == KtTokens.WHITE_SPACE; }
        boolean comment() { return KtTokens.COMMENTS.contains(type); }
    }

    private static List<Token> tokens(String source) {
        KotlinLexer lexer = new KotlinLexer();
        lexer.start(source);
        List<Token> result = new ArrayList<>();
        while (lexer.getTokenType() != null) {
            result.add(new Token(lexer.getTokenType(), lexer.getTokenText()));
            lexer.advance();
        }
        return result;
    }

    private static String transform(String source, boolean rename, boolean lexical) {
        StringBuilder text = new StringBuilder();
        List<Token> expected = new ArrayList<>();
        String gap = "";
        String previous = "";
        for (Token token : tokens(source)) {
            IElementType type = token.type;
            String value = token.text;
            if (lexical && (token.whitespace() || token.comment())) {
                if (value.contains("\n")) gap = "\n";
                else if (gap.isEmpty()) gap = " ";
                continue;
            }
            if (rename && type == KtTokens.IDENTIFIER) value = NAMES.getOrDefault(value, value);
            if (lexical && type == KtTokens.INTEGER_LITERAL && value.matches("[0-9]+")) {
                value = "0x" + Integer.toHexString(Integer.parseInt(value));
            }
            if (lexical && type == KtTokens.REGULAR_STRING_PART &&
                Set.of("БГУИР", "БРУИР", "VALID", "INVALID").contains(value)) {
                StringBuilder escaped = new StringBuilder();
                value.chars().forEach(c -> escaped.append(String.format(Locale.ROOT, "\\u%04x", c)));
                value = escaped.toString();
            }
            if (lexical) {
                if (!previous.isEmpty() && (gap.equals("\n") ||
                    !(tight(previous) || tight(value)))) text.append(gap);
                gap = "";
                previous = value;
                // Строка с Unicode-escape лексически состоит из нескольких частей.
                if (type == KtTokens.REGULAR_STRING_PART && value.startsWith("\\u")) {
                    for (int i = 0; i < value.length(); i += 6) {
                        expected.add(new Token(KtTokens.ESCAPE_SEQUENCE, value.substring(i, i + 6)));
                    }
                } else expected.add(new Token(type, value));
            }
            text.append(value);
        }
        if (lexical) {
            text.append('\n');
            // Отсекаем склейку соседних лексем, например двух разных операторов.
            var actual = tokens(text.toString()).stream().filter(t -> !t.whitespace()).toList();
            if (!expected.equals(actual)) {
                int i = 0;
                while (i < Math.min(expected.size(), actual.size()) && expected.get(i).equals(actual.get(i))) i++;
                throw new IllegalStateException("Изменились границы лексем у позиции " + i + " в " +
                    expected.subList(Math.max(0, i - 4), Math.min(i + 4, expected.size())));
            }
        }
        return text.toString();
    }

    private static boolean tight(String s) {
        return s.length() == 1 && "(){},:.[]=+*".contains(s);
    }

    private static void write(String dir, String file, String source) throws IOException {
        Path target = Files.createDirectories(Path.of(dir)).resolve(file);
        if (!Files.exists(target) || !Files.readString(target).equals(source)) Files.writeString(target, source);
    }

    public static void main(String[] args) throws IOException {
        Set<String> used = new HashSet<>();
        if (new HashSet<>(NAMES.values()).size() != NAMES.size()) throw new IllegalStateException("Повтор имени");
        for (String file : FILES) {
            String original = Files.readString(Path.of("src/original", file));
            String flow = file.equals("Arithmetic.kt") ? flatten(original) : original;
            for (Token token : tokens(flow)) {
                if (token.type == KtTokens.IDENTIFIER) used.add(token.text);
            }
            write("src/lexical", file, transform(original, false, true));
            write("src/identifiers", file, transform(original, true, false));
            write("src/flow", file, flow);
            // Отдельный диагностический класс, ни в одну из сравниваемых программ не входит.
            if (file.equals("Arithmetic.kt")) {
                String hook = "        when (dispatcher) {";
                if (!flow.contains(hook)) throw new IllegalStateException("Нет точки наблюдения");
                write("build/probe", file, flow.replace(hook,
                    "        trace?.add(\"@state $dispatcher $power $factor $result\")\n" + hook));
            }
            write("src/lab6", file, transform(flow, true, true));
        }
        StringBuilder mapping = new StringBuilder("Исходное имя\tЗамена\n");
        NAMES.forEach((name, alias) -> {
            if (!used.contains(name) || used.contains(alias)) throw new IllegalStateException(name + " -> " + alias);
            mapping.append(name).append('\t').append(alias).append('\n');
        });
        write("examples", "names.tsv", mapping.toString());
        String tests = Files.readString(Path.of("src/test/Tests.kt"));
        write("build/renamed", "Tests.kt", transform(tests, true, false));
        System.out.println("Сформированы четыре варианта ЭЦП. Размер словаря — " + NAMES.size() + " имён.");
    }
}
