package de.dread.auth;

import java.util.Map;

import io.quarkus.test.junit.QuarkusTestProfile;

public class ClosedRegistrationProfile implements QuarkusTestProfile {

    @Override
    public Map<String, String> getConfigOverrides() {
        return Map.of("dread.registration-open", "false");
    }
}
