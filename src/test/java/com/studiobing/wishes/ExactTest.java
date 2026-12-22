package com.studiobing.wishes;

import net.minecraft.Bootstrap;
import net.minecraft.SharedConstants;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Wishes that are read word for word, without the AI. */
public class ExactTest {
    @BeforeAll
    static void wakeTheGame() {
        SharedConstants.createGameVersion();
        Bootstrap.initialize();
    }

    /** What the mod does with only the words to go by. */
    static String read(String text) {
        Wish w = Exact.read(new Wish(Wish.tidy(text), "something_else", "", "", 0, "me", List.of()));
        return w == null ? "-" : w.rules().isEmpty() ? w.kind() : String.join(" ; ", w.rules());
    }

    /** Every wish from before 0.6.0 that this now reads by itself, to look at. */
    @Test
    void whatItTakesOver() {
        for (String[][] b : List.of(WishTest.SEEN, WishTest.SECOND, WishTest.THIRD, WishTest.NEW, WishTest.FIFTH)) for (String[] w : b) {
            String got = read(w[0]);
            if (!got.equals("-")) System.out.println("@@ TAKES " + w[0] + " => " + got + "   (" + w[1] + ")");
        }
        for (String s : WishTest.FINE) {
            String got = read(s);
            if (!got.equals("-")) System.out.println("@@ TAKES " + s + " => " + got);
        }
    }

