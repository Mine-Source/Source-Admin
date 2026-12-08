package smoke.mail;

import dev.minesource.sourcechat.SourceChat;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** CI-only probe that exercises SourceChat's public SourceMail API without using /mail command guards. */
public final class SourceMailProbe extends JavaPlugin {

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length < 3) {
            sender.sendMessage("Usage: /mailprobe <sender> <recipient> <body>");
            return true;
        }
        if (!(Bukkit.getPluginManager().getPlugin("SourceChat") instanceof SourceChat sourceChat)) {
            sender.sendMessage("SOURCE_MAIL_PROBE:SOURCECHAT_UNAVAILABLE");
            return true;
        }
        Player from = Bukkit.getPlayerExact(args[0]);
        Player to = Bukkit.getPlayerExact(args[1]);
        if (from == null || to == null) {
            sender.sendMessage("SOURCE_MAIL_PROBE:PLAYER_OFFLINE");
            return true;
        }
        String body = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
        boolean accepted = sourceChat.mailApi().send(from.getUniqueId(), from.getName(),
                to.getUniqueId(), to.getName(), "CI global-mute probe", body);
        sender.sendMessage("SOURCE_MAIL_PROBE:" + accepted);
        return true;
    }
}
