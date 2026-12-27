package dev.jobbot.ai.scoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ContactRedactorTest {

    private final ContactRedactor redactor = new ContactRedactor();

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Write to jane.doe+cv@example.com today    | Write to [email] today
            Пишіть: hr@example.com.ua.                | Пишіть: [email].
            <mailto:Jane_Doe@mail.example.org>        | <mailto:[email]>
            UTC +380501234567                         | UTC [phone]
            Meet +48 601 234 567                      | Meet [phone]
            CET +48 601 234 567                       | CET [phone]
            """)
    void aContactInsideATextIsReplaced(String text, String redacted) {
        assertThat(redactor.redact(text)).isEqualTo(redacted);
    }

    // Vacancy text is written by strangers: no input may break the pattern matching.
    @Test
    void aVeryLongDottedAddressDoesNotOverflowTheStack() {
        String text = "x@" + "a.".repeat(10_000) + "com";

        assertThatCode(() -> redactor.redact(text)).doesNotThrowAnyException();
    }

    // Numbers below are made up.
    @ParameterizedTest
    @ValueSource(strings = {
            "+380501234567",
            "+38 (050) 123-45-67",
            "+38 050 123 45 67",
            "+38\u00a0050\u00a0123\u00a045\u00a067",
            "380501234567",
            "80501234567",
            "0(67) 123-45-67",
            "0 (50) 123 45 67",
            "+48 500-600 500",
            "380 500-600 500",
            "+ 48 601-234-567",
            "0501234567",
            "050 123 45 67",
            "(050) 123-45-67",
            "050-123-45-67",
            "050.123.45.67",
            "050–123–45–67",
            "+48 601 234 567",
            "+1 (202) 555-0147"
    })
    void aPhoneNumberIsReplaced(String phone) {
        assertThat(redactor.redact("Call " + phone + ", please")).isEqualTo("Call [phone], please");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Salary $3000-4000",
            "50 000 - 100 000 UAH",
            "100 000 – 120 000 грн",
            "From 2020 to 2026",
            "01.03.2026 - 30.09.2026",
            "Java 17/21, Spring Boot 4.2.1, Kafka 4.4.0",
            "5+ years, 10 000 000 users",
            "Vacancy id 1234567890",
            "UTC+2 (10.00-19.00)",
            "gmt +3 10.00 - 19.00",
            "380 000 - 420 000",
            "380 500 - 450 000",
            "40 000 грн +10 000-20 000 премія",
            "+5 000-10 000 грн",
            "+12 500-15 000 грн",
            "+12 000 - 15 500 грн",
            "+10000 - 20000 UAH",
            "UTC+2 - 10.00-19.00",
            "40 000 грн + 10 000–20 000 премія",
            "+10000-20000 UAH",
            "(UTC+2) 10.00-19.00",
            "UTC+2. 10.00-19.00",
            "Spring @Transactional and user@localhost"
    })
    void salariesYearsAndVersionsStay(String text) {
        assertThat(redactor.redact(text)).isEqualTo(text);
    }
}
