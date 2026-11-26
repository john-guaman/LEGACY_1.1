package com.corebank.web;

/** Constructor de objetos JSON. */
public class JsonObject {
    private final StringBuffer sb = new StringBuffer("{");
    private boolean first = true;

    private JsonObject key(String name) {
        if (!first) {
            sb.append(',');
        }
        first = false;
        sb.append(Json.quote(name)).append(':');
        return this;
    }

    public JsonObject put(String name, String value) {
        key(name).sb.append(Json.quote(value));
        return this;
    }

    public JsonObject put(String name, long value) {
        key(name).sb.append(value);
        return this;
    }

    public JsonObject put(String name, boolean value) {
        key(name).sb.append(value ? "true" : "false");
        return this;
    }

    /** Inserta JSON ya construido (otro objeto o arreglo). */
    public JsonObject putRaw(String name, String rawJson) {
        key(name).sb.append(rawJson);
        return this;
    }

    public String toString() {
        return sb.toString() + "}";
    }
}
