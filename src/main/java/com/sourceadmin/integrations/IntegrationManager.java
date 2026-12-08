package com.sourceadmin.integrations;
import com.sourceadmin.SourceAdmin;
import net.coreprotect.CoreProtect;
import net.coreprotect.CoreProtectAPI;
import net.luckperms.api.LuckPermsProvider;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;
import java.util.ArrayList;
import java.util.List;
public final class IntegrationManager {
 public enum Status { AVAILABLE, DISABLED, NOT_INSTALLED, INCOMPATIBLE }
 public record Integration(String name, Status status, String version, String detail, List<String> capabilities) {
  public Integration { capabilities = List.copyOf(capabilities); }
 }
 private final SourceAdmin plugin;
 private volatile List<Integration> integrations = List.of();
 public IntegrationManager(SourceAdmin plugin) { this.plugin = plugin; }
 public synchronized void refresh() {
  FileConfiguration cfg = plugin.configuration().get("integrations.yml");
  List<Integration> result = new ArrayList<>();
  for (String name : plugin.configuration().childKeys("integrations.yml", "integrations")) {
   boolean enabled = cfg.getBoolean("integrations." + name + ".enabled", true);
   Plugin target = Bukkit.getPluginManager().getPlugin(name);
   if (!enabled) result.add(new Integration(name, Status.DISABLED, "", "Disabled in integrations.yml", List.of()));
   else if (target == null || !target.isEnabled()) result.add(new Integration(name, Status.NOT_INSTALLED, "", "Not installed or not enabled", List.of()));
   else result.add(inspect(name, target));
  }
  integrations = List.copyOf(result);
 }
 private Integration inspect(String name, Plugin target) {
  String version = target.getPluginMeta().getVersion();
  if (name.equalsIgnoreCase("CoreProtect")) {
   if (!(target instanceof CoreProtect cp)) return incompatible(name, version, "Public API unavailable");
   try {
    CoreProtectAPI api = cp.getAPI();
    if (api == null || !api.isEnabled() || api.APIVersion() < 13) return incompatible(name, version, "Requires enabled API v13 (CoreProtect 25.0+)");
    return new Integration(name, Status.AVAILABLE, version, "Public API v" + api.APIVersion(), List.of("block-history","entity-history","container-history","item-history"));
   } catch (LinkageError | RuntimeException ex) { return incompatible(name, version, "API initialization failed"); }
  }
  if (name.equalsIgnoreCase("LuckPerms")) {
   try {
    if (LuckPermsProvider.get() == null) return incompatible(name, version, "API provider unavailable");
    return new Integration(name, Status.AVAILABLE, version, "Official LuckPerms API", List.of("user-nodes","group-nodes","inheritance","tracks","primary-group"));
   } catch (LinkageError | IllegalStateException ex) { return incompatible(name, version, "API initialization failed"); }
  }
  if (name.equalsIgnoreCase("PlaceholderAPI")) return new Integration(name, Status.AVAILABLE, version, "Placeholder expansion API", List.of("placeholder-expansion"));
  return new Integration(name, Status.AVAILABLE, version, "Detected; no SourceAdmin adapter registered", List.of());
 }
 private static Integration incompatible(String name, String version, String detail) {
  return new Integration(name, Status.INCOMPATIBLE, version, detail, List.of());
 }
 public List<Integration> list() { return integrations; }
 public boolean isAvailable(String name) { return integrations.stream().anyMatch(i -> i.name().equalsIgnoreCase(name) && i.status() == Status.AVAILABLE); }
 public Integration find(String name) { return integrations.stream().filter(i -> i.name().equalsIgnoreCase(name)).findFirst().orElse(null); }
}