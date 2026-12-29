package br.com.apiutilidades.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class DotEnvConfigTest {
    @Test
    void importsDotEnvAndLetsHigherPriorityPropertiesOverrideIt(@TempDir Path directory) throws IOException {
        Path envFile = directory.resolve(".env");
        Files.writeString(envFile, "RIOT_API_KEY=from-file\nOPENWEATHER_API_KEY=weather-from-file\n");

        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withPropertyValues("spring.config.import=optional:" + envFile.toUri() + "[.properties]",
                        "RIOT_API_KEY=from-environment")
                .run(context -> {
                    assertEquals("from-environment", context.getEnvironment().getProperty("riot.api-key"));
                    assertEquals("weather-from-file", context.getEnvironment().getProperty("openweather.api-key"));
                });
    }
}