    /** What was said, and what has to come of it. "-" is for the AI. */
    static final String[][] SAID = {
            // Game rules, any of them, by their names old and new.
            {"I wish keep inventory was on", "always E game_rule keep_inventory>true"}, {"I wish keepInventory was true", "always E game_rule keep_inventory>true"}, {"I wish I had keep inventory", "always E game_rule keep_inventory>true"},
            {"I wish keep inventory", "always E game_rule keep_inventory>true"}, {"I wish mob spawning was off", "always E game_rule spawn_mobs>false"}, {"I wish there was no mob griefing", "always E game_rule mob_griefing>false"},
            {"I wish mob griefing didn't exist", "always E game_rule mob_griefing>false"}, {"I wish the daylight cycle was off", "always E game_rule advance_time>false"}, {"I wish do daylight cycle was false", "always E game_rule advance_time>false"},
            {"I wish disable raids was on", "always E game_rule raids>false"}, {"I wish players sleeping percentage was 0", "always E game_rule players_sleeping_percentage>0"}, {"I wish the gamerule max entity cramming was 0", "always E game_rule max_entity_cramming>0"},
            {"I wish fire tick was off", "always E game_rule fire_spread_radius_around_player>0"}, {"I wish I turned off fall damage", "always E game_rule fall_damage>false"}, {"I wish natural regeneration was turned off", "always E game_rule natural_health_regeneration>false"},
            {"I wish the spawn radius was 0", "always E game_rule respawn_radius>0"}, {"I wish immediate respawn was on", "always E game_rule immediate_respawn>true"}, {"I wish tnt explodes was false", "always E game_rule tnt_explodes>false"},
            {"I wish the locator bar was gone", "always E game_rule locator_bar>false"}, {"I wish doMobSpawning was false", "always E game_rule spawn_mobs>false"}, {"I wish the weather cycle was disabled", "always E game_rule advance_weather>false"},
            {"I wish mob griefing wasn't on", "always E game_rule mob_griefing>false"}, {"I wish keep inventory was enabled for everyone", "always E game_rule keep_inventory>true"}, {"I wish phantom spawning was off", "always E game_rule spawn_phantoms>false"}, {"I wish max entity cramming was 99999999999999999999999", "always E game_rule max_entity_cramming>2147483647"}, {"I wish players sleeping percentage was -5", "always E game_rule players_sleeping_percentage>0"},
            // The world spawn.
            {"I wish the world spawn was here", "always E world_spawn here"}, {"I wish spawn was right here", "always E world_spawn here"}, {"I wish this was the world spawn", "always E world_spawn here"},
            {"I wish the spawn point was at 100 64 -200", "always E world_spawn at:100,64,-200"}, {"I wish world spawn was at 500 500", "always E world_spawn at:500,,500"}, {"I wish I could set the world spawn here", "always E world_spawn here"},
            {"I wish I was at spawn", "now W go spawn"},
            // Items lying on the ground.
            {"I wish all the items on the ground were gone", "now E clear_ground"}, {"I wish there were no dropped items", "now E clear_ground"}, {"I wish all dropped items disappeared", "now E clear_ground"},
            {"I wish every item entity was removed", "now E clear_ground"}, {"I wish dropped items never despawned", "-"},
            // Leaving the game.
            {"I wish tyler left the game", "now T leave"}, {"I wish tyler would leave", "now T leave"}, {"I wish my friend got kicked", "now F leave"}, {"I wish my friends left the server", "now F leave"},
            {"I wish everyone left the game", "now E leave"}, {"I wish I left the game", "now W leave"}, {"I wish I could leave the game", "now W leave"}, {"I wish I rage quit", "now W leave"},
            {"I wish tyler got kicked from the server", "now T leave"}, {"I wish tyler disconnected", "now T leave"}, {"I wish my friend tyler would just leave the game", "now T leave"}, {"I wish everyone else left", "now F leave"},
            {"I wish I left", "-"}, {"I wish tyler never left", "-"}, {"I wish creepers would leave", "-"}, {"I wish the zombies left", "-"}, {"I wish tyler left me alone", "-"}, {"I wish tyler didn't leave the game", "-"},
            // Women, and back again.
            {"I wish I was a woman", "always W look woman"}, {"I wish I was a girl", "always W look girl"}, {"i wish i became a woman", "always W look woman"}, {"I wish I turned into a girl", "always W look girl"}, {"I wish I was female", "always W look woman"}, {"I wish I could be a woman", "always W look woman"},
            {"I wish tyler was a woman", "always T look woman"}, {"I wish my friend was a girl", "always F look girl"}, {"I wish everyone was a woman", "always E look woman"}, {"I wish all my friends were women", "always F look woman"}, {"I wish tyler was a lady", "always T look woman"}, {"I wish you turned tyler into a woman", "always T look woman"},
            {"I wish I was a giant woman", "always W look woman ; always W size x4"}, {"I wish I had a female body", "always W look woman"}, {"I wish I had a woman's body shape", "always W look woman"}, {"I wish tyler was a tiny woman", "always T look woman ; always T size x0.4"},
            {"I wish I was a man", "always W look man"}, {"I wish I was a man again", "always W look man"}, {"I wish I was a boy", "always W look man"}, {"I wish tyler was a man", "always T look man"}, {"I wish tyler was a man again", "always T look man"}, {"I wish everyone was a man", "always E look man"}, {"I wish I turned back into a man", "always W look man"},
            {"I wish I wasn't a woman", "always W look man"}, {"I wish I wasn't a woman anymore", "always W look man"}, {"I wish tyler was not a girl", "always T look man"}, {"I wish I was never a woman", "always W look man"}, {"I wish tyler turned back into a man", "always T look man"}, {"I wish everyone turned back into men", "always E look man"}, {"I wish I was turned into a woman", "always W look woman"}, {"I wish I was not a man", "always W look woman"},
            {"I wish I was a little girl", "always W size x0.6"}, {"I wish I was a young girl", "always W size x0.6"}, {"I wish I was a baby girl", "always W size x0.4"}, {"I wish tyler was a tiny girl", "always T size x0.4"}, {"I wish I was a tall man", "always W look man ; always W size x1.5"}, {"I wish I was a little boy", "always W look man ; always W size x0.6"},
            {"I wish you made me a woman", "always W look woman"}, {"I wish you made tyler a woman", "always T look woman"}, {"I wish to be a woman", "always W look woman"}, {"I wish to become a man", "always W look man"}, {"I wish to be a chicken", "always W disguise chicken"}, {"I wish to have 5 diamonds", "-"}, {"I wish to be 10 blocks tall", "always W size x5.55556"}, {"I wish you made me a man again", "always W look man"}, {"I wish tyler would become a woman", "always T look woman"},
            {"I wish I made a snow man", "-"}, {"I wish I was a man eating shark", "-"}, {"I wish I had a girlfriend", "-"}, {"I wish I was a snow man", "-"}, {"I wish I was a spider man", "-"}, {"I wish my dog was a girl", "-"}, {"I wish I was with a woman", "-"}, {"I wish I was married to a woman", "-"}, {"I wish I was next to a girl", "-"}, {"I wish I was the last man", "-"}, {"I wish I was a man of steel", "-"}, {"I wish I talked to women", "-"}, {"I wish I was nice to women", "-"}, {"I wish I was attractive to women", "-"}, {"I wish I was invisible to women", "-"}, {"I wish I had a man", "-"}, {"I wish I turned villagers into women", "-"}, {"I wish I made a woman", "-"}, {"I wish I had the body of a woman", "always W look woman"}, {"I wish tyler had a female body", "always T look woman"}, {"I wish my dog had a female body", "-"}, {"I wish I was changed into a woman", "always W look woman"}, {"I wish everyone else was a woman", "always F look woman"}, {"I wish I went back to being a man", "always W look man"}, {"I wish I was back to being a man", "always W look man"}, {"I wish I transformed into a woman", "always W look woman"}, {"I wish I was an old man", "-"}, {"I wish everyone was nice to girls", "-"}, {"I wish villagers were women", "-"}, {"I wish tyler had boobs", "-"}, {"I wish I had big boobs", "-"},
            // The user's own misses in 0.5.0.
            {"I wish the chunk I am standing in disappeared", "now W area air>chunk x1"}, {"I wish I had resistance 255", "always W effect resistance x255"}, {"I wish my inventory was cleared", "now W clear all"},
            {"I wish the pale biome didn't exist", "always E biome_gone pale_garden"}, {"I wish the pale garden biome didn't exist", "always E biome_gone pale_garden"}, {"I wish I had no arms", "always W limb left_arm ; always W limb right_arm"},
            {"I wish the tick rate was won", "always E tick_rate x1"}, {"I wish the tickrate will set to the number one", "always E tick_rate x1"}, {"I wish every block was infested with silverfish", "always E infested silverfish"},
            {"I wish all husks were baby husks", "always E mob_baby husk"}, {"I wish all sheep were blue", "always E mob_color sheep>blue"}, {"I wish I was a cow", "always W disguise cow"}, {"I wish tyler was a pig", "always T disguise pig"},
            {"I wish there was an ancient city here", "now W build ancient_city"}, {"I wish there was an igloo here", "now W build igloo"}, {"I wish there was another fortress here", "now W build fortress"}, {"I wish there was a bastion remnant here", "now W build bastion_remnant"},
            {"I wish I was at the coordinates 512, 80, 92", "now W go at:512,80,92"}, {"I wish I was at Bicorn Nits 512 80 92", "now W go at:512,80,92"}, {"I wish I was in a cave", "now W go cave"}, {"I wish I teleported to world spawned", "now W go spawn"},
            {"I wish I was normal-sized", "now W normal_size"}, {"I wish I was regular side", "now W normal_size"}, {"I wish I had 300 hearts", "always W attribute max_health x600"}, {"I wish I was two box tall", "always W size x1.11111"},
            {"I wish horses were 50 tennis bigger", "always E mob_size horse x16"}, {"I wish chickens laid eggs 50 times faster", "always E mob_eggs chicken x50"}, {"I wish all zombies were poppies", "always E mob_block zombie>poppy"}, {"I wish I could see all husks", "always E mob_glows husk"},
            {"I wish there were 100 withers", "now W horde wither x100"}, {"I wish I didn't have blindness", "now W cure disabilities:blind ; now W cure effect:blindness"}, {"i wish that i wasnt able to wish", "always W no_wishes"}, {"I wish that I couldn't speak", "always W ill disabilities:mute"},
            {"I wish for everything", "now W give_wish"}, {"I wish for nothing", "now W nothing"}, {"I wish the weather was clear", "always E clear"}, {"I wish I had saturation forever", "always W effect saturation x1"}, {"I wish I had the saturation effect permanently", "always W effect saturation x1"},
            {"I wish that I had 64 block reach", "always W attribute block_interaction_range x64 ; always W attribute entity_interaction_range x64"}, {"I wish sunflowers dropped diamonds", "always E block_drops sunflower>diamond x1"}, {"I wish all grass-dropped seeds", "always E block_drops grass_block>wheat_seeds x1"},
            {"I wish this sunflower's dropped diamonds", "always E block_drops sunflower>diamond x1"}, {"I wish I didn't take damage", "always W damage_taken x0"}, {"I wish I didn't take fall damage", "always W no_fall"}, {"I wish I tell, I do ultra died", "-"},
            // The world.
            {"I wish this chunk was gone", "now W area air>chunk x1"}, {"i wish the chunk im in was deleted", "now W area air>chunk x1"}, {"I wish this chunk was made of diamond", "now W area diamond_block>chunk x1"}, {"I wish a 3x3 area of chunks vanished", "now W area air>chunk x9"},
            {"I wish everything around me was lava", "now W area lava>around x12"}, {"I wish everything within 20 blocks was gone", "now W area air>around x20"}, {"I wish the block under me was gone", "now W area air>block x1"}, {"I wish there was a hole under tyler", "now T area air>below x2"},
            {"I wish this mountain disappeared", "now W area air>around x24"}, {"I wish the chunk came back", "undo"}, {"I wish this was a slime chunk", "-"}, {"I wish deserts didn't exist", "always E biome_gone desert"}, {"I wish this biome didn't exist", "always E biome_gone here"}, {"I wish the ocean was gone", "always E biome_gone #ocean"},
            {"I wish oceans were lava", "-"}, {"I wish villages didn't exist", "always E structure_gone #village"}, {"I wish there were no more villages", "always E structure_gone #village"}, {"I wish there were no mineshafts", "always E structure_gone mineshaft"}, {"I wish strongholds never generated", "always E structure_gone stronghold"},
            // Time.
            {"I wish the tick rate was 100", "always E tick_rate x100"}, {"I wish the game ran at half speed", "always E tick_rate x10"}, {"I wish the game was twice as fast", "always E tick_rate x40"}, {"I wish the tps was 5", "always E tick_rate x5"}, {"I wish the tick rate was normal", "always E tick_rate x20"},
            {"I wish time stopped", "always E tick_freeze"}, {"I wish time was frozen", "always E tick_freeze"}, {"I wish everything froze", "always E tick_freeze"}, {"I wish everything was in slow motion", "always E tick_rate x5"}, {"I wish the random tick speed was 1000", "always E random_ticks x1000"},
            {"I wish crops grew instantly", "always E random_ticks x3000"}, {"I wish the tick rate was 20 times faster", "always E tick_rate x400"}, {"I wish the server ran at 1 tick per second", "always E tick_rate x1"}, {"I wish it was day time", "-"}, {"I wish I had more time", "-"}, {"I wish I was faster", "-"},
            // Every block.
            {"I wish the world was infested", "always E infested silverfish"}, {"I wish every block I broke spawned a creeper", "always E infested creeper"}, {"I wish every block had a silverfish in it", "always E infested silverfish"},
            {"I wish all spruce logs were infested with silverfish", "always E infested silverfish>spruce_log"}, {"I wish spruce logs were infested", "always E infested silverfish>spruce_log"}, {"I wish all dirt was infested with silverfish", "always E infested silverfish>dirt"}, {"I wish diamond ore was infested with silverfish", "always E infested silverfish>diamond_ore"}, {"I wish all logs were infested", "always E infested silverfish>#logs"}, {"I wish wood was infested with silverfish", "always E infested silverfish>#logs"}, {"I wish all dirt and stone were infested with silverfish", "always E infested silverfish>dirt ; always E infested silverfish>stone"}, {"I wish dirt, sand and gravel were infested", "always E infested silverfish>dirt ; always E infested silverfish>sand ; always E infested silverfish>gravel"}, {"I wish all stone was infested with creepers", "always E infested creeper>stone"}, {"I wish silverfish infested all the dirt", "always E infested silverfish>dirt"}, {"I wish slime blocks were infested with slimes", "always E infested slime>slime_block"}, {"I wish every block of dirt was infested", "always E infested silverfish>dirt"}, {"I wish all dirt blocks were infested", "always E infested silverfish>dirt"}, {"I wish all spruce logs in the world were infested with silverfish", "always E infested silverfish>spruce_log"}, {"I wish all spruce logs were invested with silver fish", "always E infested silverfish>spruce_log"}, {"I wish there was a silverfish infestation in the dirt", "always E infested silverfish>dirt"}, {"I wish all trees were infested with bees", "always E infested bee>#trees"}, {"I wish chests were infested with silverfish", "always E infested silverfish>chest"}, {"I wish this block was infested with silverfish", "always E infested silverfish>@look"}, {"I wish the block I'm standing on was infested", "always E infested silverfish>@under"}, {"I wish the block I'm looking at was infested with creepers", "always E infested creeper>@look"}, {"I wish all blocks were infested with silverfish", "always E infested silverfish"}, {"I wish everything was infested with silverfish", "always E infested silverfish"}, {"I wish all dirt spawned silverfish", "always E infested silverfish>dirt"}, {"I wish diamond ore spawned a creeper when I broke it", "always E infested creeper>diamond_ore"}, {"I wish every time I broke dirt a zombie spawned", "always E infested zombie>dirt"}, {"I wish breaking stone spawned silverfish", "always E infested silverfish>stone"}, {"I wish every log had a spider in it", "always E infested spider>#logs"}, {"I wish silverfish came out of dirt", "always E infested silverfish>dirt"}, {"I wish silverfish lived in all oak logs", "always E infested silverfish>oak_log"}, {"I wish there were silverfish in all the diamond ore", "always E infested silverfish>diamond_ore"}, {"I wish every spruce log I broke spawned a silverfish", "always E infested silverfish>spruce_log"}, {"I wish poppies were infested", "always E infested silverfish>poppy"}, {"I wish oak planks were full of silverfish", "always E infested silverfish>oak_planks"}, {"I wish obsidain was infested with silverfish", "always E infested silverfish>obsidian"}, {"I wish my house was infested with silverfish", "-"}, {"I wish the village was infested with zombies", "-"}, {"I wish villagers lived in glass houses", "-"}, {"I wish the water was full of dolphins", "-"}, {"I wish spawners spawned creepers", "-"}, {"I wish spruce logs weren't infested", "-"}, {"I wish a creeper spawned", "-"}, {"I wish sheep spawned on grass", "-"}, {"I wish I had a silverfish in a boat", "-"}, {"I wish I had 3 infested stone", "-"}, {"I wish cows were in every biome", "-"}, {"I wish I had infested stone", "-"}, {"I wish every block of dirt was gone", "-"},
            // Going places.
            {"i wish i was at 100 200", "now W go at:100,,200"}, {"I wish I was teleported to x 100 y 64 z -200", "now W go at:100,64,-200"}, {"I wish I was at minus 50, 70, minus 300", "now W go at:-50,70,-300"}, {"I wish I was at the coordinates 100,200,300", "now W go at:100,200,300"},
            {"I wish tyler was at 0 0", "now T go at:0,,0"}, {"I wish I was at 100 70 100 in the nether", "now W go at:100,70,100>the_nether"}, {"I wish I was 50 blocks higher", "now W go by:0,50,0"}, {"I wish I was 1000 blocks north", "now W go by:0,,-1000"}, {"I wish I was teleported 100 blocks up", "now W go by:0,100,0"},
            {"I wish I was in the sky", "now W go by:0,130,0"}, {"I wish I was underground", "now W go cave"}, {"I wish I was at bedrock", "now W go bedrock"}, {"I wish I was at the world border", "now W go border"}, {"I wish we were in a cave", "now E go cave"}, {"I wish I was in the desert", "now W go biome:desert"},
            {"I wish I was in a forest", "now W go biome:#forest"}, {"I wish I was in a cherry grove", "now W go biome:cherry_grove"}, {"I wish I was teleported to a mushroom island", "now W go biome:mushroom_fields"}, {"I wish I could find a jungle", "now W find biome:#jungle"}, {"I wish I was in a lush cave", "now W go biome:lush_caves"},
            {"I wish I was in the deep dark", "now W go biome:deep_dark"}, {"I wish I was in an ancient city", "now W go ancient_city"}, {"I wish I was teleported to the nearest ancient city", "now W go ancient_city"}, {"I wish I could find a bastion", "now W find bastion_remnant"}, {"I wish I was teleported to the nearest village", "now W go #village"},
            {"I wish I was in the nether", "-"}, {"I wish I was home", "-"}, {"I wish I was 10 times faster", "always W speed x10"},
            // Bodies.
            {"I wish I was a baby cow", "always W disguise cow>baby"}, {"I wish everyone was a chicken", "always E disguise chicken"}, {"I wish my friends were frogs", "always F disguise frog"}, {"I wish I turned into a bat", "always W disguise bat"}, {"I wish I was a giant spider", "always W size x4 ; always W disguise spider"},
            {"I wish I could turn tyler into a sheep", "always T disguise sheep"}, {"I wish I was the ender dragon", "always W disguise ender_dragon"}, {"I wish I wasn't a cow", "-"}, {"I wish I was at a creeper farm", "-"}, {"I wish I had a cow", "-"},
            {"I wish I had the flu", "always W ill diseases:flu"}, {"I wish tyler had cancer", "always T ill disabilities:cancer"}, {"I wish everyone was blind", "always E ill disabilities:blind"}, {"I wish I was afraid of spiders", "always W ill phobias:arachnophobia"}, {"I wish my friends had rabies", "always F ill diseases:rabies"},
            {"I wish I had one arm", "always W limb left_arm"}, {"I wish tyler lost his legs", "always T limb left_leg ; always T limb right_leg"}, {"I wish my right leg fell off", "always W limb right_leg"}, {"I wish I had my arms back", "now W cure limb:left_arm ; now W cure limb:right_arm"}, {"I wish I was cured", "now W cure all"},
            {"I wish everyone had schizophrenia", "always E ill disabilities:schizophrenia"}, {"I wish I was given asthma", "always W ill disabilities:asthma"}, {"I wish cancer didn't exist", "now E cure disabilities:cancer"}, {"I wish I had dwarfism", "always W ill disabilities:short"}, {"I wish i was cursed with blindness", "always W ill disabilities:blind"}, {"I wish I was healthy", "now W cure all"},
            {"I wish I had asthma", "always W ill disabilities:asthma"}, {"I wish I had no head", "always W limb head"}, {"I wish creepers were afraid of me", "-"}, {"I wish i gave tyler the plague", "always T ill diseases:plague"},
            {"I wish tyler had a broken leg", "always T limb left_leg"}, {"I wish my arm was broken", "always W limb left_arm"}, {"I wish my sword was broken", "-"}, {"I wish it was thundering", "always E thunder"}, {"I wish I had a beacon with all effects", "-"}, {"I wish I had a potion with every effect", "-"},
            // Effects.
            {"I wish I had speed 10", "always W effect speed x10"}, {"I wish I had haste 5 and strength 3", "always W effect haste x5 ; always W effect strength x3"}, {"I wish tyler had poison 2", "always T effect poison x2"}, {"I wish I had levitation", "always W effect levitation x1"},
            {"I wish all zombies had invisibility 1", "always E mob_effect zombie>invisibility x1"}, {"I wish I had regeneration", "always W effect regeneration x2"}, {"I wish I had a potion of strength", "-"}, {"I wish I had haste", "always W effect haste x2"},
            // Numbers.
            {"I wish I was 10 blocks tall", "always W size x5.55556"}, {"I wish I was twice as big", "always W size x2"}, {"I wish I was half my size", "always W size x0.5"}, {"I wish tyler was 5 times bigger", "always T size x5"}, {"I wish I had 1 heart", "always W attribute max_health x2"}, {"I wish everyone had half a heart", "always E attribute max_health x1"},
            {"I wish I had 10 more hearts", "always W attribute max_health x40"}, {"I wish zombies had 100 hearts", "always E mob_attribute zombie>max_health x200"}, {"I wish chickens were 10 times bigger", "always E mob_size chicken x10"}, {"I wish I could mine 100 times faster", "always W mining x100"},
            {"I wish spiders were 5 times faster", "always E mob_speed spider x5"}, {"I wish I did 1000 damage", "always W attribute attack_damage x1000"}, {"I wish I had a heart of the sea", "-"}, {"I wish I had 2 swords", "-"},
            // Attributes.
            {"I wish my step height was 10", "always W attribute step_height x10"}, {"I wish I had 100 attack damage", "always W attribute attack_damage x100"}, {"I wish there was no gravity", "always E attribute gravity x0 ; always E mob_attribute all>gravity x0"}, {"I wish I had no gravity", "always W attribute gravity x0"},
            {"I wish gravity was reversed", "always E attribute gravity x-0.03 ; always E mob_attribute all>gravity x-0.03"}, {"I wish my gravity was lower", "always W attribute gravity x0.02"}, {"I wish I had 100% knockback resistance", "always W attribute knockback_resistance x1"}, {"I wish I didn't take knockback", "always W attribute knockback_resistance x1"},
            {"I wish there was no attack cooldown", "always W attribute attack_speed x1024"}, {"I wish my attack speed was 1000", "always W attribute attack_speed x1000"}, {"I wish I could reach 20 blocks", "always W attribute block_interaction_range x20 ; always W attribute entity_interaction_range x20"},
            {"I wish I could hold my breath for 10 minutes", "always W attribute oxygen_bonus x39"}, {"I wish my scale was 5", "always W attribute scale x5"}, {"I wish I had max armor points", "always W attribute armor x30"}, {"I wish my armor toughness was 20", "always W attribute armor_toughness x20"},
            {"I wish zombies had 50 attack damage", "always E mob_attribute zombie>attack_damage x50"}, {"I wish I could walk up 3 blocks", "always W attribute step_height x3.1"}, {"I wish I sneaked at full speed", "always W attribute sneaking_speed x1"}, {"I wish my max health was 100", "always W attribute max_health x100"},
            {"I wish I could fall 50 blocks without dying", "always W attribute safe_fall_distance x51"}, {"I wish I had 10 golden hearts", "always W attribute max_absorption x20"}, {"I wish I had 10 golden apples", "-"}, {"I wish I had a knockback 255 stick", "-"}, {"I wish I had armor", "-"}, {"I wish I had 10 times more reach", "always W attribute block_interaction_range>times x10 ; always W attribute entity_interaction_range>times x10"},
            {"I wish I could jump 10 blocks", "*jump_strength"}, {"I wish I could jump 3 blocks high", "*jump_strength"}, {"I wish my hits sent people flying", "always W attribute attack_knockback x5"}, {"I wish the fall damage was 10 times higher", "always W attribute fall_damage_multiplier>times x10"},
            // Items.
            {"I wish I had every item in the game", "now W give_wish"}, {"I wish I had all the music discs", "now W give_wish"}, {"I wish I had a shulker box full of diamonds", "now W give_wish"}, {"I wish everyone had every sword", "now E give_wish"}, {"I wish I had an every positive potion effect", "*regeneration x1 ; "},
            {"I wish I had no items", "now W clear all"}, {"I wish tyler's inventory was empty", "now T clear all"}, {"I wish I lost my armor", "now W clear armor"}, {"I wish my chest was empty", "-"}, {"I wish I didn't lose my stuff when I die", "-"},
            // Structures.
            {"I wish there was a woodland mansion here", "now W build mansion"}, {"I wish I had a stronghold", "now W build stronghold"}, {"I wish a desert temple spawned", "now W build desert_pyramid"}, {"I wish there was an ocean monument in front of me", "now W build monument"}, {"I wish we lived in a mansion", "now W build mansion"},
            {"I wish there was an end city here", "now W build end_city"}, {"I wish there was a trial chamber here", "now W build trial_chambers"}, {"I wish there was a pillager outpost here", "now W build pillager_outpost"}, {"I wish there was a witch hut here", "now W build swamp_hut"}, {"I wish there was a nether portal here", "now W build nether_portal"},
            {"I wish there was an end portal here", "now W build end_portal"}, {"I wish there was a snowy village here", "now W build village_snowy"}, {"I wish a shipwreck appeared", "now W build shipwreck"}, {"I wish there was a jungle temple", "now W build jungle_pyramid"}, {"I wish we had a house", "-"},
            // Mobs.
            {"I wish there were 5 cows here", "now W horde cow x5"}, {"I wish there was a warden", "now W horde warden x1"}, {"I wish there were creepers everywhere", "now W horde creeper x12"}, {"I wish there was a creeper farm here", "-"}, {"I wish all mobs were babies", "always E mob_baby all"}, {"I wish baby zombies didn't exist", "always E mob_grown zombie"},
            {"I wish sheep were rainbow", "always E mob_color sheep>rainbow"}, {"I wish every sheep was light blue", "always E mob_color sheep>light_blue"}, {"I wish cows were upside down", "always E mob_flipped cow"}, {"I wish creepers were silent", "always E mob_silent creeper"}, {"I wish all skeletons were on fire", "always E mob_burns skeleton"},
            {"I wish all creepers turned into diamond blocks", "always E mob_block creeper>diamond_block"}, {"I wish cows were pigs", "-"}, {"I wish zombies were nice", "-"}, {"I wish cows dropped diamonds", "always E mob_drops cow>diamond x1"}, {"I wish chickens laid diamonds", "always E mob_lays chicken>diamond x1"},
            {"I wish every block dropped netherite", "always E block_drops all>netherite_ingot x1"}, {"I wish creepers dropped 10 TNT", "always E mob_drops creeper>tnt x10"}, {"I wish it rained cats", "now W raining cat x12 ; minute E raining cat x6"}, {"I wish it rained dripstone", "-"},
            // Leave these alone.
            {"I wish I had a pet parrot", "-"}, {"I wish my friends were nice", "-"}, {"I wish I was rich", "-"}, {"I wish my mom would let me stay up", "-"}, {"I wish I had a million dollars", "-"}, {"I wish the end portal was open", "-"}, {"I wish I was the best player", "-"}, {"I wish I was good at building", "-"},
            {"I wish my sword was better", "-"}, {"I wish I had a spider eye", "-"}, {"I wish I was on fire", "-"}, {"I wish villagers sold better stuff", "-"}, {"I wish I had more wishes", "-"}, {"I wish I was invisible", "-"}, {"I wish it was always night", "-"}, {"I wish I could fly", "-"}, {"I wish everything was normal", "-"},
            {"I wish there was no more rain", "-"}, {"I wish I had a horse", "-"}, {"I wish I never died", "-"}, {"I wish bread was better", "-"}, {"I wish the sun was out", "-"}, {"I wish I had 64 bread", "-"}, {"I wish it was a dream", "-"}, {"I wish pigs could fly", "-"}, {"I wish I was with tyler", "-"},
    };

