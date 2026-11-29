package vch.uhc.misc;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.util.Properties;
import java.util.logging.Level;

import vch.uhc.UHC;

/**
 * Handles localization and message loading from properties files.
 */
public class LanguageManager {

    private Properties messages;
    private String currentLanguage;
    private final File dataFolder;

    public LanguageManager() {
        this.dataFolder = UHC.getPlugin().getDataFolder();
        this.currentLanguage = "en";
        initializeLanguage(currentLanguage);
    }

    private void initializeLanguage(String languageCode) {
        messages = new Properties();
        this.currentLanguage = languageCode;

        loadLanguage(languageCode);
    }

    /**
     * Loads a specific language file from either the data folder or internal
     * resources.
     *
     * @param languageCode The locale code (e.g. 'en', 'es').
     */
    public void loadLanguage(String languageCode) {
        Properties loaded = new Properties();

        // 1. Bundled English: fallback for any key missing in other files
        loadResource("en", loaded);

        // 2. Bundled file for the requested language
        boolean found = loadResource(languageCode, loaded);

        // 3. Customized file in the plugin folder overrides bundled texts.
        //    Keys missing in an old customized file keep the bundled value.
        File langFile = new File(dataFolder, "lang/messages_" + languageCode + ".properties");
        if (langFile.exists()) {
            try (FileInputStream fis = new FileInputStream(langFile); InputStreamReader reader = new InputStreamReader(fis, StandardCharsets.UTF_8)) {
                loaded.load(reader);
                found = true;
                UHC.getPlugin().getLogger().info(() -> "Loaded language file: " + langFile.getName());
            } catch (IOException e) {
                UHC.getPlugin().getLogger().log(Level.WARNING, "Error loading language file from data folder", e);
            }
        }

        if (!found) {
            UHC.getPlugin().getLogger().warning(() -> "Language file not found: messages_" + languageCode + ".properties, using English");
        }

        this.messages = loaded;
        this.currentLanguage = found ? languageCode : "en";
    }

    private boolean loadResource(String languageCode, Properties into) {
        try (InputStream is = UHC.getPlugin().getResource("lang/messages_" + languageCode + ".properties")) {
            if (is == null) {
                return false;
            }
            try (InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
                into.load(reader);
                return true;
            }
        } catch (IOException e) {
            UHC.getPlugin().getLogger().log(Level.SEVERE, "Error loading language from resources", e);
            return false;
        }
    }

    /**
     * Retrieves a translated and formatted message for a specific key.
     *
     * @param key The property key in the language file.
     * @param args Optional arguments for MessageFormat formatting.
     * @return The formatted message string.
     */
    public String getMessage(String key, Object... args) {
        String message = messages.getProperty(key);

        if (message == null) {
            UHC.getPlugin().getLogger().warning(() -> "Missing translation for key: " + key);
            return "§c[Missing: " + key + "]";
        }

        message = message.replace("§", "§");

        if (args.length > 0) {
            try {
                return MessageFormat.format(message, args);
            } catch (IllegalArgumentException e) {
                UHC.getPlugin().getLogger().log(Level.WARNING, "Error formatting message: " + key, e);
                return message;
            }
        }

        return message;
    }

    /**
     * Returns the currently active language code.
     */
    public String getCurrentLanguage() {
        return currentLanguage;
    }

    /**
     * Changes the current language and reloads messages.
     */
    public void setLanguage(String languageCode) {
        loadLanguage(languageCode);
    }

    /**
     * Get available languages by scanning the lang folder
     */
    public String[] getAvailableLanguages() {
        // Bundled languages are always available, plus any custom file
        java.util.Set<String> languages = new java.util.LinkedHashSet<>(java.util.List.of("en", "es"));

        File langFolder = new File(dataFolder, "lang");
        File[] files = langFolder.exists()
                ? langFolder.listFiles((dir, name) -> name.startsWith("messages_") && name.endsWith(".properties"))
                : null;

        if (files != null) {
            for (File file : files) {
                String filename = file.getName();
                languages.add(filename.substring(9, filename.length() - 11));
            }
        }

        return languages.toArray(String[]::new);
    }
}
