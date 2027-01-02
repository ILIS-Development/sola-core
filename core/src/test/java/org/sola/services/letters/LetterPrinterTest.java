package org.sola.services.letters;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;

class LetterPrinterTest {

    private static PdfReader print(Letter... letters) throws Exception {
        return new PdfReader(LetterPrinter.print(List.of(letters), "Trial Land Office", "PO Box 1\nHoniara", "12345", "lands@example.org", null, "JOB7", "2 January 2027"));
    }

    private static String text(PdfReader pdf, int page) throws Exception {
        return new PdfTextExtractor(pdf).getTextFromPage(page).replaceAll("\\s+", " ");
    }

    @Test
    void eachLetterHasItsOwnPageWithTheLetterhead() throws Exception {
        PdfReader pdf = print(new Letter("Tūī ’Are’are", "1 Test Street\nAuki", "About <b>A 1</b>", "Dear Tūī $F{person} & co"), new Letter("Second Person", null, "About A 2", "Dear Second"));
        assertEquals(2, pdf.getNumberOfPages());
        String first = text(pdf, 1);
        for (String part : List.of("Trial Land Office", "PO Box 1", "Phone: 12345", "Email: lands@example.org", "2 January 2027", "Tūī ’Are’are", "1 Test Street", "Auki", "About <b>A 1</b>", "$F{person} & co", "Job JOB7", "Page 1")) {
            assertTrue(first.contains(part), part + " in " + first);
        }
        String second = text(pdf, 2);
        assertTrue(second.contains("Second Person") && second.contains("Page 1") && second.contains("Trial Land Office"), second);
        assertFalse(second.contains("Auki") || second.contains("null"), second);
    }

    @Test
    void aLongLetterGoesOnAndTheNextStartsAtPageOne() throws Exception {
        String lines = IntStream.rangeClosed(1, 120).mapToObj(i -> "Line " + i + " end").collect(Collectors.joining("\n"));
        PdfReader pdf = print(new Letter("One", "A", "H", lines), new Letter("Two", "B", "H", "Short"));
        int pages = pdf.getNumberOfPages();
        assertTrue(pages > 2, "pages " + pages);
        StringBuilder all = new StringBuilder();
        for (int page = 1; page < pages; page++) {
            all.append(text(pdf, page));
        }
        for (int i = 1; i <= 120; i++) {
            assertTrue(all.toString().contains("Line " + i + " end"), "line " + i);
        }
        assertTrue(text(pdf, 2).contains("Page 2"));
        assertTrue(text(pdf, pages).contains("Two") && text(pdf, pages).contains("Page 1"));
    }

    @Test
    void aHeadingWithManyPropertiesIsNotCutOff() throws Exception {
        String properties = IntStream.rangeClosed(1, 300).mapToObj(i -> "NA23C " + i + "x").collect(Collectors.joining(", "));
        PdfReader pdf = print(new Letter("One", "A", "Notice about " + properties, "The text at the end"));
        StringBuilder all = new StringBuilder();
        for (int page = 1; page <= pdf.getNumberOfPages(); page++) {
            all.append(text(pdf, page)).append(' ');
        }
        for (int i = 1; i <= 300; i++) {
            assertTrue(all.toString().contains(" " + i + "x"), "property " + i);
        }
        assertTrue(all.toString().contains("The text at the end"));
    }
}
