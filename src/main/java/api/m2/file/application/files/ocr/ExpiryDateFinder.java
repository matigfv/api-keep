package api.m2.file.application.files.ocr;

import org.apache.commons.lang3.StringUtils;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class ExpiryDateFinder {

    private static final int WINDOW = 160;
    private static final int CENTURY = 2000;
    private static final int TWO_DIGITS = 2;
    private static final int YEAR_GROUP = 3;
    private static final Pattern KEYWORD =
            Pattern.compile("\\bvenc|vto\\b|expir|v[aá]lid[oa] hasta|valid until", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern NUMERIC = Pattern.compile("\\b(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4}|\\d{2})\\b");
    private static final Pattern ISO = Pattern.compile("\\b\\d{4}-\\d{2}-\\d{2}\\b");
    private static final Pattern WRITTEN = Pattern.compile(
            "\\b(\\d{1,2})[\\s-]*(?:de\\s+)?(ene|feb|mar|abr|may|jun|jul|ago|sep|set|oct|nov|dic|jan|apr|aug|dec)[a-z]*\\.?"
                    + "(?:\\s*/\\s*[a-z]{3,})?[\\s-]*(?:de[l]?\\s+)?(\\d{4})\\b", Pattern.CASE_INSENSITIVE);
    private static final List<String> MONTHS =
            List.of("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec");

    private ExpiryDateFinder() {
    }

    public static Optional<LocalDate> find(String text) {
        if (text == null) {
            return Optional.empty();
        }
        return KEYWORD.matcher(text).results()
                .map(keyword -> StringUtils.substring(text, keyword.start(), keyword.start() + WINDOW))
                .flatMap(ExpiryDateFinder::datesIn)
                .max(Comparator.naturalOrder());
    }

    private static Stream<LocalDate> datesIn(String window) {
        return Stream.of(
                NUMERIC.matcher(window).results()
                        .flatMap(match -> date(match, Integer.parseInt(match.group(2)))),
                WRITTEN.matcher(window).results()
                        .flatMap(match -> date(match, monthOf(match.group(2)))),
                ISO.matcher(window).results().flatMap(ExpiryDateFinder::isoDate))
                .flatMap(dates -> dates);
    }

    private static Stream<LocalDate> isoDate(MatchResult match) {
        try {
            return Stream.of(LocalDate.parse(match.group()));
        } catch (DateTimeException e) {
            return Stream.empty();
        }
    }

    private static Stream<LocalDate> date(MatchResult match, int month) {
        int year = Integer.parseInt(match.group(YEAR_GROUP));
        try {
            return Stream.of(LocalDate.of(match.group(YEAR_GROUP).length() == TWO_DIGITS ? CENTURY + year : year,
                    month, Integer.parseInt(match.group(1))));
        } catch (DateTimeException e) {
            return Stream.empty();
        }
    }

    private static int monthOf(String name) {
        String month = StringUtils.toRootLowerCase(name)
                .replace("ene", "jan").replace("abr", "apr").replace("ago", "aug")
                .replace("set", "sep").replace("dic", "dec");
        return MONTHS.indexOf(month) + 1;
    }
}
