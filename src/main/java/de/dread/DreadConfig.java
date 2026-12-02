package de.dread;

import java.nio.file.Path;
import java.time.Duration;
import java.time.ZoneId;
import java.util.Optional;

import io.smallrye.config.ConfigMapping;

@ConfigMapping(prefix = "dread")
public interface DreadConfig {

    Path storagePath();

    boolean registrationOpen();

    Optional<String> registrationCode();

    Duration tokenTtl();

    String version();

    ZoneId timezone();
}
