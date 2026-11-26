package com.corebank.web;

/** Usuario de la consola. Credenciales de demostracion fijas (ver Api). */
public class User {
    public static final String ADMIN = "ADMIN";
    public static final String TELLER = "TELLER";

    private final String name;
    private final String pin;
    private final String role;
    private final String displayName;

    public User(String name, String pin, String role, String displayName) {
        this.name = name;
        this.pin = pin;
        this.role = role;
        this.displayName = displayName;
    }

    public String getName() {
        return name;
    }

    public String getRole() {
        return role;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean isAdmin() {
        return ADMIN.equals(role);
    }

    boolean checkPin(String candidate) {
        return pin.equals(candidate);
    }
}
