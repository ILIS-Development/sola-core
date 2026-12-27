package org.sola.web;

import jakarta.ejb.EJB;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.sola.common.RolesConstants;
import org.sola.services.digitalarchive.businesslogic.FileKind;
import org.sola.services.digitalarchive.repository.entities.Document;
import org.sola.services.ejb.application.businesslogic.ApplicationEJBLocal;

/** Opens the file of a document on a job: document?job=...&source=... The server code decides whether the user may see it. */
@WebServlet("/document")
public class DocumentServlet extends HttpServlet {

    @EJB
    private ApplicationEJBLocal applications;

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        if (!request.isUserInRole(RolesConstants.APPLICATION_VIEW_APPS)) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN);
            return;
        }
        Document document = applications.getDocumentFile(request.getParameter("job"), request.getParameter("source"));
        if (document == null || document.getBody() == null) {
            // The same answer whether there is no file or the user is not cleared to see it
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }
        // The type comes from the contents, not from what was stored. Older or unknown files, and TIFs, which browsers cannot show, are downloaded.
        FileKind kind = FileKind.of(document.getBody());
        boolean show = kind != null && kind != FileKind.TIF;
        response.setContentType(kind == null ? "application/octet-stream" : kind.getMimeType());
        response.setHeader("Content-Disposition", (show ? "inline" : "attachment") + "; filename=\"document-"
                + document.getNr().replaceAll("[^0-9A-Za-z-]", "") + "." + (kind == null ? "bin" : kind.getExtension()) + "\"");
        response.setContentLength(document.getBody().length);
        response.getOutputStream().write(document.getBody());
    }
}
