package de.dread.auth;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

public class RegistrationCodeProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of("dread.registration-open", "true", "dread.registration-code", "let-me-in");
    }
}
