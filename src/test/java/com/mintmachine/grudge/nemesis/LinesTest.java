package com.mintmachine.grudge.nemesis;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Every message the code asks for is in the language file. */
class LinesTest {
    @Test
    void everyLineIsThere() throws Exception {
        JsonObject lang;
        try (Reader reader = new InputStreamReader(
                LinesTest.class.getResourceAsStream("/assets/grudge/lang/en_us.json"), StandardCharsets.UTF_8)) {
            lang = JsonParser.parseReader(reader).getAsJsonObject();
        }
        String talk = new String(Files.readAllBytes(Path
                .of("src/main/java/com/mintmachine/grudge/nemesis/Talk.java")), StandardCharsets.UTF_8);
        Matcher topics = Pattern.compile("([A-Z_]+)\\((\\d)\\)").matcher(talk);
        int found = 0;
        while (topics.find()) {
            for (int line = 0; line < Integer.parseInt(topics.group(2)); line++) {
                String key = "grudge.say." + topics.group(1).toLowerCase(Locale.ROOT) + "." + line;
                assertTrue(lang.has(key), key);
                found++;
            }
        }
        assertTrue(found >= 80, found + " lines");
        for (String style : new String[] {"melee", "ranged", "magic", "explosives", "pets"}) {
            for (String key : new String[] {"nemesis.title.", "page.knows.", "page.style."}) {
                assertTrue(lang.has("grudge." + key + style), key + style);
            }
        }
    }
}
