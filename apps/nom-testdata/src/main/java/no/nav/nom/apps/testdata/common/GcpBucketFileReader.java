package no.nav.nom.apps.testdata.common;

import com.google.cloud.ReadChannel;
import com.google.cloud.storage.BlobId;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageException;
import com.google.cloud.storage.StorageOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.channels.Channels;
import java.util.Locale;
import java.util.function.Supplier;

@Component
public class GcpBucketFileReader {

    private final String bucketName;
    private final Supplier<Storage> storageSupplier;

    @Autowired
    public GcpBucketFileReader(
        @Value("${app.gcp-import-bucket}") String bucketName,
        @Value("${nais.cluster.name:local}") String projectId
    ) {
        this(bucketName, () -> StorageOptions.newBuilder()
            .setProjectId(projectId)
            .build()
            .getService());
    }

    GcpBucketFileReader(String bucketName, Supplier<Storage> storageSupplier) {
        this.bucketName = bucketName;
        this.storageSupplier = storageSupplier;
    }

    public byte[] les(String filnavn) {
        validerFilnavn(filnavn);
        try (ReadChannel channel = storageSupplier.get().reader(BlobId.of(bucketName, filnavn));
             var input = Channels.newInputStream(channel)) {
            return input.readAllBytes();
        } catch (StorageException exception) {
            if (exception.getCode() == 404) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Importfilen finnes ikke");
            }
            throw unavailable();
        } catch (IOException | RuntimeException exception) {
            throw unavailable();
        }
    }

    private static void validerFilnavn(String filnavn) {
        if (filnavn == null || filnavn.isBlank() || !filnavn.toLowerCase(Locale.ROOT).endsWith(".json")
            || filnavn.contains(":") || filnavn.contains("\\") || filnavn.contains("%")
            || filnavn.codePoints().anyMatch(Character::isISOControl)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ugyldig filnavn");
        }
        for (String segment : filnavn.split("/", -1)) {
            if (segment.isBlank() || segment.equals(".") || segment.equals("..")) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ugyldig filnavn");
            }
        }
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Kunne ikke lese importfilen");
    }
}
