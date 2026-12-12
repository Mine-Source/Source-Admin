package com.sourceadmin.modules.staff;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.gui.menus.MainMenu;
import com.sourceadmin.gui.menus.PlayerMenu;
import com.sourceadmin.gui.menus.PlayerPickerMenu;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

import java.util.Optional;

public final class StaffListener implements Listener {

    private final SourceAdmin plugin;
    private final StaffService service;

    public StaffListener(SourceAdmin plugin, StaffService service) {
        this.plugin = plugin;
        this.service = service;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRecoveringDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player && service.isTransitioning(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRecoveringCommand(PlayerCommandPreprocessEvent event) {
        if (service.isTransitioning(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            plugin.languages().send(event.getPlayer(), "messages.internal-error");
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRecoveringInventoryOpen(InventoryOpenEvent event) {
        if (event.getPlayer() instanceof Player player && service.isTransitioning(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRecoveringConsume(PlayerItemConsumeEvent event) {
        if (service.isTransitioning(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------------ join / quit

    @EventHandler(priority = EventPriority.HIGH)
    public void onJoin(PlayerJoinEvent event) {
        service.hideVanishedFrom(event.getPlayer());
        service.restoreFromDatabase(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (service.isVanished(player.getUniqueId()) && service.hideJoinQuitMessages()) {
            event.quitMessage(null);
        }
        service.exitStaffMode(player, false);
        service.forget(player.getUniqueId());
    }

    // ------------------------------------------------------------------ freeze

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (service.isTransitioning(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        if (!service.isFrozen(event.getPlayer().getUniqueId())) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to != null && (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (service.isTransitioning(event.getPlayer().getUniqueId())
                || service.isFrozen(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (service.isTransitioning(event.getPlayer().getUniqueId())
                || service.isFrozen(event.getPlayer().getUniqueId()) || service.isTool(event.getItemInHand())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player
                && (service.isTransitioning(player.getUniqueId()) || service.isFrozen(player.getUniqueId()))) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------------ staff mode tools

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (service.isTransitioning(player.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        if (service.isFrozen(player.getUniqueId()) && !service.inStaffMode(player.getUniqueId())) {
            event.setUseInteractedBlock(Event.Result.DENY);
            event.setUseItemInHand(Event.Result.DENY);
            return;
        }
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Optional<String> tool = service.toolId(event.getItem());
        if (tool.isEmpty() || !service.inStaffMode(player.getUniqueId())) {
            return;
        }
        event.setCancelled(true);
        switch (tool.get()) {
            case "players" -> openPicker(player);
            case "vanish" -> service.toggleVanish(player, player);
            case "menu" -> plugin.menus().open(player, new MainMenu(plugin, player));
            case "exit" -> service.exitStaffMode(player, true);
            default -> {
            }
        }
    }

    private void openPicker(Player player) {
        final PlayerPickerMenu[] holder = new PlayerPickerMenu[1];
        holder[0] = new PlayerPickerMenu(plugin, player, null, "gui.picker.title", p -> true,
                picked -> plugin.menus().open(player, new PlayerMenu(plugin, player, holder[0], picked)));
        plugin.menus().open(player, holder[0]);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        Player player = event.getPlayer();
        if (service.isTransitioning(player.getUniqueId()) || service.isFrozen(player.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        if (event.getHand() != EquipmentSlot.HAND || !(event.getRightClicked() instanceof Player target)
                || !service.inStaffMode(player.getUniqueId())) {
            return;
        }
        Optional<String> tool = service.toolId(player.getInventory().getItemInMainHand());
        if (tool.isEmpty()) {
            return;
        }
        event.setCancelled(true);
        switch (tool.get()) {
            case "freeze" -> service.toggleFreeze(player, target);
            case "inspect" -> plugin.menus().open(player, new PlayerMenu(plugin, player, null, target));
            default -> {
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (service.isTransitioning(event.getPlayer().getUniqueId())
                || service.isFrozen(event.getPlayer().getUniqueId())
                || service.isTool(event.getItemDrop().getItemStack())
                || service.inStaffMode(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player
                && (service.isTransitioning(player.getUniqueId()) || service.isFrozen(player.getUniqueId())
                || service.inStaffMode(player.getUniqueId()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (service.isTransitioning(event.getPlayer().getUniqueId())
                || service.isFrozen(event.getPlayer().getUniqueId())
                || service.isTool(event.getMainHandItem()) || service.isTool(event.getOffHandItem())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrag(org.bukkit.event.inventory.InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player
                && (service.isTransitioning(player.getUniqueId()) || service.isFrozen(player.getUniqueId()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (service.isTransitioning(player.getUniqueId()) || service.isFrozen(player.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        if (!service.inStaffMode(player.getUniqueId())) {
            return;
        }
        ItemStack hotbar = event.getClick() == ClickType.NUMBER_KEY && event.getHotbarButton() >= 0
                ? player.getInventory().getItem(event.getHotbarButton()) : null;
        if (service.isTool(event.getCurrentItem()) || service.isTool(event.getCursor()) || service.isTool(hotbar)) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------------ staff chat

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        if (service.isTransitioning(player.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        if (!service.inStaffChat(player.getUniqueId())) {
            return;
        }
        event.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(event.message());
        plugin.sync(() -> service.sendStaffChat(player, text));
    }
}
