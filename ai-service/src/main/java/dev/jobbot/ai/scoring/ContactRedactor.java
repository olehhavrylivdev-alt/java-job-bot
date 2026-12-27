package dev.jobbot.ai.scoring;

import java.util.regex.Pattern;

/**
 * Takes email addresses and phone numbers out of a text before it goes to Claude. It knows written-out contacts
 * only: names, messenger handles and "jane at example dot com" pass through.
 */
class ContactRedactor {

    // The bound matters: Java matches an unbounded group by recursion, and a long address overflows the stack.
    private static final Pattern EMAIL = Pattern.compile(
            "[\\p{L}\\p{N}._%+-]+@[\\p{L}\\p{N}-]+(?:\\.[\\p{L}\\p{N}-]+){0,10}"
                    + "\\.\\p{L}{2,}");

    // Spaces of any kind, dashes of any kind, brackets and dots, as people write numbers.
    private static final String GAP = "[\\p{Zs}\\p{Pd}().]{0,3}";

    // "UTC+2 (10.00-19.00)" is a time offset with working hours: one or two digits after the plus and
    // then a time range written with dots.
    private static final String NOT_A_TIME_OFFSET =
            "(?!\\d{1,2}[\\p{Zs}(]{1,2}\\d{1,2}\\.\\d\\d\\p{Zs}?\\p{Pd})";

    // With a plus: any country. Without it: Ukrainian numbers only, 380... or 0XX. Shorter rules would
    // also take salaries, dates and ids. An operator code starts with 3 to 9, so "380 000" is money.
    private static final Pattern PHONE = Pattern.compile(
            "\\+" + NOT_A_TIME_OFFSET + "(?:" + GAP + "\\d){9,15}(?!\\d)"
                    + "|(?<![\\d\\p{L}])380(?=" + GAP + "[3-9])(?:" + GAP + "\\d){9}(?!\\d)"
                    + "|(?<![\\d\\p{L}])\\(?0[3-9]\\d\\)?(?:" + GAP + "\\d){7}(?!\\d)");

    String redact(String text) {
        return PHONE.matcher(EMAIL.matcher(text).replaceAll("[email]")).replaceAll("[phone]");
    }
}
