package no.nav.nom.apps.testdata.common;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

public abstract class ImportJsonSupport {
    private static final String INVALID_FILE_REASON = "Importfilen er ugyldig eller inneholder ingen rader";

    private final JsonMapper jsonMapper;
    private final GcpBucketFileReader bucketFileReader;

    protected ImportJsonSupport(JsonMapper jsonMapper, GcpBucketFileReader bucketFileReader) {
        this.jsonMapper = strictMapper(jsonMapper);
        this.bucketFileReader = bucketFileReader;
    }

    protected <T> T read(String filnavn, Class<T> type, Function<T, List<?>> validator) {
        byte[] content = bucketFileReader.les(filnavn);
        T document;
        try {
            document = jsonMapper.readValue(content, type);
        } catch (JacksonException exception) {
            throw invalidFile();
        }
        if (document == null) {
            throw invalidFile();
        }
        List<?> rows = validator.apply(document);
        if (rows == null || rows.isEmpty()) {
            throw invalidFile();
        }
        return document;
    }

    protected static <T, R> MappedRows<R> mapRows(
        List<T> rows, BiFunction<T, LocalDateTime, R> mapper
    ) {
        LocalDateTime importtid = LocalDateTime.now();
        var mapped = new ArrayList<R>();
        long skipped = 0;
        for (T row : rows) {
            R result = mapper.apply(row, importtid);
            if (result == null) {
                skipped++;
            } else {
                mapped.add(result);
            }
        }
        return new MappedRows<>(List.copyOf(mapped), skipped);
    }

    protected static boolean hasValue(String value) {
        return value != null && !value.isBlank();
    }

    protected static ResponseStatusException invalidFile() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, INVALID_FILE_REASON);
    }

    protected record MappedRows<R>(List<R> rows, long skipped) {}

    private static JsonMapper strictMapper(JsonMapper jsonMapper) {
        return jsonMapper.rebuild()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
            .build();
    }
}
