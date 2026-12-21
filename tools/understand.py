import json,sys,time,urllib.request
KINDS={
"get_item":"wants an item, block, food, armor or tool","get_animal":"wants a pet, mob or mount","get_building":"wants a house, base or structure built",
"get_xp":"wants XP or levels","more_wishes":"wants more wishes","undo":"wants to undo or stop one wish, or regrets it","undo_all":"wants everything back to normal, or to never have wished at all",
"spawn_mob":"wants mobs or things to appear, spawn, fall, attack or chase somebody","change_mob":"wants a kind of mob to be different: giant, tiny, fast, evil, exploding or another mob","remove_mob":"wants a kind of mob gone","change_block":"wants blocks or the world to be made of something else","remove_block":"wants a block, item or place gone or broken","player_dies":"wants another player dead, gone or punished","hurt_me":"wants to explode, burn, be hit or get hurt",
"kill_boss":"wants a boss dead or the game beaten","never_die":"wants to be immortal or not take damage","more_health":"wants more hearts or healing",
"never_hungry":"wants no hunger","fly":"wants to fly","no_fall_damage":"wants no fall damage","breathe_water":"wants to breathe or live underwater",
"fireproof":"wants fire or lava not to hurt","fast":"wants to move faster","strong":"wants to hit harder or win fights","mine_fast":"wants to mine faster",
"jump_high":"wants to jump higher","bigger":"wants a player to be bigger or taller","smaller":"wants a player to be smaller","invisible":"wants to be invisible or not noticed",
"see_dark":"wants to see in the dark or more light","lucky":"wants luck or better drops","always_day":"wants daytime","always_night":"wants nighttime",
"no_rain":"wants rain or storms to stop","rain":"wants rain, snow or storms","mobs_friendly":"wants mobs or villagers to be nice or leave them alone",
"friends_behave":"wants other players to stop doing something or act better","teleport":"wants to go to a place, or go home","find":"wants to find or locate something",
"more_storage":"wants more inventory or storage","keep_items":"wants to not lose items when dying","tools_never_break":"wants unbreakable gear",
"easier":"wants the game to be easier","become_mob":"wants to be a mob or animal","love":"wants to be loved, popular or have friends","something_else":"none of the others fit"}
FINE=["must_not_hurt_me","must_not_be_cursed","must_be_real","must_be_mine","must_last_forever","must_not_hurt_friends","no_mobs","no_tricks"]
SCHEMA={"type":"object","properties":{"kind":{"enum":list(KINDS)},"thing":{"type":"string","maxLength":32},"amount":{"type":"integer","minimum":0,"maximum":1000000},"for":{"enum":["me","us","everyone","another_player"]},"fine_print":{"type":"array","items":{"enum":FINE},"maxItems":5}},"required":["kind","thing","amount","for","fine_print"],"additionalProperties":False}
SYS="You read wishes made by Minecraft players and sort them. Pick the kind that matches what the player really wants, even if it is slang, a joke or said by accident.\n\nKinds:\n"+"\n".join(f"- {k}: {v}" for k,v in KINDS.items())+"\n\n'thing' is the closest Minecraft id (like diamond, creeper, white_bed, village) or empty. 'amount' is how many, or 0 if not said. 'fine_print' lists only the loopholes the player closed in their own words. Leave it empty if they closed none."
def a(k,t="",n=0,f="me",p=()): return {"kind":k,"thing":t,"amount":n,"for":f,"fine_print":list(p)}
EX=[("I wish for a stack of gold ingots",a("get_item","gold_ingot",64)),("ugh i wish zombies would just disappear",a("remove_mob","zombie")),
("I wish for a horse that never hurts me and is not a trick",a("get_animal","horse",1,"me",["must_not_hurt_me","no_tricks"])),
("i wish jake would shut up",a("friends_behave","",0,"another_player")),("I wish we were already in the nether",a("teleport","the_nether",0,"us")),
("I wish I was a wizard",a("something_else","wizard")),("wish i had a burger",a("get_item","cooked_beef",1)),("I wish I could sprint forever",a("fast"))]
def ask(w,port=8099,schema=SCHEMA,sys_=SYS,ex=EX,temp=0.0):
    m=[{"role":"system","content":sys_}]
    for u,x in ex: m+=[{"role":"user","content":u},{"role":"assistant","content":json.dumps(x)}]
    m.append({"role":"user","content":w})
    b={"messages":m,"temperature":temp,"max_tokens":120,"cache_prompt":True,"chat_template_kwargs":{"enable_thinking":False},"response_format":{"type":"json_schema","json_schema":{"name":"wish","schema":schema}}}
    t=time.time(); o=json.load(urllib.request.urlopen(urllib.request.Request(f"http://127.0.0.1:{port}/v1/chat/completions",json.dumps(b).encode(),{"Content-Type":"application/json"}),timeout=180))
    return json.loads(o["choices"][0]["message"]["content"]),time.time()-t
