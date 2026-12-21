# Makes the spoken test sentences for WishTest.hearsSpeech (macOS only). Run it in an empty folder that has a wav/ folder.

import subprocess,random
from concurrent.futures import ThreadPoolExecutor
random.seed(7)
mobs="allay armadillo axolotl bat bee blaze bogged breeze camel cat cave_spider chicken cod copper_golem cow creaking creeper dolphin donkey drowned elder_guardian enderman endermite evoker fox frog ghast glow_squid goat guardian happy_ghast hoglin horse husk iron_golem llama magma_cube mooshroom ocelot panda parrot phantom pig piglin piglin_brute pillager polar_bear pufferfish rabbit ravager salmon sheep shulker silverfish skeleton slime sniffer snow_golem spider squid stray strider turtle vex villager vindicator warden witch wither wither_skeleton wolf zoglin zombie zombie_villager zombified_piglin nautilus parched".split()
def many(m):
    w=m.replace("_"," ")
    if w.endswith("man"): return w[:-3]+"men"
    if w in("cod","salmon","sheep","squid","glow squid","pufferfish","silverfish","drowned","bogged","creaking","parched"): return w
    if w.endswith("wolf"): return w[:-1]+"ves"
    if w.endswith("fox") or w.endswith("witch") or w.endswith("vex"): return w+"es"
    return w+"s"
things="netherite sword,netherite pickaxe,netherite axe,netherite helmet,netherite chestplate,netherite leggings,netherite boots,netherite ingot,diamond sword,diamond pickaxe,diamond,emerald,elytra,trident,mace,spear,bow,crossbow,shield,totem of undying,golden apple,enchanted golden apple,ender pearl,eye of ender,ender chest,shulker box,beacon,conduit,heart of the sea,nautilus shell,nether star,dragon egg,dragon head,wither skeleton skull,creeper head,blaze rod,breeze rod,ghast tear,firework rocket,end crystal,respawn anchor,lodestone,recovery compass,spyglass,saddle,name tag,lead,bucket of milk,lava bucket,water bucket,cookie,cake,steak,pumpkin pie,honey bottle,chorus fruit,heavy core,trial key,wind charge,crafting table,furnace,anvil,enchanting table,brewing stand,jukebox,note block,armor stand,bell,obsidian,crying obsidian,ancient debris,glowstone,redstone,lapis lazuli,amethyst shard,copper ingot,sponge,slime block,observer,piston,dispenser,hopper,sculk shrieker,end rod,purpur block,prismarine".split(",")
blocks="end stone,netherrack,deepslate,obsidian,bedrock,grass,sand,gravel,cobblestone,basalt,tuff,calcite,soul sand,glowstone,terracotta,ice,snow,oak logs,leaves,mycelium".split(",")
gear="sharpness 255 netherite sword,efficiency 10 pickaxe,protection 4 netherite chestplate,mending elytra,unbreaking 3 trident,fire aspect 2 diamond sword,looting 50 netherite sword,power 100 bow,wind burst 3 mace,density 5 mace,feather falling 255 netherite boots,fully enchanted diamond pickaxe,silk touch shovel,knockback 255 stick,thorns 3 chestplate,riptide 3 trident,unbreakable netherite axe".split(",")
def an(t): return t if t.split()[0] in("grass","obsidian") else ("an " if t[0] in "aeiou" else "a ")+t
L=[(f"I wish 10 {many(m)} spawned","mob") for m in mobs]+[(f"I wish I had {an(t)}","item") for t in things]+[(f"I wish all {b} was air","block") for b in blocks]+[(f"I wish I had {an(g)}","gear") for g in gear]
real=["I wish I had a diamond","I wish all end stone was water","I wish I was in the end","I wish the ender dragon died","I wish I was teleported to the ender dragon","I wish all flowers were tulips","I wish a meteor exploded the whole world","I wish I had 64 enchanted golden apples","I wish I beat the game",
"I wish 100 lit TNT spawned 100 blocks above me","I wish for tulips to be pink","I wish all red flowers were blue flowers instead","I wish I exploded","I wish everything was normal","I wish not everything was diamond","I wish fish were giant","I wish squids didn't exist","I wish a thousand creepers spawned on me","I wish I was small","I wish I could get wood",
"I wish I hadn't wished at all","I wish I didn't take fall damage","I wish I was invincible","I wish I had saturation","I wish I could sleep","I wish it would stop raining","I wish my friends were tiny","I wish I was a frog","I wish zombies liked me","I wish we had a village to live in",
"oh my god I just died again, I wish I had some armor","dude I really wish I could fly right now","okay so I wish that all the grass was gone. Anyway let's go mining","I wish [[slnc 1300]] I had a horse","I wish I had [[slnc 1300]] a netherite pickaxe","man I wish it was daytime okay let's go"]
L+=[(t,"real") for t in real]
chat=["hey what's up guys welcome back to another video","wait what is that thing over there","let's go get some iron and then head to the nether","no no no don't do that please","as you wish","there's a creeper right behind you","did you see what that wish just did to me","he keeps wishing for bad stuff","I need to find a village before it gets dark","this is the worst mod I have ever played","can you give me some of your food","best wishes to everybody watching","that's so funny I can't believe that just happened","we should build a house right here","I think I left my pickaxe at the base"]
L+=[(t,"chat") for t in chat]
V=["Samantha","Daniel","Karen"]; out=[]
def go(a):
    i,t,k,v,r=a; f=f"wav/{i}_{v}.wav"; subprocess.run(["say","-v",v,"-r",str(r),"-o",f,"--data-format=LEI16@48000",t],check=True); return f"{f}\t{k}\t"+__import__("re").sub(r"\s*\[\[.*?\]\]\s*"," ",t)
jobs=[(i,t,k,v,random.choice([175,195,215])) for i,(t,k) in enumerate(L) for v in V]
with ThreadPoolExecutor(6) as ex: out=list(ex.map(go,jobs))
open("list.tsv","w").write("\n".join(out)); print(len(out))
