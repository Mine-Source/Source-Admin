package com.sourceadmin.gui;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.utilities.Placeholders;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/**
 * Reusable paginated menu: 45 content slots plus a navigation row (previous, back,
 * indicator, close, next). Subclasses only provide the entries and their icons.
 */
public abstract class PaginatedMenu<T> extends Menu {

    protected int page;

    protected PaginatedMenu(SourceAdmin plugin, Player viewer, String menuId, Menu parent) {
        super(plugin, viewer, menuId, parent);
    }

    @Override
    protected final int rows() {
        return 6;
    }

    protected abstract List<T> entries();

    protected abstract ItemStack icon(T entry);

    /** Whether entries react to clicks (otherwise they are display only). */
    protected boolean clickable() {
        return false;
    }

    protected String entryPermission() {
        return null;
    }

    protected void onEntryClick(T entry, MenuClick click) {
    }

    /** Hook to add extra buttons to the navigation row (called after the standard ones). */
    protected void decorate() {
    }

    public final void setPage(int page) {
        this.page = Math.max(0, page);
    }

    @Override
    protected final void build() {
        List<T> all = entries();
        int size = plugin.layout().pageSize();
        int pages = Math.max(1, (all.size() + size - 1) / size);
        if (page >= pages) {
            page = pages - 1;
        }
        int from = page * size;
        for (int index = 0; index < size && from + index < all.size(); index++) {
            T entry = all.get(from + index);
            MenuButton button = clickable()
                    ? new MenuButton(click -> onEntryClick(entry, click), entryPermission(), "navigate")
                    : null;
            put(index, icon(entry), button);
        }

        Placeholders navigation = Placeholders.of(
                "page", String.valueOf(page + 1),
                "pages", String.valueOf(pages),
                "total", String.valueOf(all.size()));

        if (page > 0) {
            putIcon(plugin.layout().paginatedSlot("previous", 45), "nav-previous",
                    Placeholders.of("page", String.valueOf(page), "pages", String.valueOf(pages)),
                    null, "navigate", click -> {
                        page--;
                        render();
                    });
        }
        if (page < pages - 1) {
            putIcon(plugin.layout().paginatedSlot("next", 53), "nav-next",
                    Placeholders.of("page", String.valueOf(page + 2), "pages", String.valueOf(pages)),
                    null, "navigate", click -> {
                        page++;
                        render();
                    });
        }
        if (parent != null) {
            putIcon(plugin.layout().paginatedSlot("back", 48), "nav-back", Placeholders.EMPTY,
                    null, "navigate", click -> goBack());
        }
        put(plugin.layout().paginatedSlot("indicator", 49),
                plugin.icons().build(viewer, "nav-indicator", navigation), null);
        putIcon(plugin.layout().paginatedSlot("close", 50), "nav-close", Placeholders.EMPTY,
                null, "navigate", click -> viewer.closeInventory());
        decorate();
    }
}