    /** "All of this block was infested", for every block the game has. */
    @Test
    void everyBlockCanBeInfested() {
        List<String> bad = new java.util.ArrayList<>();
        int all = 0;
        for (var b : net.minecraft.registry.Registries.BLOCK) {
            String id = net.minecraft.registry.Registries.BLOCK.getId(b).getPath(), name = id.replace('_', ' ');
            // Nobody can break or hold these.
            if (b.asItem() == net.minecraft.item.Items.AIR || id.startsWith("infested_") || id.matches("water|lava|light|structure_void")) continue;
            for (String wish : List.of("I wish all " + name + " was infested with silverfish", "I wish " + name + "s were infested", "I wish every " + name + " had a creeper in it")) {
                all++;
                Wish w = Exact.read(new Wish(wish, "something_else", "", "", 0, "me", List.of()));
                String got = w == null ? "-" : w.rules().getFirst(), into = got.contains(">") ? got.substring(got.indexOf('>') + 1) : "";
                if (!got.contains(" infested ") || into.isEmpty() || !Things.sameBlock(into, id) || w.rules().size() != 1) bad.add(wish + " => " + got);
            }
        }
        System.out.println("@@ INFESTED: " + (all - bad.size()) + " of " + all);
        bad.stream().limit(60).forEach(x -> System.out.println("@@ X " + x));
        assertEquals(List.of(), bad);
    }

