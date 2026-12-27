package org.sola.services.digitalarchive.businesslogic;

/**
 * The kinds of file that can be attached: those SOLA's desktop applications accepted from the scan folder. A file is recognised by how its contents begin,
 * because its name can say anything.
 */
public enum FileKind {
    PDF("pdf", "application/pdf", "%PDF-"),
    PNG("png", "image/png", "\u0089PNG\r\n\u001a\n"),
    JPG("jpg", "image/jpeg", "\u00ff\u00d8\u00ff"),
    TIF("tif", "image/tiff", "II*\0", "MM\0*");

    private final String extension;
    private final String mimeType;
    private final String[] beginnings;

    FileKind(String extension, String mimeType, String... beginnings) {
        this.extension = extension;
        this.mimeType = mimeType;
        this.beginnings = beginnings;
    }

    /** The kind of file, or null if it is not one that can be attached. */
    public static FileKind of(byte[] contents) {
        for (FileKind kind : values()) {
            for (String beginning : kind.beginnings) {
                if (startsWith(contents, beginning)) {
                    return kind;
                }
            }
        }
        return null;
    }

    private static boolean startsWith(byte[] contents, String beginning) {
        if (contents == null || contents.length < beginning.length()) {
            return false;
        }
        for (int i = 0; i < beginning.length(); i++) {
            if ((contents[i] & 0xff) != beginning.charAt(i)) {
                return false;
            }
        }
        return true;
    }

    public String getExtension() {
        return extension;
    }

    public String getMimeType() {
        return mimeType;
    }
}
