package com.sourceadmin.gui;

/**
 * Action bound to a slot. The permission (nullable) is checked again at click time and the
 * sound id (nullable) refers to an entry of sounds.yml.
 */
public record MenuButton(MenuAction action, String permission, String sound) {
}