    @Test
    void readsWordForWord() {
        List<String> problems = new ArrayList<>();
        for (String[] s : SAID) {
            String got = read(s[0]);
            boolean ok = s[1].startsWith("*") ? got.contains(s[1].substring(1)) : got.equals(s[1]);
            if (!ok) problems.add(s[0] + " => " + got + "   WANTED " + s[1]);
        }
        System.out.println("@@ " + (SAID.length - problems.size()) + " of " + SAID.length + " read word for word");
        problems.forEach(p -> System.out.println("@@ WORDS " + p));
        assertEquals(List.of(), problems);
    }

    /** Words that name a game rule but are about something else. */
    @Test
    void gameRulesStayInTheirLane() {
        for (String s : List.of("I wish mob drops were diamonds", "I wish I didn't take fall damage", "I wish I could keep my inventory when I die", "I wish the random tick speed was 100", "I wish I had insomnia",
                "I wish pvp was a thing between me and tyler only", "I wish block drops were doubled", "I wish my spawn point was my bed")) assertFalse(read(s).contains("game_rule"), s + " => " + read(s));
    }

    private static void expect(List<String> problems, String text, String want) {
        String got = read(text);
        if (!(" ; " + got + " ; ").contains(want)) problems.add(text + " => " + got + "   WANTED " + want);
    }

