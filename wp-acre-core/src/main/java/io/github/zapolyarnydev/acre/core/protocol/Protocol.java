package io.github.zapolyarnydev.acre.core.protocol;

import lombok.experimental.UtilityClass;

@UtilityClass
public class Protocol {
    public static final String VERSION = "v1";
    public static final String ROOT = "/api/" + VERSION;
    public static final String JSON = "application/json";
    public static final int MAX_REQUEST_BYTES = 2 * 1024 * 1024;
    public static final String HOST = "127.0.0.1";
}
