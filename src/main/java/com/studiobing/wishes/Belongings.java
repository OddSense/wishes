package com.studiobing.wishes;

import net.minecraft.block.Block;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ContainerComponent;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Wishes about everything somebody owns, or could own: "my inventory was cleared", "I had every item in the game". */
public final class Belongings {
    private static final String GONE = "(?:clear\\w*|empt\\w*|gone|delet\\w*|wiped|dis+ap+\\w*|vanish\\w*|remov\\w*|destroy\\w*|eras\\w*|lost|stolen|taken|reset|nothing|vaporized|burned|didn'?t exist)";
    private static final String THINGS = "(inventory|inventories|inv|hotbar|items?|stuff|things|belongings|loot|armou?r|gear|tools?|pockets?|backpack)";
    private static final String OWNER = "(?:my|our|his|her|their|everyone'?s|everybody'?s|[a-z0-9_]+'s|my friends?'?s?'?)";
    private static final Pattern LOST = Pattern.compile("\\b" + OWNER + "\\s+(?:whole\\s+|entire\\s+|full\\s+|own\\s+)?" + THINGS + "\\b.*\\b" + GONE + "\\b"
            + "|\\b(?:lost|lose|cleared|deleted|emptied|wiped|destroyed|drop nothing but)\\s+(?:all\\s+)?(?:of\\s+)?" + OWNER + "\\s+(?:whole\\s+|entire\\s+)?" + THINGS + "\\b"
            + "|\\b(?:i|we)\\s+(?:lost|lose)\\s+(everything)\\b|\\b(?:i|we)\\s+(?:had|have|owned?)\\s+(?:absolutely\\s+)?(nothing)\\b|\\b(?:i|we)\\s+(?:had|have)\\s+no\\s+" + THINGS + "\\b|\\bdidn'?t have\\s+(?:any\\s+" + THINGS + "|(anything))\\b");
    private static final Pattern ONE = Pattern.compile("\\bmy\\s+([a-z ]{3,30}?)\\s+(?:was |were |just |would |had |got |is |are )*" + GONE + "\\b");
    private static final Pattern KEEP = Pattern.compile("\\b(?:didn'?t|don'?t|never|wouldn'?t|not|couldn'?t|kept|keep|back)\\b");

    private Belongings() {}

    /** What should be gone: "all", "armor", "hotbar", "tools", an item, or null if the wish isn't about losing anything. */
    public static String lost(String text) {
        String t = text.toLowerCase(Locale.ROOT).replace('’', '\'');
        Matcher m = LOST.matcher(t);
        if (m.find() && !(KEEP.matcher(t).find() && !t.matches(".*didn'?t (have|exist).*"))) {
            String what = "";
            for (int i = 1; i <= m.groupCount(); i++) if (m.group(i) != null) what = m.group(i);
            return what.startsWith("armo") ? "armor" : what.equals("hotbar") ? "hotbar" : what.startsWith("tool") ? "tools" : "all";
        }
        m = ONE.matcher(t);
        if (m.find() && !KEEP.matcher(t).find() && !m.group(1).matches(".*(chests?|shulkers?|barrels?|furnaces?|hoppers?|bed|house|base|food bar)") && Things.mobIn(m.group(1)) == null) return Things.item(m.group(1).trim());
        return null;
    }

    private static boolean isTool(ItemStack s) {
        return s.isDamageable() && !isArmor(s);
    }

    private static boolean isArmor(ItemStack s) {
        var worn = s.get(DataComponentTypes.EQUIPPABLE);
        return worn != null && worn.slot().isArmorSlot();
    }

