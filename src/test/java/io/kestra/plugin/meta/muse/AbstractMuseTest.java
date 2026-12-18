package io.kestra.plugin.meta.muse;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestInstance;

import io.kestra.core.junit.annotations.KestraTest;
import io.kestra.core.models.validations.ModelValidator;
import io.micronaut.context.ApplicationContext;
import io.micronaut.runtime.server.EmbeddedServer;
import io.micronaut.test.support.TestPropertyProvider;

import jakarta.inject.Inject;

@KestraTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
public abstract class AbstractMuseTest implements TestPropertyProvider {

    @Override
    public Map<String, String> getProperties() {
        return Map.of("mock.muse.enabled", "true");
    }

    @Inject
    protected ApplicationContext applicationContext;

    @Inject
    protected ModelValidator modelValidator;

    protected EmbeddedServer embeddedServer;

    @BeforeEach
    void startMockServer() {
        embeddedServer = applicationContext.getBean(EmbeddedServer.class);

        if (!embeddedServer.isRunning()) {
            embeddedServer.start();
        }

        MockMuseApiServer.reset();
    }
}