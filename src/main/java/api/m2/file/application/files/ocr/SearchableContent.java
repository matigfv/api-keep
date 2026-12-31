package api.m2.file.application.files.ocr;

import org.apache.commons.lang3.StringUtils;
public final class SearchableContent {

    private static final int MAX_CHARS = 5_000_000;

    private SearchableContent() {
    }

    public static String fit(String text) {
        if (text.length() <= MAX_CHARS) {
            return text;
        }
        int end = Character.isHighSurrogate(text.charAt(MAX_CHARS - 1)) ? MAX_CHARS - 1 : MAX_CHARS;
        return StringUtils.substring(text, 0, end);
    }
}
