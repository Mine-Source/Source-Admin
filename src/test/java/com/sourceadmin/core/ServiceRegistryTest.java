package com.sourceadmin.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ServiceRegistryTest {

    private interface ExampleService {
        String value();
    }

    private record ExampleServiceImpl(String value) implements ExampleService {}

    @Test
    void registersRetrievesAndUnregistersTypedService() {
        ServiceRegistry registry = new ServiceRegistry();
        ExampleService service = new ExampleServiceImpl("ready");

        registry.register(ExampleService.class, service);

        assertSame(service, registry.get(ExampleService.class).orElseThrow());
        registry.unregister(ExampleService.class);
        assertTrue(registry.get(ExampleService.class).isEmpty());
    }

    @Test
    void duplicateRegistrationFailsInsteadOfReplacingExistingService() {
        ServiceRegistry registry = new ServiceRegistry();
        ExampleService original = new ExampleServiceImpl("first");
        registry.register(ExampleService.class, original);

        assertThrows(IllegalStateException.class,
                () -> registry.register(ExampleService.class, new ExampleServiceImpl("second")));
        assertSame(original, registry.get(ExampleService.class).orElseThrow());
    }

    @Test
    void nullRegistrationInputsAreRejected() {
        ServiceRegistry registry = new ServiceRegistry();
        assertThrows(NullPointerException.class, () -> registry.register(null, new ExampleServiceImpl("x")));
        assertThrows(NullPointerException.class, () -> registry.register(ExampleService.class, null));
        assertThrows(NullPointerException.class, () -> registry.get(null));
    }
}
