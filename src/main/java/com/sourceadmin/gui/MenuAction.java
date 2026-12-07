package com.sourceadmin.gui;

@FunctionalInterface
public interface MenuAction {
    void run(MenuClick click);
}
