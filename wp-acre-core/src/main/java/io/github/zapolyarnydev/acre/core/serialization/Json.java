package io.github.zapolyarnydev.acre.core.serialization;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.Strictness;
import lombok.experimental.UtilityClass;

@UtilityClass
public class Json {
    private static final Gson GSON =
            new GsonBuilder().setStrictness(Strictness.STRICT).disableHtmlEscaping().create();
    private static final Gson PRETTY = GSON.newBuilder().setPrettyPrinting().create();

    public static String encode(Object value) {
        return GSON.toJson(value);
    }

    public static <T> T decode(String value, Class<T> type) {
        try {
            T result = GSON.fromJson(value, type);
            if (result == null) throw new IllegalArgumentException("Expected a JSON value");
            return result;
        } catch (com.google.gson.JsonParseException e) {
            throw new IllegalArgumentException("Invalid JSON", e);
        }
    }

    public static String pretty(String value) {
        return PRETTY.toJson(decode(value, com.google.gson.JsonElement.class));
    }
}