    private static void done(String what, int tried, List<String> problems) {
        System.out.println("@@ " + what + ": " + (tried - problems.size()) + " of " + tried);
        problems.stream().limit(60).forEach(p -> System.out.println("@@ " + what + " " + p));
        assertEquals(0, problems.size(), what);
    }

    /** Every effect in the game, however it's asked for and for whoever. */
    @Test
    void everyEffect() {
        List<String> bad = new ArrayList<>();
        int n = 0;
        for (String id : Effects.all()) {
            String name = id.replace('_', ' ');
            String[][] ways = {{"I wish I had the " + name + " effect", "always W effect " + id + " x"}, {"I wish I had " + name + " 5", "always W effect " + id + " x5"}, {"I wish I had " + name + " level 200", "always W effect " + id + " x200"},
                    {"I wish I had " + name + " 255", "always W effect " + id + " x255"}, {"I wish tyler had " + name + " 3", "always T effect " + id + " x3"}, {"I wish everyone had the " + name + " effect", "always E effect " + id + " x"},
                    {"I wish my friends had " + name + " 2", "always F effect " + id + " x2"}, {"I wish all zombies had " + name + " 4", "always E mob_effect zombie>" + id + " x4"}, {"I wish I had infinite " + name + " 7", "always W effect " + id + " x7"},
                    {"I wish I had " + name + " 5 forever", "always W effect " + id + " x5"}, {"I wish I didn't have the " + name + " effect", "now W cure effect:" + id}, {"I wish I was given " + name + " 6", "always W effect " + id + " x6"}};
            for (String[] w : ways) {
                n++;
                // The attribute of the same name is what this effect raises, and mobs that glow just glow.
                if (id.equals("luck") && !w[0].contains("effect") || w[0].contains("zombies had glowing")) continue;
                expect(bad, w[0], w[1]);
            }
        }
        for (String s : List.of("I wish I had every positive effect", "I wish I had all the good potion effects", "I wish I had an every positive potion effect", "I wish I had every single positive status effect", "I wish I had all positive effects", "I wish I had every buff", "I wish I had all the beneficial effects")) {
            n++;
            String got = read(s);
            for (String id : Effects.all()) if (got.contains(" effect " + id + " ") != Effects.isGood(id)) bad.add(s + " is wrong about " + id);
        }
        for (String s : List.of("I wish tyler had every negative effect", "I wish tyler had all the bad potion effects", "I wish tyler got every debuff")) {
            n++;
            String got = read(s);
            for (String id : Effects.all()) if (got.contains("always T effect " + id + " ") == Effects.isGood(id)) bad.add(s + " is wrong about " + id);
        }
        for (String s : List.of("I wish I had every potion effect", "I wish I had all effects", "I wish I had every effect in the game", "I wish I had every single effect at level 10")) {
            n++;
            String got = read(s);
            for (String id : Effects.all()) if (!got.contains("always W effect " + id + " " + (s.contains("10") ? "x10" : "x1"))) bad.add(s + " is missing " + id);
        }
        done("EFFECTS", n, bad);
    }

