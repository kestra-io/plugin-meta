package io.kestra.plugin.meta;

import java.time.Duration;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.TestInstance;

import io.kestra.core.junit.annotations.KestraTest;
import io.kestra.core.models.executions.Execution;
import io.kestra.core.queues.QueueFactoryInterface;
import io.kestra.core.queues.QueueInterface;
import io.kestra.core.runners.TestRunnerUtils;
import io.kestra.core.utils.Await;
import io.kestra.core.utils.TestsUtils;

import io.micronaut.context.ApplicationContext;
import io.micronaut.runtime.server.EmbeddedServer;
import jakarta.inject.Inject;
import jakarta.inject.Named;

import static io.kestra.core.tenant.TenantService.MAIN_TENANT;

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@KestraTest
public class AbstractMetaTest {
    @Inject
    protected EmbeddedServer embeddedServer;

    @Inject
    protected ApplicationContext applicationContext;

    @Inject
    @Named(QueueFactoryInterface.EXECUTION_NAMED)
    protected QueueInterface<Execution> executionQueue;

    @Inject
    protected TestRunnerUtils runnerUtils;

    @BeforeAll
    void startServer() {
        embeddedServer = applicationContext.getBean(EmbeddedServer.class);
        embeddedServer.start();
    }

    @AfterAll
    void stopServer() {
        if (embeddedServer != null) {
            embeddedServer.stop();
        }
    }

    @BeforeEach
    void reset() {
        FakeWebhookController.bodies.clear();
    }

    /**
     * waits for a webhook data to return a non-null value.
     *
     * @param dataSupplier supplier function that provides the data to check
     * @param timeoutMs The maximum time to wait in milliseconds.
     * @return The received data string.
     * @throws InterruptedException if the thread is interrupted while sleeping.
     * @throws TimeoutException if the data does not become non-null within the timeout period.
     */
    public static String waitForWebhookData(Supplier<String> dataSupplier, long timeoutMs) throws InterruptedException, TimeoutException {
        try {
            return Await.until(
                dataSupplier::get,
                Duration.ofMillis(100),
                Duration.ofSeconds(5)
            );
        } catch (TimeoutException e) {
            throw new TimeoutException("Webhook data did not arrive within " + timeoutMs + "ms.");
        }
    }

    protected Execution runAndCaptureExecution(String triggeringFlowId, String notificationFlowId) throws Exception {
        // Other tests may trigger the same notification flow concurrently: keep every candidate and match on the triggering execution id.
        var candidates = new CopyOnWriteArrayList<Execution>();

        var receive = TestsUtils.receive(executionQueue, execution ->
        {
            if (execution.getLeft().getFlowId().equals(notificationFlowId)) {
                candidates.add(execution.getLeft());
            }
        });

        var execution = runnerUtils.runOne(
            MAIN_TENANT,
            "io.kestra.tests",
            triggeringFlowId
        );

        try {
            Await.until(
                () -> candidates.stream()
                    .filter(candidate -> candidate.getTrigger() != null
                        && execution.getId().equals(candidate.getTrigger().getVariables().get("executionId")))
                    .findFirst()
                    .orElse(null),
                Duration.ofMillis(100),
                Duration.ofSeconds(20)
            );
        } catch (TimeoutException e) {
            throw new TimeoutException(
                "No execution of flow '" + notificationFlowId + "' triggered by execution '" + execution.getId() + "' within 20s"
            );
        }

        receive.blockLast();

        return execution;
    }
}
