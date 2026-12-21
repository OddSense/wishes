# Compact source for the twists. Each line: kinds | flags | line | rule ; rule ...
# touch/mine/pickup/kill: 'into' is the one thing they wait for (touch W hurt>pink_tulip)
# Every twist has to be about the wish it belongs to. There is no list of twists for any wish, on purpose.
# flags: place = only when a place was named, dry = not for lava or water, item = the block can be held, tnt = only for TNT, friend = only with somebody else online, free = costs the wisher nothing, cheap = hands out more of the item (neither goes with strong or valuable wishes)
# rule = when who act thing>into xamount.   who: W wisher, F friends, E everyone, R one random friend, T the one named
import json,sys
SRC=r'''
get_item|cheap|That's all there is now|always W drops_only {item}
get_item||Every monster wants {items} now|always E coveted {item}
get_item||{Items} hatch now|pickup E spawn {monster}>{item} x1
get_item|free|Those were the last {items}|always F item_becomes {item}>{junk}
get_item|cheap|It won't stop|{action} W give {item} x4
get_item|stolen,free|Paid for by {friend}|now R take_best ; minute R take
get_item||The last owner wants it back|night W spawn {monster} x3
get_item|food|The only thing on the menu|always W only_eat {item}
get_item|cube,cheap|Plenty to go around|always E block_becomes {common}>{item}
get_item||It only looks light|always W speed x0.6 ; always W jump x0.6
get_item||Paid for in hearts|always W hearts x0.5
get_item||It was only a loan|minute W take
get_item||Somebody else was holding it|night W spawn vindicator x3
get_animal||It was pregnant|{action} W spawn {mob} x1
get_animal||Fully grown|always E mob_size {mob} x4
get_animal||It invited friends|always E mob_becomes {animal}>{mob}
get_animal||Very protective|always F mob_hostile {mob}
get_animal||Best not to pet it|always E mob_explodes {mob}
get_building||The last owners come home at night|night W spawn {monster} x5
get_building||Rent is due every minute|minute W take
get_building||Nobody wakes up in there|sleep E scatter x200
get_building||It came with a family|open E spawn vindicator x1
get_building||Too haunted to sleep in|always E no_sleep ; night W spawn vex x3
get_xp||Plenty more to learn from|kill E respawn_bigger
get_xp||Worth a lot of XP now|always W hunted
get_xp||All that knowledge is heavy|now W grow x1.6 ; always W speed x0.7
get_xp||Talking uses it up|chat W lose_xp x3
more_wishes||Everything counts as a wish now|always W all_wishes
more_wishes||Friends make them now|always F all_wishes
more_wishes||Every word costs something|chat W take
undo||That's {friend}'s problem now|now R pass_on
undo||Back to the beginning|now E to_spawn
undo||Let go of everything|now W drop_all
undo||It kept some XP|now W lose_xp x5
undo||Woke up somewhere else|now W scatter x300
remove_mob||The {animals} took the job|always E mob_acts_like {animal}>{mob}
remove_mob||There must always be a {mob}|always W acts_like {mob}
remove_mob||Nothing was keeping the {monsters} small|always E mob_size {monster} x2 ; always E mob_speed {monster} x1.5
remove_mob||They're all {monsters} now|always E mob_becomes {mob}>{monster}
remove_mob|instead|Nobody will ever see one again|always E mob_invisible {mob}
remove_block||It was holding the rest together|always E block_becomes {common}>air
remove_block|cheap,item|The {blocks} needed somewhere to go|now W fill {block}
remove_block|cheap,item|It's raining {blocks} now|minute E pour {block}>20 x24
remove_block||Everything living in it moved out|mine E spawn silverfish x1
remove_place||Everything in there moved here|night E spawn {place_mob} x3
remove_place||The {animals} came from there|always E mob_becomes {animal}>{place_mob}
player_dies||Death has the address now|always W hunted
player_dies||{friend} knows who did it|always T damage x2 ; minute T summon_to_wisher
for_friend||Fair is fair|now W copy
for_friend||{friend} knows who did it|minute T summon_to_wisher ; always T damage x2
for_friend||{friend} gets the next wish|always T all_wishes
for_friend||It had to come from somewhere|always W hearts x0.5
for_friend||They come as a pair now|minute E swap
player_dies||Now everyone feels it|always E link_damage
player_dies|friend|Still around, just harder to see|always T invisible ; always T damage x2
player_dies||Came back to say thanks|minute T summon_to_wisher
kill_boss||Everyone dies in one hit now|always E hearts x0.05
kill_boss||The {animals} are the boss now|always E mob_health {animal} x20 ; always E mob_hostile {animal}
kill_boss||Here it comes|now W spawn {mob} x1
kill_boss||All that health went somewhere|always E mob_health all x4
never_die||Nothing dies anymore|always E mob_immortal all
never_die||There's just less left each time|death W shrink x0.8
never_die||Somebody still has to|death W kill_friend ; death W drop_all
never_die||Death keeps missing|death W scatter x300
never_die||Everything wants to try|always W hunted
more_health||The donors want them back|always F hearts x0.3 ; night W spawn {monster} x4
more_health||They had to fit somewhere|always W size x2.5
more_health||Heavy hearted|always W speed x0.55
more_health||Hearts for everything|always E mob_health all x3
never_hungry||No mouth, no hunger|always W cant_eat
never_hungry||The {animals} are hungry instead|always E mob_hostile {animal}
never_hungry||Friends are hungry enough for two|always F hungry x8 ; minute F rob
never_hungry||Running on empty|always W damage x0.4
fly||The ground holds a grudge|always W ground_hurts
fly||Light as a feather|always W hearts x0.3
fly||Wings can't hold anything|jump W drop_hand
fly||The sky was already taken|night E spawn phantom x4
fly||Too close to the sun|always W sun_burns
no_fall_damage||The ground gives it right back|land W launch x1.5
no_fall_damage|free|{friend} feels it instead|land W hurt_friend x6
no_fall_damage||Falling got faster|always W gravity x4
no_fall_damage||The ground isn't as lucky|land W explode x3
breathe_water||Air is the problem now|always W fish
breathe_water||The {animals} wanted in too|always E mob_becomes {animal}>drowned
breathe_water||Breathing it was never the problem|always W water_burns
fireproof||Water does it now|always W water_burns
fireproof||Still on fire|always W fire_steps
fireproof||Now it comes from the sky|minute W lightning
fireproof||It moved on to friends|always F sun_burns
fast||So is everything else|always E mob_speed all x2
fast||Burns a lot of fuel|always W hungry x10
fast||Wearing down with every step|walk W shrink x0.99
fast||Something to run from|always W hunted
fast||That's just friction|always W fire_steps
strong||So does everything that dies|kill E respawn_bigger
strong||Nothing survives that grip|always W fragile_tools
strong||No holding back|attack W explode x2.5
strong||Too strong for doors|always W breaks_used
mine_fast||Everything breaks now|always W floor_breaks
mine_fast||Woke something up|mine W spawn {monster} x1
mine_fast||The pickaxes break faster too|always W fragile_tools
mine_fast||Quick work, cheap parts|always W drops_only {junk}
jump_high||Watch the landing|land W explode x2
jump_high||No stopping now|land W launch x1.2
jump_high||Friends come along|jump W launch_friends x1.2
jump_high||Friends gave theirs up|always F jump x0.3
bigger||Still growing|eat W grow x1.12
bigger||So is everything else|always E mob_size all x2
bigger||Friends gave theirs up|always F size x0.4
bigger||Too heavy for the floor|always W floor_breaks
smaller||Still shrinking|hurt W shrink x0.92
smaller||Everything else looks huge|always E mob_size all x2.5
smaller||The hearts shrank too|always W hearts x0.3
smaller||Friends got the rest|always F size x2.5
invisible||So is everything else|always E mob_invisible all
invisible||Gone from chat too|always W muted
invisible||Invisible eyes don't work|always W blind_dark ; always W blind_day
invisible||Somebody has to be seen|always F glowing ; always F hunted
see_dark||The dark sees back|always W hunted
see_dark||Too bright out here|always W blind_day
see_dark||Friends gave theirs up|always F blind_dark
lucky||Lightning is luck too|minute W lightning
lucky||Every chest is a surprise|open E spawn {monster} x1
lucky||All of friends' luck|always F drops_none ; minute F rob
lucky||Things keep turning up|minute W anvil
always_day||The night shift works days now|minute E spawn {monster} x3 ; always E mob_sunproof
always_day||Somebody left the sun on|always E sun_burns
always_day||Dried everything up|always E block_becomes water>air
always_day||No more bedtime|always E no_sleep ; minute W spawn phantom x1
always_night||Beds hate the dark|sleep E explode x4
always_night||They grow in the dark|always E mob_size all x1.8
always_night||Friends can't see a thing|always F blind_dark
always_night||The {animals} came out|always E mob_hostile {animal}
no_rain||Took the rest of the water too|always E block_becomes water>air
no_rain||It's raining {animals} now|minute E raining {animal} x3
no_rain||Something heavier instead|minute E anvil
no_rain||No clouds, no shade|always E sun_burns
rain||Every drop is loaded|rain E lightning
rain||Mostly acid|always E water_burns
rain||{Animals} and dogs|minute E raining {animal} x3
mobs_friendly|free|Friends get twice the attention|always F hunted
mobs_friendly||They won't leave|always W mob_follows {mob}
mobs_friendly||The {animals} are jealous|always E mob_hostile {animal}
mobs_friendly||Too friendly|always W mob_follows {mob} ; always E mob_size {mob} x2
friends_behave||They'll never leave|always F tether
friends_behave|stolen|Everyone's things go to {me} now|minute W rob
friends_behave||Nobody steals if nothing opens|always E no_containers
friends_behave||The {animals} learned how|always E mob_steals {animal}
teleport|before|The luggage stayed|now W drop_all
teleport||Everyone's here|now W summon_friends
teleport||Can't sit still|hurt W scatter x200
teleport||Nobody wakes up here|sleep W scatter x500
more_storage||Somebody already lives in there|open W spawn {monster} x1
more_storage||Now carry it|always W speed x0.6
more_storage||Bottomless|minute W take
keep_items||Kept the spot too|always W respawn_here
keep_items||Friends can't hold onto anything|hurt F drop_hand
keep_items||Everything else gets left behind|hurt W shrink x0.95
tools_never_break||Built to last, not to work|always W mining x0.35
tools_never_break||The stone fights back|mine W spawn silverfish x1
tools_never_break||Nobody mentioned armor|hurt W break_armor
easier||Took the strength too|always W damage x0.3
easier||Nothing worth winning|always W drops_only {junk}
easier||Weaker, so there are more|always E mob_health all x0.4 ; minute E spawn {monster} x4
become_mob||No hands|always W no_containers
become_mob||{friend} is getting hungry|always F hungry x6 ; always F only_eat {mob_meat}
become_mob||The family is coming|hurt W spawn {mob} x2
become_mob||The wolves noticed|night W spawn wolf_angry x3
love||They'll never leave|always F tether
love||Monsters count too|always W hunted
love||Nobody can stand to be apart|minute E swap
hurt_me||Every {act} does it now|{action} W {again}
hurt_me||Once a minute from now on|minute W {again}
hurt_me||Everyone gets a turn|minute E {again}
hurt_me||Every night too|night W {again}
hurt_me||Some hearts never grew back|always W hearts x0.5
spawn_mob||More {mobs} every night|night W spawn {mob} x8
spawn_mob||They sent the fast ones|always E mob_speed {mob} x1.8
spawn_mob||They sent the big ones|always E mob_size {mob} x2.5
spawn_mob||Good luck seeing them|always E mob_invisible {mob}
spawn_mob||They take a lot of killing|always E mob_health {mob} x5
spawn_mob||{friend} gets {mobs} too|now F horde {mob} x20
spawn_mob||Every {act} spawns more {mobs}|{action} W spawn {mob} x1
new_look|friend|Friends changed too|always F look woman
new_look||The golems think it's a stranger|always E mob_hostile iron_golem
new_look||The wolves think it's a stranger|night W spawn wolf_angry x3
new_look||The old body is still around|night W spawn zombie x4
new_look||New clothes cost money|minute W take
spawn_mob||Dead {mobs} come back bigger|kill E respawn_bigger {mob}>{mob}
spawn_mob||{Animals} turn into {mobs} now|always E mob_becomes {animal}>{mob}
spawn_thing||Every {act} drops more {drops}|{action} W pour {drop}>10 x3
spawn_thing||More {drops} once a minute|minute W pour {drop}>15 x8
spawn_thing||{Drops} for everyone|minute E pour {drop}>15 x5
spawn_thing||A lot more {drops} every night|night W pour {drop}>20 x60
spawn_thing|tnt|The {animals} are full of TNT|always E mob_explodes {animal}
spawn_thing|tnt|{Commons} turned into TNT too|always E block_becomes {common}>tnt
spawn_thing|tnt|Every block mined sets one off|mine W explode x2
change_mob||The {animals} are next|now W also {animal}
change_mob||The {monsters} are next|now W also {monster}
change_mob||{Mobs} come at night now|night W spawn {mob} x5
change_mob||The {mobs} know who asked|always W mob_hostile {mob}
change_mob||Every dead one brings two more|kill E spawn {mob}>{mob} x2
change_mob||All the {mobs} moved in here|now W horde {mob} x20
change_mob||Every {act} spawns more {mobs}|{action} W spawn {mob} x1
change_block||{Commons} too|always E block_becomes {common}>{into}
change_block||Never touch the {intos}|touch W explode >{into} x2
change_block||Careful with the {intos}|touch W hurt >{into} x3
change_block||No stepping on the {intos}|touch W launch >{into} x1.5
change_block||Something lives in the {intos}|touch E spawn silverfish>{into} x1
change_block|dry|{Intos} with every step|always W trail {into}
change_block|cheap,item|Nothing to eat but {intos}|always W item_becomes #food>{into}
change_block|cheap,item|Every block drops {intos} now|always W drops_only {into}
change_block|cheap,item|The {blocks} needed somewhere to go|now W fill {block}
find|place|Somebody saw where it is|open E spawn vindicator x1
find|place|The villagers don't like visitors|always E mob_becomes villager>vindicator
find||Something else was looking for it|mine W spawn {monster} x1
find||Now find the way back|now W scatter x400
find||Everything else is hard to find now|always W blind_dark
get_effect||The {monsters} got it too|always E mob_effect {monster}>{effect} x2
get_effect||Burns a lot of energy|always W hungry x40
get_effect||It feeds on XP|minute W lose_xp x2
get_effect||Everything can smell it|always W hunted
get_effect||Comes with side effects|always W effect {side} x1
get_attribute||The {monsters} got it too|always E mob_attribute {monster}>{attribute} {value}
get_attribute||It came out of the hearts|always W hearts x0.5
get_attribute||It runs on XP|minute W lose_xp x2
get_attribute||Works up an appetite|always W hungry x40
get_attribute||Everything noticed|always W hunted
change_area||It happens again every night|night W {area}
change_area||Opening chests does it too|open W area {into}>around x4
change_area||It was holding the rest together|always E block_becomes {common}>air
change_area||Something was living in it|night W spawn {monster} x5
change_area||The rest is falling apart too|always W floor_breaks
remove_biome||The {animals} lost their home|always E mob_hostile {animal}
remove_biome||It was holding the rest together|always E block_becomes {common}>air
remove_biome||Everything living there moved out|night E spawn {monster} x4
clear_items||The hotbar empties every night|night W clear hotbar
clear_items||Nothing stays in those hands|minute W drop_hand
clear_items||The thieves came back for more|always E mob_steals {monster}
infest||The food has them too|eat E spawn {mob} x2
infest||The chests have them too|open E spawn {mob} x3
infest||The big ones live deeper|always E mob_size {mob} x3
infest||They ate everything in the blocks|always W drops_none
change_time||Time is money|minute W take
change_time||Clocks charge by the minute|minute W lose_xp x2
change_time||Getting older hurts|minute W hurt x4
change_time||Monsters work by the clock|minute W spawn {monster} x2
get_ill|friend|It's contagious|always F ill {ill}
get_ill||It brought a friend|always W ill {another}
get_ill||The doctor takes payment every minute|minute W take
get_ill||Everything can smell weakness|always W hunted
lose_limb||One wasn't enough|always W limb {another}
lose_limb||Phantom pain|minute W hurt x3
lose_limb||The wolves smelled it|night W spawn wolf_angry x4
lose_limb||It came back for its owner|night W spawn zombie x4
lose_limb|friend|Friends lost theirs too|always F limb {limb}
cure|friend|It had to go somewhere|always R {lost}
cure||The medicine has side effects|always W effect {side} x1
cure||The doctor takes payment every minute|minute W take
normal_size||Everything else looks huge now|always E mob_size all x2
normal_size||All that growing took energy|always W hungry x40
change_drops||It came out of somebody's pocket|minute W take
change_drops||Something else falls out too|mine E spawn silverfish x1
change_drops||Every monster wants some|always W hunted
no_wishes||The words cost something too|chat W take
no_wishes||The monsters have time now|night W spawn {monster} x4
'''
out=[]
for l in SRC.strip().split("\n"):
    k,f,s,r=l.split("|",3); out.append({"for":k,"flags":[x for x in f.split(",") if x],"say":s,"do":[x.strip() for x in r.split(";")]})
    assert not any(c in s for c in "—–;"), s
json.dump(out,open(sys.argv[1],"w"),indent=1,ensure_ascii=False); print(len(out),"twists,",len({o['for'] for o in out}),"kinds")