    /** Takes it all, to be handed back if the wish is ever undone. */
    static void clear(ServerPlayerEntity p, String what, int wish) {
        var inventory = p.getInventory();
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack s = inventory.getStack(i);
            if (s.isEmpty()) continue;
            boolean goes = switch (what) {
                case "all" -> true;
                case "armor" -> isArmor(s);
                case "tools" -> isTool(s);
                case "hotbar" -> i < 9;
                default -> same(what, Traits.id(s));
            };
            if (!goes) continue;
            Kept.took(p, s, wish);
            inventory.setStack(i, ItemStack.EMPTY);
        }
    }

    /** "My sword" is whichever sword it is, though the word alone stands for a diamond one. */
    private static boolean same(String what, String id) {
        String kind = what.substring(what.lastIndexOf('_') + 1);
        return id.equals(what) || what.startsWith("diamond_") && id.endsWith("_" + kind) || what.startsWith("white_") && id.endsWith("_" + kind);
    }

    // --- Every item in the game ---

    private static final Pattern EVERY = Pattern.compile("\\b(?:had|have|has|got|get|for|want|wanted|owned?|give me|gave me|given)\\s+(?:to have\\s+)?(?:(?:one of |a stack of |64 of )?(?:every(?: single)?|each(?: and every)?|all(?: of)?(?: the)?)\\s+(?:kinds? of\\s+|types? of\\s+|minecraft\\s+)?([a-z ]+?)(?=\\s+(?:in|that|there|from|ever|at|right)\\b|[.!,]|$)"
            + "|(everything)\\s+(?:in|from)\\s+(?:the\\s+(?:whole\\s+)?game|minecraft))");
    /** Not a thing anybody can hold. */
    private static final Pattern NEVER = Pattern.compile("air");
    private static final Pattern FULL = Pattern.compile("\\b(?:(\\d{1,2}|an?|two|three|four|five)\\s+)?(?:[a-z]+\\s+)?(shulkers?|chests?|barrels?)(?:\\s+box(?:es)?)?\\s+(?:that (?:was|were|is|are)\\s+)?(?:full|filled|packed|stuffed)\\s+(?:up\\s+)?(?:of|with)\\s+([a-z ]+)");

    /** Every item, block, food, sword... or null if the wish isn't after all of something. */
    static List<Item> every(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        Matcher m = EVERY.matcher(t);
        boolean all = t.matches(".*\\bwish(?: that)?(?: for| i had| to have| i got)? (?:literally |absolutely )?everything[.!\\s]*");
        if (!all && !m.find()) return null;
        String w = all || m.group(2) != null ? "item" : m.group(1).trim().replaceAll("^(different|single|possible|available|other) ", "");
        w = w.endsWith("ies") ? w.substring(0, w.length() - 3) + "y" : w.endsWith("s") && !w.endsWith("ss") ? w.substring(0, w.length() - 1) : w;
        String one = w.replace(' ', '_');
        List<Item> out = new ArrayList<>();
        for (Item i : Registries.ITEM) {
            String id = Registries.ITEM.getId(i).getPath();
            if (NEVER.matcher(id).matches()) continue;
            boolean in = switch (one) {
                case "item", "thing", "minecraft_item" -> true;
                case "block" -> i instanceof BlockItem;
                case "food", "food_item" -> i.getComponents().contains(DataComponentTypes.FOOD);
                case "weapon" -> id.matches(".*_(sword|axe|spear)|bow|crossbow|trident|mace");
                case "tool" -> id.matches(".*_(pickaxe|axe|shovel|hoe|sword)|shears|fishing_rod|flint_and_steel|brush");
                case "armor", "armour", "armor_piece", "piece_of_armor" -> id.matches(".*_(helmet|chestplate|leggings|boots)|elytra|turtle_helmet");
                case "flower" -> i instanceof BlockItem b && b.getBlock() instanceof net.minecraft.block.FlowerBlock;
                case "disc", "music_disc", "record" -> id.startsWith("music_disc");
                case "animal", "mob" -> id.endsWith("_spawn_egg");
                default -> id.equals(one) || id.endsWith("_" + one);
            };
            if (in) out.add(i);
        }
        return out.size() < 2 ? null : out;
    }

    /** The stacks for a wish like that, in the box it was wished in if there was one. Null if it isn't one. */
    static List<ItemStack> stacks(Wish wish) {
        if (Pattern.compile("\\b(?:every(?: single)?|all(?: of)?(?: the)?|each)(?: kinds? of| types? of| different| minecraft)* (?:(splash|lingering) )?potions?\\b(?! effects?)").matcher(wish.text().toLowerCase(Locale.ROOT)).find() && !wish.isAgainst()) {
            Item bottle = wish.says("splash") ? Items.SPLASH_POTION : wish.says("lingering") ? Items.LINGERING_POTION : Items.POTION;
            List<ItemStack> brews = new ArrayList<>();
            for (var id : Registries.POTION.getIds()) if (!id.getPath().matches("water|mundane|thick|awkward")) brews.add(net.minecraft.component.type.PotionContentsComponent.createStack(bottle, Registries.POTION.getEntry(id).orElseThrow()));
            return brews;
        }
        List<Item> all = every(wish.text());
        if (all != null) return new ArrayList<>(all.stream().map(ItemStack::new).toList());
        Matcher m = FULL.matcher(wish.text().toLowerCase(Locale.ROOT));
        if (!m.find()) return null;
        String inside = Things.item(m.group(3).trim());
        if (inside == null) inside = Things.itemIn(m.group(3));
        if (inside == null) return null;
        String said = m.group(1) == null ? "1" : m.group(1);
        int n = said.matches("\\d+") ? Math.max(1, Integer.parseInt(said)) : Math.max(1, List.of("a", "two", "three", "four", "five").indexOf(said) + 1);
        Item box = m.group(2).startsWith("shulker") ? Items.SHULKER_BOX : m.group(2).startsWith("barrel") ? Items.BARREL : Items.CHEST, what = Things.get(inside);
        List<ItemStack> full = new ArrayList<>();
        for (int i = 0; i < 27; i++) full.add(new ItemStack(what, what.getMaxCount()));
        List<ItemStack> out = new ArrayList<>();
        for (int i = 0; i < Math.min(27, n); i++) out.add(filled(box, full));
        return out;
    }

    private static ItemStack filled(Item box, List<ItemStack> inside) {
        ItemStack s = new ItemStack(box);
        s.set(DataComponentTypes.CONTAINER, ContainerComponent.fromStacks(inside));
        return s;
    }
}
