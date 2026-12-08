# SourceAdmin public API v1

SourceAdmin exposes `com.sourceadmin.api.SourceAdminApi` through Bukkit's ServicesManager. Each GitHub Release publishes `SourceAdminAPI-<version>-api.jar`; use it as a compile-only/provided dependency. The plugin JAR also contains the same API classes. Never shade or relocate them.

## Compile-time dependency and plugin ordering

Download the API JAR from the Build artifact or GitHub Release and place it in your project under `libs/`.

Gradle:

```kotlin
dependencies {
    compileOnly(files("libs/SourceAdminAPI-1.1.0-rc.1-api.jar"))
}
```

Maven: install the local API JAR once, then declare it as `provided`:

```bash
mvn install:install-file -Dfile=libs/SourceAdminAPI-1.1.0-rc.1-api.jar -DgroupId=com.sourceadmin -DartifactId=sourceadmin-api -Dversion=1.1.0-rc.1 -Dpackaging=jar
```

```xml
<dependency>
  <groupId>com.sourceadmin</groupId>
  <artifactId>sourceadmin-api</artifactId>
  <version>1.1.0-rc.1</version>
  <scope>provided</scope>
</dependency>
```

Declare `softdepend: [SourceAdmin]` in your addon's `plugin.yml` so the service is registered before your addon's `onEnable`.

## Obtain the service

```java
RegisteredServiceProvider<SourceAdminApi> registration =
    Bukkit.getServicesManager().getRegistration(SourceAdminApi.class);
if (registration == null) return; // SourceAdmin is absent or not ready.
SourceAdminApi api = registration.getProvider();
if (api.apiVersion() != SourceAdminApi.API_VERSION) return;
```

## Register an addon

```java
public final class ExampleAddon implements SourceAdminAddon {
    @Override public String id() { return "example-addon"; }

    @Override
    public void onEnable(SourceAdminApi api) {
        if (api.isModuleEnabled("punishments")) {
            // Register integration hooks or commands.
        }
    }

    @Override public void onDisable() {
        // Close addon-owned resources.
    }
}

// From your plugin's onEnable(), on the server primary thread:
api.registerAddon(this, new ExampleAddon());
```

Only `apiVersion()` and `pluginVersion()` are safe to call from asynchronous threads. Module/addon state queries and lifecycle operations are primary-thread-only; off-thread access throws immediately. Returned module/addon sets are immutable snapshots.

Addon IDs must match `[a-z][a-z0-9._-]{0,47}`; built-in module IDs are reserved. Duplicate IDs, invalid owners, off-thread lifecycle calls and invalid states fail immediately rather than silently replacing an addon. If `onEnable` throws, SourceAdmin releases the ID and calls `onDisable` as best-effort cleanup.

An addon is disabled automatically when its owner plugin is disabled or SourceAdmin shuts down. `unregisterAddon(owner, id)` is owner-scoped: a different plugin cannot unregister another plugin's addon. Lifecycle callbacks run on the primary thread.

## Punishment capability checks

```java
api.punishmentCapabilities().ifPresent(capabilities -> {
    if (capabilities.ipPunishments()) {
        // Show IP-specific integration features only when explicitly supported.
    }
    if (capabilities.networkSynchronization()) {
        // A provider guarantees cross-instance synchronization.
    }
});
```

SourceAdmin does not ship a native punishment engine. The optional LiteBans adapter reports only capabilities guaranteed by LiteBans' public API; LiteBans remains the enforcement and storage authority. An empty Optional means no compatible punishment integration is active. The addon API v1 does not expose an SPI for third-party punishment providers yet. The legacy `sourceChatGlobalMuteBridge` capability field is retained for binary compatibility but is always false in current adapters; `nativeLocal()` is deprecated and is not an active backend.

## Compatibility contract

- API version: `1`.
- The service is registered only after SourceAdmin's own module bootstrap.
- `enabledModules()` and `registeredAddons()` return immutable snapshots. `punishmentCapabilities()` reports only guaranteed provider features and is empty when punishments are unavailable; false capability flags must be treated as unsupported.
- The API intentionally does not expose database connections, internal repositories or unstable implementation classes.
- Breaking public contract changes require a new API version. Keep v1 semantics stable.
