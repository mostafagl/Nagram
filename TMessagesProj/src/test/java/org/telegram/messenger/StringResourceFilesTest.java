package org.telegram.messenger;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * LocaleController finds a string only in Telegram's strings.xml and the strings_na / strings_neko / strings_nekox
 * namespaces (built into localization assets). A string in any other resource file compiles, but shows as
 * "LOC_ERR:null" in the app, as the photo archive's buttons did.
 */
public class StringResourceFilesTest {

    private static final Set<String> READ_BY_THE_APP = new HashSet<>(Arrays.asList(
            "strings.xml", "strings_na.xml", "strings_neko.xml", "strings_nekox.xml"));

    private static File resources() {
        for (String path : new String[]{"src/main/res", "TMessagesProj/src/main/res"}) {
            File dir = new File(path);
            if (dir.isDirectory()) {
                return dir;
            }
        }
        throw new AssertionError("resources not found from " + new File(".").getAbsolutePath());
    }

    @Test
    public void everyStringIsInAFileTheAppReads() throws Exception {
        List<String> misplaced = new ArrayList<>();
        File[] dirs = resources().listFiles((dir, name) -> name.equals("values") || name.startsWith("values-"));
        assertTrue(dirs != null && dirs.length > 0);
        for (File dir : dirs) {
            File[] files = dir.listFiles((d, name) -> name.endsWith(".xml"));
            if (files == null) continue;
            for (File file : files) {
                if (READ_BY_THE_APP.contains(file.getName())) continue;
                String xml = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
                if (xml.contains("<string ") || xml.contains("<plurals ")) {
                    misplaced.add(dir.getName() + "/" + file.getName());
                }
            }
        }
        assertTrue("strings the app cannot find (move them to strings_na.xml): " + misplaced, misplaced.isEmpty());
    }
}
