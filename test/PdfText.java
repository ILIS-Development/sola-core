import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;

/** Prints the text of a PDF given on standard input, with a form feed after each page. Used by letters.py, with the library that is in the application. */
public class PdfText {
    public static void main(String[] args) throws Exception {
        PdfReader pdf = new PdfReader(System.in.readAllBytes());
        StringBuilder all = new StringBuilder();
        for (int page = 1; page <= pdf.getNumberOfPages(); page++) {
            all.append(new PdfTextExtractor(pdf).getTextFromPage(page)).append('\f');
        }
        System.out.write(all.toString().getBytes("UTF-8"));
        System.out.flush();
    }
}