    /** Every attribute in the game: exact, multiplied, more, less, for others and for mobs. */
    @Test
    void everyAttribute() {
        List<String> bad = new ArrayList<>();
        int n = 0;
        for (var a : net.minecraft.registry.Registries.ATTRIBUTE) {
            String id = net.minecraft.registry.Registries.ATTRIBUTE.getId(a).getPath(), name = id.replace('_', ' ');
            net.minecraft.entity.attribute.ClampedEntityAttribute c = (net.minecraft.entity.attribute.ClampedEntityAttribute) a;
            String five = Attributes.num(c.clamp(5)), third = Attributes.num(c.clamp(0.3));
            String[][] ways = {{"I wish my " + name + " attribute was 5", "always W attribute " + id + " x" + five}, {"I wish my " + id + " was set to 5", "always W attribute " + id + " x" + (id.equals("movement_speed") ? "5" : five)}, {"I wish my " + name + " was 0.3", "always W attribute " + id + " x" + third},
                    {"I wish everyone's " + name + " attribute was 5", "always E attribute " + id + " x" + five}, {"I wish tyler's " + name + " attribute was 5", "always T attribute " + id + " x" + five}, {"I wish all zombies had a " + name + " attribute of 5", "always E mob_attribute zombie>" + id + " x" + five},
                    {"I wish I had more " + name, "always W attribute " + id}, {"I wish my " + name + " was higher", "always W attribute " + id}, {"I wish my " + name + " was lower", "always W attribute " + id}, {"I wish I had max " + name, "always W attribute " + id}, {"I wish my " + name + " was 3 times higher", "always W attribute " + id},
                    {"I wish I had 5 " + name, "always W attribute " + id}};
            for (String[] w : ways) {
                n++;
                String got = read(w[0]);
                // "More armor" could be something to wear, and more luck is a wish of its own.
                if (id.equals("armor") && w[0].matches(".* had (?:more|max) armor") || id.equals("luck") && w[0].matches(".*(?:more|higher|lower|max).*")) continue;
                // Only mobs do anything with these.
                if (Set.of("follow_range", "tempt_range", "spawn_reinforcements").contains(id)) w[1] = w[1].contains("zombie") ? w[1] : w[1].replaceFirst("always [WTE] attribute ", "always E mob_attribute " + (id.startsWith("spawn") ? "zombie" : "all") + ">");
                if (!got.contains(w[1])) bad.add(w[0] + " => " + got + "   WANTED " + w[1]);
            }
        }
        done("ATTRIBUTES", n, bad);
    }

