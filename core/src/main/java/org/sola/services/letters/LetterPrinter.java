package org.sola.services.letters;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.data.JRMapCollectionDataSource;

/** Makes one PDF of letters with JasperReports. The design is part of the application: it holds code, so one must never come from a user. */
public final class LetterPrinter {

    private static final String FOLDER = "/org/sola/letters/";

    /** Prepared when first needed, and kept. */
    private static final class Design {

        private static final JasperReport LETTER = load();

        private static JasperReport load() {
            try (InputStream in = LetterPrinter.class.getResourceAsStream(FOLDER + "letter.jrxml")) {
                return JasperCompileManager.compileReport(in);
            } catch (IOException | JRException ex) {
                throw new IllegalStateException("The design of the letters cannot be used", ex);
            }
        }
    }

    private LetterPrinter() {
    }

    /** Each letter starts on a new page. Without a logo of its own, the office gets the SOLA logo. */
    public static byte[] print(List<Letter> letters, String office, String address, String phone, String email, byte[] logo, String job, String day) {
        Map<String, Object> shared = new HashMap<>();
        shared.put("OFFICE", office);
        shared.put("OFFICE_DETAILS", Stream.of(address, phone == null ? null : "Phone: " + phone, email == null ? null : "Email: " + email).filter(Objects::nonNull).collect(Collectors.joining("\n")));
        shared.put("DAY", day);
        shared.put("JOB", job);
        List<Map<String, ?>> records = IntStream.range(0, letters.size()).<Map<String, ?>>mapToObj(i -> {
            Letter letter = letters.get(i);
            Map<String, Object> record = new HashMap<>();
            record.put("number", i);
            record.put("person", letter.person());
            record.put("address", letter.address());
            record.put("heading", letter.heading());
            record.put("text", letter.text());
            return record;
        }).toList();
        try {
            shared.put("LOGO", picture(logo));
            return JasperExportManager.exportReportToPdf(JasperFillManager.fillReport(Design.LETTER, shared, new JRMapCollectionDataSource(records)));
        } catch (IOException | JRException ex) {
            throw new IllegalStateException("The letters could not be made", ex);
        }
    }

    private static BufferedImage picture(byte[] logo) throws IOException {
        try (InputStream in = logo == null ? LetterPrinter.class.getResourceAsStream(FOLDER + "sola-logo.png") : new ByteArrayInputStream(logo)) {
            return ImageIO.read(in);
        }
    }
}
