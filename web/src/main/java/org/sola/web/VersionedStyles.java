package org.sola.web;

import jakarta.faces.application.Resource;
import jakarta.faces.application.ResourceHandler;
import jakarta.faces.application.ResourceHandlerWrapper;
import jakarta.faces.application.ResourceWrapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.zip.CRC32;

/**
 * Browsers keep our style sheet for a week. This puts a number made from its contents in its address, so that a changed one is fetched at once.
 * PrimeFaces does the same for its own files, with its version number.
 */
public class VersionedStyles extends ResourceHandlerWrapper {

    private static final String LIBRARY = "sola";
    private final Map<String, String> versions = new ConcurrentHashMap<>();

    public VersionedStyles(ResourceHandler wrapped) {
        super(wrapped);
    }

    @Override
    public Resource createResource(String name, String library) {
        Resource resource = super.createResource(name, library);
        return resource == null || !LIBRARY.equals(library) ? resource : new ResourceWrapper(resource) {
            @Override
            public String getRequestPath() {
                String path = super.getRequestPath();
                return path + (path.contains("?") ? "&" : "?") + "v=" + versions.computeIfAbsent(name, key -> version(getWrapped()));
            }
        };
    }

    private static String version(Resource resource) {
        try (InputStream in = resource.getInputStream()) {
            CRC32 sum = new CRC32();
            sum.update(in.readAllBytes());
            return Long.toHexString(sum.getValue());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
