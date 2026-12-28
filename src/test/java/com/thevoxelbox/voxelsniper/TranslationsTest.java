package com.thevoxelbox.voxelsniper;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.sk89q.worldedit.util.translation.TranslationManager;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Validates the translations in the {@code translations} directory against the English source file.
 */
public class TranslationsTest {

    private static final Path TRANSLATIONS = Path.of("translations");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\d+}");
    private static final Pattern INVALID_COLOR = Pattern.compile("&(?![0-9a-fk-or]|\")"); // &" is used to explain the symbol
    private static final Pattern COMMAND = Pattern.compile("^&b/.*?(?= -- )", Pattern.MULTILINE);

    private static Map<String, String> load(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file)) {
            return new Gson().fromJson(reader, new TypeToken<Map<String, String>>() {
            }.getType());
        }
    }

    private static Map<String, String> loadEnglish() throws IOException {
        return load(Path.of("src/main/resources/lang/strings.json"));
    }

    private static List<String> find(Pattern pattern, String message) {
        return pattern.matcher(message).results().map(MatchResult::group).toList();
    }

    static List<String> translations() throws IOException {
        try (Stream<Path> files = Files.list(TRANSLATIONS)) {
            return files.filter(Files::isDirectory).map(file -> file.getFileName().toString()).sorted().toList();
        }
    }

    @ParameterizedTest
    @MethodSource("translations")
    public void matchesEnglishSource(String language) throws IOException {
        Map<String, String> english = loadEnglish();
        Map<String, String> translation = load(TRANSLATIONS.resolve(language).resolve("strings.json"));
        List<String> problems = new ArrayList<>();

        assertEquals(new TreeSet<>(english.keySet()), new TreeSet<>(translation.keySet()),
                language + " has different keys than the English file. Run './gradlew syncTranslations' to update it.");
        translation.forEach((key, message) -> {
            String source = english.get(key);
            if (!find(PLACEHOLDER, source).stream().sorted().toList().equals(find(PLACEHOLDER, message).stream().sorted().toList())) {
                problems.add(key + ": expected the placeholders " + find(PLACEHOLDER, source) + " but found " + message);
            }
            if (!find(COMMAND, source).equals(find(COMMAND, message))) {
                problems.add(key + ": expected the commands " + find(COMMAND, source) + " but found " + find(COMMAND, message));
            }
            if (INVALID_COLOR.matcher(message).find()) {
                problems.add(key + ": contains an invalid color code: " + message);
            }
            try {
                new MessageFormat(message.replace("'", "''")); // same as TranslationManager
            } catch (IllegalArgumentException e) {
                problems.add(key + ": " + e.getMessage());
            }
        });

        assertTrue(problems.isEmpty(), () -> language + " has problems:\n" + String.join("\n", problems));
    }

    @ParameterizedTest
    @MethodSource("translations")
    public void isUsedForItsLocale(String language) throws IOException {
        Locale locale = Locale.forLanguageTag(language);
        assertEquals(language, locale.toLanguageTag(), "Not a valid language code");
        // The files are in the 'lang' folder on a server
        TranslationManager manager = new TranslationManager(path -> TRANSLATIONS.resolve(path.substring("lang/".length())));

        Map<String, String> loaded = manager.getTranslationMap(locale);

        load(TRANSLATIONS.resolve(language).resolve("strings.json"))
                .forEach((key, message) -> assertEquals(message.replace("'", "''"), loaded.get(key), key));
    }

}
