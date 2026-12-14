package ru.itmo.is.rest;

import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.persistence.PersistenceException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import ru.itmo.is.auth.Account;
import ru.itmo.is.auth.AuthFilter;
import ru.itmo.is.dto.ImportOperationDto;
import ru.itmo.is.exception.ConflictException;
import ru.itmo.is.exception.FieldException;
import ru.itmo.is.importfile.ImportFileReader;
import ru.itmo.is.importfile.ImportFileStorage;
import ru.itmo.is.service.ImportHistoryService;
import ru.itmo.is.persistence.LogL2Cache;
import ru.itmo.is.service.ImportService;

import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;
import software.amazon.awssdk.core.exception.SdkException;

@LogL2Cache
@Path("/imports")
@Produces(MediaType.APPLICATION_JSON)
@RequestScoped
public class ImportHistoryResource {

    private static final Logger LOG = Logger.getLogger(ImportHistoryResource.class.getName());

    @Inject
    ImportHistoryService service;

    @Inject
    ImportService importer;

    @Inject
    ImportFileStorage files;

    @GET
    public List<ImportOperationDto> list(@Context HttpServletRequest request) {
        return service.list(AuthFilter.account(request));
    }

    @GET
    @Path("/{id}/file")
    @Produces(MediaType.APPLICATION_OCTET_STREAM)
    public Response download(@PathParam("id") long id, @Context HttpServletRequest request) {
        String key = service.findDownloadKey(AuthFilter.account(request), id)
                .orElseThrow(NotFoundException::new);
        try {
            byte[] contents = files.get(key).orElseThrow(NotFoundException::new);
            return Response.ok(contents)
                    .header("Content-Disposition", "attachment; filename=\"import-" + id + ".ser\"")
                    .header("X-Content-Type-Options", "nosniff")
                    .build();
        } catch (SdkException failure) {
            LOG.log(Level.WARNING, "Не удалось получить файл импорта " + id, failure);
            return Response.status(Response.Status.SERVICE_UNAVAILABLE)
                    .type(MediaType.APPLICATION_JSON)
                    .entity(Map.of("message", "Хранилище файлов временно недоступно"))
                    .build();
        }
    }

    @POST
    @Consumes(MediaType.APPLICATION_OCTET_STREAM)
    public Response upload(InputStream file, @Context HttpServletRequest request,
                           @HeaderParam("X-Lab-Import-Fault") String fault) {
        Account account = AuthFilter.account(request);
        if (account == null) {
            throw new WebApplicationException(401);
        }
        ImportFileReader.Upload upload;
        try {
            upload = ImportFileReader.read(file);
        } catch (FieldException invalidFile) {
            try {
                service.recordFailure(account);
            } catch (RuntimeException failure) {
                LOG.log(Level.WARNING, "Не удалось записать ошибку чтения файла импорта", failure);
            }
            throw invalidFile;
        }

        boolean failAfterUpload = account.role() == Account.Role.ADMIN && "after-upload".equals(fault)
                && Boolean.parseBoolean(System.getenv("LAB3_IMPORT_DEMO"));
        try {
            ImportOperationDto result = importer.save(account, upload, failAfterUpload);
            return Response.status(Response.Status.CREATED).entity(result).build();
        } catch (FieldException | ConflictException failure) {
            throw failure;
        } catch (SdkException | PersistenceException failure) {
            LOG.log(Level.WARNING, "Хранилище недоступно во время импорта", failure);
            return Response.status(Response.Status.SERVICE_UNAVAILABLE)
                    .entity(Map.of("message", "Хранилище файлов или база данных временно недоступны"))
                    .build();
        } catch (RuntimeException failure) {
            LOG.log(Level.SEVERE, "Не удалось выполнить импорт", failure);
            return Response.serverError().entity(Map.of("message", "Не удалось выполнить импорт")).build();
        }
    }
}
