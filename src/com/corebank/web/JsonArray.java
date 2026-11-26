package com.corebank.web;

/** Constructor de arreglos JSON. */
public class JsonArray {
    private final StringBuffer sb = new StringBuffer("[");
    private boolean first = true;

    /** Agrega JSON ya construido (objeto, arreglo o valor). */
    public JsonArray addRaw(String rawJson) {
        if (!first) {
            sb.append(',');
        }
        first = false;
        sb.append(rawJson);
        return this;
    }

    public JsonArray add(JsonObject o) {
        return addRaw(o.toString());
    }

    public String toString() {
        return sb.toString() + "]";
    }
}
