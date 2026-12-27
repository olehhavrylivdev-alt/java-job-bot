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
            "(?!\\d{1,2}[\\p{Zs}\\p{Pd}().]{1,3}\\d{1,2}\\.\\d\\d\\p{Zs}?\\p{Pd})";

    // "+ 10 000-20 000" and "380 500 - 450 000" are money: both ends of the range are round. Phone numbers
    // can have round groups too, so each rule also asks for spacing that a number does not have.
    private static final String ROUND = "\\d{1,3}\\p{Zs}?[05]00";
    private static final String NOT_A_BONUS_RANGE =
            "(?!\\p{Zs}+" + ROUND + "\\p{Zs}?\\p{Pd}\\p{Zs}?" + ROUND + "(?!\\d))"
                    + "(?!\\d{1,3}[05]00\\p{Pd}\\d{1,3}[05]00(?!\\d))"
                    // Written right after the plus, one end of the range must be whole thousands.
                    + "(?!" + ROUND + "\\p{Zs}?\\p{Pd}\\p{Zs}?\\d{1,3}\\p{Zs}?000(?!\\d))"
                    + "(?!\\d{1,3}\\p{Zs}?000\\p{Zs}?\\p{Pd}\\p{Zs}?" + ROUND + "(?!\\d))";
    private static final String NOT_A_SPACED_RANGE =
            "(?!" + ROUND + "\\p{Zs}\\p{Pd}\\p{Zs}" + ROUND + "(?!\\d))";

    // With a plus: any country. Without it: Ukrainian numbers only, 380..., 80... or 0XX. Shorter rules
    // would also take salaries, dates and ids. An operator code starts with 3 to 9, so "380 000" is money.
    private static final Pattern PHONE = Pattern.compile(
            "\\+" + NOT_A_TIME_OFFSET + NOT_A_BONUS_RANGE + "(?:" + GAP + "\\d){9,15}(?!\\d)"
                    + "|(?<![\\d\\p{L}])" + NOT_A_SPACED_RANGE
                    + "380(?=" + GAP + "[3-9])(?:" + GAP + "\\d){9}(?!\\d)"
                    + "|(?<![\\d\\p{L}])\\(?0[3-9]\\d\\)?(?:" + GAP + "\\d){7}(?!\\d)"
                    // The operator code alone in brackets: 0(67) 123-45-67.
                    + "|(?<![\\d\\p{L}])0\\p{Zs}?\\([3-9]\\d\\)(?:" + GAP + "\\d){7}(?!\\d)"
                    // The old long-distance prefix, written without separators.
                    + "|(?<![\\d\\p{L}])80[3-9]\\d{8}(?!\\d)");

    String redact(String text) {
        return PHONE.matcher(EMAIL.matcher(text).replaceAll("[email]")).replaceAll("[phone]");
    }
}