    /** Every disability, disease and phobia in the user's own mods, and every limb. */
    @Test
    void everyIllness() {
        List<String> bad = new ArrayList<>();
        int n = 0;
        for (String id : Ills.all()) {
            // Nobody has "short", they are it, and that's a size.
            if (id.equals("disabilities:short")) continue;
            String name = Ills.displayName(id).toLowerCase(java.util.Locale.ROOT);
            String[][] ways = {{"I wish I had " + name, "always W ill " + id}, {"I wish tyler had " + name, "always T ill " + id}, {"I wish everyone had " + name, "always E ill " + id}, {"I wish my friends had " + name, "always F ill " + id}, {"I wish I got " + name, "always W ill " + id},
                    {"I wish I gave tyler " + name, "always T ill " + id}, {"I wish I didn't have " + name, "now W cure " + id}, {"I wish my " + name + " was cured", "now W cure " + id}, {"I wish my " + name + " went away", "now W cure " + id}, {"I wish tyler didn't have " + name, "now T cure " + id}};
            for (String[] w : ways) {
                n++;
                expect(bad, w[0], w[1]);
            }
        }
        String[][] limbs = {{"I wish I had no legs", "left_leg", "right_leg"}, {"I wish I didn't have arms", "left_arm", "right_arm"}, {"I wish I lost my arms", "left_arm", "right_arm"}, {"I wish my arms fell off", "left_arm", "right_arm"}, {"I wish my left arm was gone", "left_arm"}, {"I wish I lost my right arm", "right_arm"},
                {"I wish I had no left leg", "left_leg"}, {"I wish I had no limbs", "left_arm", "right_arm", "left_leg", "right_leg"}, {"I wish I was armless", "left_arm", "right_arm"}, {"I wish I was headless", "head"}, {"I wish my head fell off", "head"}, {"I wish I didn't have a head", "head"}, {"I wish someone cut off my arms", "left_arm", "right_arm"}};
        for (String[] l : limbs) for (String[] who : new String[][]{{"I ", "my ", "W"}, {"tyler ", "tyler's ", "T"}, {"everyone ", "everyone's ", "E"}}) {
            n++;
            String said = l[0].replace("I wish I ", "I wish " + who[0]).replace(" my ", " " + (l[0].startsWith("I wish I ") && !who[2].equals("W") ? "their " : who[1]));
            for (int i = 1; i < l.length; i++) expect(bad, said, "always " + who[2] + " limb " + l[i]);
        }
        for (String s : List.of("I wish I had my legs back", "I wish my legs grew back", "I wish I had legs again")) {
            n++;
            expect(bad, s, "now W cure limb:left_leg");
        }
        done("ILLS", n, bad);
    }