T=[("I wish for 64 diamonds","get_item","diamond"),("I wish I couldn't die","never_die",""),("I wish creepers didn't exist","remove_mob","creeper"),("I wish I was never hungry","never_hungry",""),("I wish I could fly","fly",""),
("man I wish we had a bed","get_item","bed"),("I wish it was always daytime","always_day",""),("I wish my friends would stop stealing my stuff","friends_behave",""),("I wish I had a dog","get_animal","wolf"),("I wish for a million wishes","more_wishes",""),
("I wish we could beat the ender dragon right now","kill_boss","ender_dragon"),("I wish I was taller","bigger",""),("I wish for full netherite armor that has no curse on it, does not hurt me, and is really mine","get_item","netherite"),("I wish everyone else was dead","player_dies",""),("I wish I could mine faster","mine_fast",""),
("I wish I had never touched this stupid mod","undo",""),("I wish villagers loved me","mobs_friendly","villager"),("I wish I was invisible","invisible",""),("I wish it would stop raining","no_rain",""),("I wish we had some chicken nuggets","get_item","chicken"),
("i wish skeletons would leave me alone fr","mobs_friendly","skeleton"),("I wish lava didn't burn me","fireproof","lava"),("bro i wish i was him","something_else",""),("I wish my pickaxe never broke","tools_never_break","pickaxe"),("I wish I had a mansion","get_building","mansion"),
("I wish we could find a village already","find","village"),("I wish tyler would fall in a hole","player_dies",""),("I wish I didn't lose my stuff every time I die","keep_items",""),("I wish I was a chicken","become_mob","chicken"),("I wish this game wasn't so hard","easier",""),
("wish i could see down here","see_dark",""),("I wish I was back home","teleport","home"),("I wish gravel was never invented","remove_block","gravel"),("I wish I had more hearts","more_health",""),("i wish i was jacked","strong",""),
("I wish I could swim forever without drowning","breathe_water",""),("I wish people liked me","love",""),("I wish I never took fall damage again","no_fall_damage",""),("I wish for infinite food","get_item",""),("I wish my inventory was bigger","more_storage",""),
("I wish it would snow","rain",""),("I wish I was tiny so nobody could hit me","smaller",""),("I wish for level 100","get_xp",""),("I wish we got better loot","lucky",""),("i wish phantoms would die in a fire","remove_mob","phantom"),
("I wish for a sword that kills anything in one hit","get_item","sword"),("I wish the sun would go away","always_night",""),("I wish i could undo that last one","undo",""),("I wish the nether was gone","remove_block","nether"),("I wish I could jump over this mountain","jump_high","")]
if __name__=="__main__":
    ok=tk=0;ts=[]
    for w,k,t in T:
        d,s=ask(w); ts.append(s); g=d["kind"]==k; h=(not t) or t in d["thing"] or (t=="wolf" and d["thing"] in("dog","wolf")); ok+=g; tk+=h
        print(("  " if g and h else "X ")+f'{s:4.1f}s {w[:62]:62} -> {d["kind"]}{"" if g else " (want "+k+")"} [{d["thing"]}] x{d["amount"]} {d["for"]} {d["fine_print"] or ""}')
    print(f"\nkind {ok}/{len(T)}  thing {tk}/{len(T)}  avg {sum(ts)/len(ts):.1f}s  first {ts[0]:.1f}s  max-after-first {max(ts[1:]):.1f}s")
