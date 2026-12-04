package com.devforge.common.text;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TextSanitizerTest {

    @Test
    void singleLineCollapsesWhitespaceAndStripsControlCharacters() {
        assertThat(TextSanitizer.singleLine("  Ada \u0000\u0007 \n\t Lovelace  ", 80)).isEqualTo("Ada Lovelace");
    }

    @Test
    void multiLineKeepsNewlinesAndUnifiesLineEndings() {
        assertThat(TextSanitizer.multiLine(" line1\r\nline2\rline3\u0001 ", 100)).isEqualTo("line1\nline2\nline3");
    }

    @Test
    void truncatesWithoutSplittingSurrogatePairs() {
        String emoji = "😀"; // one code point, two chars
        assertThat(TextSanitizer.singleLine("ab" + emoji, 3)).isEqualTo("ab");
        assertThat(TextSanitizer.singleLine("abcdef", 4)).isEqualTo("abcd");
    }

    @Test
    void nullStaysNull() {
        assertThat(TextSanitizer.singleLine(null, 10)).isNull();
        assertThat(TextSanitizer.multiLine(null, 10)).isNull();
    }
}