    @Test
    void everyBiome() {
        List<String> bad = new ArrayList<>();
        int n = 0;
        for (String id : Biomes.all()) {
            String name = id.replace('_', ' '), exact = Set.of("ocean", "forest", "jungle", "savanna", "taiga", "swamp", "river", "beach", "badlands").contains(id) ? "#" + id : id;
            String[][] ways = {{"I wish I was in a " + name, "now W go biome:" + exact}, {"I wish I was in the " + name + " biome", "now W go biome:" + exact}, {"I wish I was teleported to a " + name + " biome", "now W go biome:" + exact}, {"I wish we were in a " + name, "now E go biome:" + exact},
                    {"I wish I could find a " + name + " biome", "now W find biome:" + exact}, {"I wish I knew where a " + name + " biome was", "now W find biome:" + exact}, {"I wish the " + name + " biome didn't exist", "always E biome_gone " + exact}, {"I wish the " + name + " biome disappeared", "always E biome_gone " + exact},
                    {"I wish all " + name + " biomes were gone", "always E biome_gone " + exact}, {"I wish there was no " + name + " biome", "always E biome_gone " + exact}};
            for (String[] w : ways) {
                n++;
                expect(bad, w[0], w[1]);
            }
        }
        done("BIOMES", n, bad);
    }

    @Test
    void everyStructure() {
        List<String> bad = new ArrayList<>();
        int n = 0;
        for (String id : new java.util.LinkedHashSet<>(Structures.all())) {
            String name = NAMES.getOrDefault(id, id.replace("#", "").replaceFirst("^(village|mineshaft|ocean_ruin|shipwreck)_(\\w+)$", "$2_$1").replaceFirst("ruin$", "ruins").replace('_', ' '));
            String a = "aeiou".indexOf(name.charAt(0)) >= 0 ? "an " : "a ";
            String[][] ways = {{"I wish there was " + a + name + " here", "now W build " + id}, {"I wish " + a + name + " spawned", "now W build " + id}, {"I wish I had " + a + name, "now W build " + id}, {"I wish there was another " + name + " here", "now W build " + id}, {"I wish " + a + name + " appeared in front of me", "now W build " + id},
                    {"I wish I was in " + a + name, "now W go " + id}, {"I wish I was teleported to the nearest " + name, "now W go " + id}, {"I wish we were at the " + name, "now E go " + id}, {"I wish I could find " + a + name, "now W find " + id}, {"I wish I knew where the nearest " + name + " is", "now W find " + id},
                    {"I wish the " + name + " was gone", "always E structure_gone " + id}};
            for (String[] w : ways) {
                if (id.endsWith("portal") && !w[1].contains("build")) continue;
                n++;
                expect(bad, w[0], w[1]);
            }
        }
        done("STRUCTURES", n, bad);
    }

    private static final java.util.Map<String, String> NAMES = java.util.Map.of("monument", "ocean monument", "swamp_hut", "witch hut", "mansion", "woodland mansion", "desert_pyramid", "desert temple", "jungle_pyramid", "jungle temple", "fortress", "nether fortress", "buried_treasure", "buried treasure", "nether_fossil", "nether fossil");

    /** Ordinary names are players and not things. */
    @Test
    void knowsPlayers() {
        List<String> bad = new ArrayList<>();
        List<String> all = List.of("tyler", "max", "alex", "sam", "jake", "emma", "olivia", "noah", "liam", "ethan", "mason", "logan", "lucas", "jack", "ryan", "luke", "dylan", "caleb", "connor", "evan", "ben", "josh", "matt", "nick", "chris", "mike", "dave", "john", "james", "will", "tom", "adam", "aaron", "ella", "mia", "zoe", "lily", "grace", "chloe", "ava",
                "suitedduck", "oddsense_", "dream", "technoblade", "xx_slayer_xx", "steve123", "carson", "hunter", "cooper", "parker", "peter", "marcus", "simon", "oscar", "felix", "victor", "bella", "ruby", "jade", "amber", "sandy", "brick", "ash", "cody", "blake", "chase", "cole", "colin");
        for (String p : all) {
            // These are things in the game too, so they stay things.
            if (Set.of("brick", "amber", "jade").contains(p)) continue;
            expect(bad, "I wish " + p + " was a pig", "always T disguise pig");
            expect(bad, "I wish " + p + " had cancer", "always T ill disabilities:cancer");
            expect(bad, "I wish " + p + " had 1 heart", "always T attribute max_health x2");
        }
        done("PLAYERS", all.size() * 3, bad);
    }

    @Test
    void readsAmounts() {
        List<String> bad = new ArrayList<>();
        Object[][] all = {{"I wish I had a stack of diamonds", 64L}, {"I wish I had 2 stacks of dirt", 128L}, {"I wish I had half a stack of iron", 32L}, {"I wish I had 5k diamonds", 5000L}, {"I wish I had 3 million gold blocks", 3000000L}, {"I wish I had a dozen eggs", 12L}, {"I wish I had 1,000,000 diamonds", 1000000L},
                {"I wish I had ten thousand diamonds", 10000L}, {"I wish for a thousand emeralds", 1000L}, {"I wish I had 100 stacks of tnt", 6400L}, {"I wish I had 2 dozen apples", 24L}, {"I wish I had one hundred and fifty torches", 150L}, {"I wish I had 64 steak", 64L}, 
                {"I wish 5,000 creepers spawned", 5000L}, {"I wish twenty five pigs spawned", 25L}, {"I wish I had 10000 dogs", 10000L}, {"I wish I had a stack and a half of coal", 96L}, {"I wish I had a million diamonds", 1000000L}, {"I wish I had a diamond", 0L}};
        for (Object[] a : all) {
            long got = Numbers.amount(Wish.tidy((String) a[0]), 0, 64);
            if (got != (Long) a[1] && !((Long) a[1] == 0 && got == 1)) bad.add(a[0] + " => " + got + "   WANTED " + a[1]);
        }
        done("AMOUNTS", all.length, bad);
    }
}
