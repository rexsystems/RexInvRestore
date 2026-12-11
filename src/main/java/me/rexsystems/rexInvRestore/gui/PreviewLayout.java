package me.rexsystems.rexInvRestore.gui;

/**
 * Maps the preview menu's slots to player inventory indexes.
 * <p>
 * Rows 1-3 show the main storage (inventory 9-35), row 4 the hotbar (0-8),
 * and row 5 starts with helmet, chestplate, leggings, boots and offhand.
 */
public final class PreviewLayout {

    public static final int SIZE = 54;
    public static final int HELMET = 36;
    public static final int CHESTPLATE = 37;
    public static final int LEGGINGS = 38;
    public static final int BOOTS = 39;
    public static final int OFFHAND = 40;
    public static final int LAST_ITEM_SLOT = 40;
    public static final int CONTROL_ROW_START = 45;

    private PreviewLayout() {
    }

    /**
     * @return the player inventory index shown in this menu slot, or -1 if the slot shows no item
     */
    public static int inventoryIndex(int menuSlot) {
        if (menuSlot >= 0 && menuSlot <= 26) {
            return menuSlot + 9;
        }
        if (menuSlot >= 27 && menuSlot <= 35) {
            return menuSlot - 27;
        }
        return switch (menuSlot) {
            case HELMET -> 39;
            case CHESTPLATE -> 38;
            case LEGGINGS -> 37;
            case BOOTS -> 36;
            case OFFHAND -> 40;
            default -> -1;
        };
    }

    public static String equipmentKey(int menuSlot) {
        return switch (menuSlot) {
            case HELMET -> "helmet";
            case CHESTPLATE -> "chestplate";
            case LEGGINGS -> "leggings";
            case BOOTS -> "boots";
            case OFFHAND -> "offhand";
            default -> null;
        };
    }
}
