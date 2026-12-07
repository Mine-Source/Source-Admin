package com.sourceadmin.gui;

import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

public record MenuClick(Player player, ClickType type, Menu menu) {
}
