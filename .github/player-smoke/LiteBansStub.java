package smoke.litebans;

import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

/** CI-only stub used to verify SourceAdmin fails closed and does not shadow LiteBans commands. */
public final class LiteBansStub extends JavaPlugin {

    @Override
    public void onEnable() {
        getLogger().info("LITEBANS_STUB_ENABLED");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        getLogger().info("LITEBANS_STUB_COMMAND:" + label);
        sender.sendMessage("LITEBANS_STUB_COMMAND:" + label);
        return true;
    }
}
