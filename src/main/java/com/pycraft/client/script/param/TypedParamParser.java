package com.pycraft.client.script.param;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class TypedParamParser {
    private static final Pattern CLASS_PATTERN =
            Pattern.compile("^class\\s+PARAM(?:\\s*\\([^)]*\\))?\\s*:");
    private static final Pattern FIELD_PATTERN =
            Pattern.compile(
                    "^([A-Za-z_][A-Za-z0-9_]*)\\s*:\\s*"
                            + "TYPES\\.([A-Za-z_][A-Za-z0-9_]*)\\s*"
                            + "(?:\\[([^\\]]*)\\])?\\s*=\\s*(.+)$");

    static ParamSchemaParser.Result parse(List<String> lines) {
        int classLine = findParamClass(lines);
        if (classLine < 0) {
            return new ParamSchemaParser.Result(List.of(), null);
        }

        int classIndent = leadingIndent(lines.get(classLine));
        int bodyIndent = -1;
        List<ParamSchema> schemas = new ArrayList<>();
        Set<String> names = new HashSet<>();
        try {
            for (int index = classLine + 1; index < lines.size(); index++) {
                String line = stripComment(lines.get(index));
                if (line.isBlank()) {
                    continue;
                }
                int indent = leadingIndent(line);
                if (indent <= classIndent) {
                    break;
                }
                if (bodyIndent < 0) {
                    bodyIndent = indent;
                }
                if (indent != bodyIndent) {
                    continue;
                }

                Matcher field = FIELD_PATTERN.matcher(line.strip());
                if (!field.matches()) {
                    continue;
                }
                String name = field.group(1);
                if (!names.add(name)) {
                    throw new IllegalArgumentException("duplicate parameter: " + name);
                }
                ParamSchema schema = parseField(
                        name,
                        field.group(2),
                        field.group(3),
                        field.group(4).strip());
                schemas.add(schema);
            }
        } catch (RuntimeException exception) {
            return new ParamSchemaParser.Result(
                    List.of(),
                    "invalid PARAM schema: " + exception.getMessage());
        }
        return new ParamSchemaParser.Result(schemas, null);
    }

    private static int findParamClass(List<String> lines) {
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            if (leadingIndent(line) != 0) {
                continue;
            }
            if (CLASS_PATTERN.matcher(stripComment(line).strip()).find()) {
                return index;
            }
        }
        return -1;
    }

    private static ParamSchema parseField(
            String name,
            String rawType,
            String rawArguments,
            String rawDefault) {
        String type = rawType.toLowerCase(Locale.ROOT);
        List<String> arguments = rawArguments == null
                ? List.of()
                : splitArguments(rawArguments);

        return switch (type) {
            case "bool", "boolean" -> {
                requireArgumentCount(name, type, arguments, 0, 0);
                yield new BoolParam(name, parseBoolean(name, rawDefault));
            }
            case "int" -> {
                if (arguments.size() == 1) {
                    throw new IllegalArgumentException(
                            name + ": TYPES.INT expects 0 or 2 arguments, got 1");
                }
                requireArgumentCount(name, type, arguments, 0, 2);
                int minimum = arguments.isEmpty()
                        ? Integer.MIN_VALUE
                        : parseInt(name, arguments.get(0), "min");
                int maximum = arguments.isEmpty()
                        ? Integer.MAX_VALUE
                        : parseInt(name, arguments.get(1), "max");
                yield new IntParam(
                        name,
                        parseInt(name, rawDefault, "default"),
                        minimum,
                        maximum);
            }
            case "float" -> {
                if (arguments.size() == 1) {
                    throw new IllegalArgumentException(
                            name + ": TYPES.FLOAT expects 0, 2, or 3 arguments, got 1");
                }
                requireArgumentCount(name, type, arguments, 0, 3);
                float minimum = arguments.isEmpty()
                        ? -Float.MAX_VALUE
                        : parseFloat(name, arguments.get(0), "min");
                float maximum = arguments.isEmpty()
                        ? Float.MAX_VALUE
                        : parseFloat(name, arguments.get(1), "max");
                float precision = arguments.size() < 3
                        ? 0.01F
                        : parseFloat(name, arguments.get(2), "precision");
                yield new FloatParam(
                        name,
                        parseFloat(name, rawDefault, "default"),
                        minimum,
                        maximum,
                        precision);
            }
            case "string", "str" -> {
                requireArgumentCount(name, type, arguments, 0, 1);
                int maxLength = arguments.isEmpty()
                        ? 256
                        : parseInt(name, arguments.get(0), "max_len");
                yield new StringParam(
                        name,
                        parseString(name, rawDefault, "default"),
                        maxLength);
            }
            case "select" -> {
                if (arguments.isEmpty()) {
                    throw new IllegalArgumentException(
                            name + ": TYPES.SELECT requires at least one option");
                }
                List<String> options = new ArrayList<>();
                for (String argument : arguments) {
                    options.add(parseString(name, argument, "options"));
                }
                yield new SelectParam(
                        name,
                        parseString(name, rawDefault, "default"),
                        options);
            }
            case "key" -> {
                Set<String> allowed = new LinkedHashSet<>();
                for (String argument : arguments) {
                    allowed.add(parseString(name, argument, "allowed"));
                }
                yield new KeyParam(
                        name,
                        parseString(name, rawDefault, "default"),
                        allowed);
            }
            default -> throw new IllegalArgumentException(name + ": unknown type TYPES." + rawType);
        };
    }

    private static void requireArgumentCount(
            String name,
            String type,
            List<String> arguments,
            int minimum,
            int maximum) {
        if (arguments.size() < minimum || arguments.size() > maximum) {
            String expected = minimum == maximum
                    ? Integer.toString(minimum)
                    : minimum + "-" + maximum;
            throw new IllegalArgumentException(
                    name + ": TYPES." + type.toUpperCase(Locale.ROOT)
                            + " expects " + expected + " argument(s), got " + arguments.size());
        }
    }

    private static boolean parseBoolean(String name, String value) {
        return switch (value.strip()) {
            case "True" -> true;
            case "False" -> false;
            default -> throw new IllegalArgumentException(
                    name + ": default must be True or False");
        };
    }

    private static int parseInt(String name, String value, String field) {
        try {
            return Integer.parseInt(value.strip().replace("_", ""));
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    name + ": " + field + " must be an integer: " + value,
                    exception);
        }
    }

    private static float parseFloat(String name, String value, String field) {
        try {
            return Float.parseFloat(value.strip().replace("_", ""));
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    name + ": " + field + " must be a number: " + value,
                    exception);
        }
    }

    private static String parseString(String name, String value, String field) {
        String trimmed = value.strip();
        if (trimmed.length() < 2) {
            throw new IllegalArgumentException(name + ": " + field + " must be a string");
        }
        char quote = trimmed.charAt(0);
        if ((quote != '"' && quote != '\'')
                || trimmed.charAt(trimmed.length() - 1) != quote) {
            throw new IllegalArgumentException(name + ": " + field + " must be a string");
        }

        StringBuilder decoded = new StringBuilder();
        for (int index = 1; index < trimmed.length() - 1; index++) {
            char character = trimmed.charAt(index);
            if (character != '\\' || index + 1 >= trimmed.length() - 1) {
                decoded.append(character);
                continue;
            }
            char escaped = trimmed.charAt(++index);
            switch (escaped) {
                case 'n' -> decoded.append('\n');
                case 'r' -> decoded.append('\r');
                case 't' -> decoded.append('\t');
                case 'b' -> decoded.append('\b');
                case 'f' -> decoded.append('\f');
                case '\\' -> decoded.append('\\');
                case '\'' -> decoded.append('\'');
                case '"' -> decoded.append('"');
                case 'x' -> {
                    int end = Math.min(trimmed.length() - 1, index + 3);
                    decoded.appendCodePoint(Integer.parseInt(
                            trimmed.substring(index + 1, end),
                            16));
                    index = end - 1;
                }
                case 'u' -> {
                    int end = Math.min(trimmed.length() - 1, index + 5);
                    decoded.append((char) Integer.parseInt(
                            trimmed.substring(index + 1, end),
                            16));
                    index = end - 1;
                }
                default -> decoded.append(escaped);
            }
        }
        return decoded.toString();
    }

    private static List<String> splitArguments(String raw) {
        List<String> arguments = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        char quote = 0;
        boolean escaped = false;
        int parentheses = 0;
        for (int index = 0; index < raw.length(); index++) {
            char character = raw.charAt(index);
            if (escaped) {
                current.append(character);
                escaped = false;
                continue;
            }
            if (character == '\\' && quote != 0) {
                current.append(character);
                escaped = true;
                continue;
            }
            if (quote != 0) {
                current.append(character);
                if (character == quote) {
                    quote = 0;
                }
                continue;
            }
            if (character == '"' || character == '\'') {
                quote = character;
                current.append(character);
            } else if (character == '(') {
                parentheses++;
                current.append(character);
            } else if (character == ')') {
                parentheses--;
                current.append(character);
            } else if (character == ',' && parentheses == 0) {
                arguments.add(current.toString().strip());
                current.setLength(0);
            } else {
                current.append(character);
            }
        }
        if (!current.toString().isBlank()) {
            arguments.add(current.toString().strip());
        }
        if (arguments.size() == 1) {
            String value = arguments.getFirst();
            if (value.startsWith("(") && value.endsWith(")")) {
                return splitArguments(value.substring(1, value.length() - 1));
            }
        }
        return List.copyOf(arguments);
    }

    private static String stripComment(String line) {
        char quote = 0;
        boolean escaped = false;
        for (int index = 0; index < line.length(); index++) {
            char character = line.charAt(index);
            if (escaped) {
                escaped = false;
                continue;
            }
            if (character == '\\' && quote != 0) {
                escaped = true;
                continue;
            }
            if (quote != 0) {
                if (character == quote) {
                    quote = 0;
                }
                continue;
            }
            if (character == '"' || character == '\'') {
                quote = character;
            } else if (character == '#') {
                return line.substring(0, index);
            }
        }
        return line;
    }

    private static int leadingIndent(String line) {
        int indent = 0;
        while (indent < line.length() && Character.isWhitespace(line.charAt(indent))) {
            indent++;
        }
        return indent;
    }

    private TypedParamParser() {
    }
}
