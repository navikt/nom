package no.nav.nom.apps.testdata.common;

import com.google.cloud.ReadChannel;
import com.google.cloud.storage.BlobId;
import com.google.cloud.storage.Storage;
import com.google.cloud.storage.StorageException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class GcpBucketFileReaderTest {

    private static final String BUCKET = "synthetic-import-bucket";

    @Test
    void lazilyReadsConfiguredBlobBytesAndClosesChannel() throws IOException {
        Storage storage = mock(Storage.class);
        ReadChannel channel = mock(ReadChannel.class);
        AtomicBoolean storageRequested = new AtomicBoolean();
        GcpBucketFileReader reader = reader(() -> {
            storageRequested.set(true);
            return storage;
        });
        String filename = "imports/synthetic.json";
        byte[] expected = "synthetic content".getBytes(StandardCharsets.UTF_8);
        AtomicBoolean consumed = new AtomicBoolean();
        given(storage.reader(BlobId.of(BUCKET, filename))).willReturn(channel);
        given(channel.read(any(ByteBuffer.class))).willAnswer(invocation -> {
            ByteBuffer destination = invocation.getArgument(0);
            if (!consumed.compareAndSet(false, true)) {
                return -1;
            }
            destination.put(expected);
            return expected.length;
        });

        assertThat(storageRequested).isFalse();
        assertThat(reader.les(filename)).containsExactly(expected);
        assertThat(storageRequested).isTrue();
        verify(storage).reader(BlobId.of(BUCKET, filename));
        verify(channel, atLeastOnce()).close();
    }

    @ParameterizedTest
    @MethodSource("invalidFilenames")
    void rejectsInvalidFilenamesBeforeAccessingStorage(String filename) {
        AtomicBoolean storageRequested = new AtomicBoolean();
        GcpBucketFileReader reader = reader(() -> {
            storageRequested.set(true);
            return mock(Storage.class);
        });

        assertFailure(reader, filename, HttpStatus.BAD_REQUEST, "Ugyldig filnavn");

        assertThat(storageRequested).isFalse();
    }

    static Stream<String> invalidFilenames() {
        return Stream.of(null, "", "  ", "https://example.test/import.json", "../import.json",
            "folder/../import.json", "folder//import.json", "/import.json", "folder/", "import%2ejson",
            "folder\\import.json", "folder/import.json\n", "not-json.csv");
    }

    @Test
    void mapsMissingBlobToNotFoundWithoutCause() {
        Storage storage = mock(Storage.class);
        given(storage.reader(BlobId.of(BUCKET, "missing.json")))
            .willThrow(new StorageException(404, "synthetic-storage-secret"));

        assertFailure(reader(() -> storage), "missing.json", HttpStatus.NOT_FOUND, "Importfilen finnes ikke");
    }

    @Test
    void mapsOtherStorageFailureToUnavailableWithoutCause() {
        Storage storage = mock(Storage.class);
        given(storage.reader(BlobId.of(BUCKET, "failure.json")))
            .willThrow(new StorageException(500, "synthetic-storage-secret"));

        assertFailure(reader(() -> storage), "failure.json", HttpStatus.SERVICE_UNAVAILABLE,
            "Kunne ikke lese importfilen");
    }

    @Test
    void mapsReadFailureToUnavailableAndClosesChannel() throws IOException {
        Storage storage = mock(Storage.class);
        ReadChannel channel = mock(ReadChannel.class);
        given(storage.reader(BlobId.of(BUCKET, "io-failure.json"))).willReturn(channel);
        given(channel.read(any(ByteBuffer.class))).willThrow(new IOException("synthetic-io-secret"));

        assertFailure(reader(() -> storage), "io-failure.json", HttpStatus.SERVICE_UNAVAILABLE,
            "Kunne ikke lese importfilen");

        verify(channel, atLeastOnce()).close();
    }

    @Test
    void mapsRuntimeFailureToUnavailableWithoutCause() {
        GcpBucketFileReader reader = reader(() -> {
            throw new IllegalStateException("synthetic-runtime-secret");
        });

        assertFailure(reader, "runtime-failure.json", HttpStatus.SERVICE_UNAVAILABLE,
            "Kunne ikke lese importfilen");
    }

    @Test
    void mapsChannelCloseFailureToUnavailableWithoutCause() throws IOException {
        Storage storage = mock(Storage.class);
        ReadChannel channel = mock(ReadChannel.class);
        given(storage.reader(BlobId.of(BUCKET, "close-failure.json"))).willReturn(channel);
        given(channel.read(any(ByteBuffer.class))).willReturn(-1);
        org.mockito.Mockito.doThrow(new IOException("synthetic-close-secret")).when(channel).close();

        assertFailure(reader(() -> storage), "close-failure.json", HttpStatus.SERVICE_UNAVAILABLE,
            "Kunne ikke lese importfilen");
    }

    private static GcpBucketFileReader reader(Supplier<Storage> storageSupplier) {
        return new GcpBucketFileReader(BUCKET, storageSupplier);
    }

    private static void assertFailure(
        GcpBucketFileReader reader,
        String filename,
        HttpStatus status,
        String reason
    ) {
        assertThatThrownBy(() -> reader.les(filename))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(throwable -> {
                ResponseStatusException exception = (ResponseStatusException) throwable;
                assertThat(exception.getStatusCode()).isEqualTo(status);
                assertThat(exception.getReason()).isEqualTo(reason);
                assertThat(exception.getCause()).isNull();
                assertThat(exception.getMessage()).doesNotContain("synthetic-");
                if (filename != null && !filename.isBlank()) {
                    assertThat(exception.getMessage()).doesNotContain(filename);
                }
            });
    }
}
