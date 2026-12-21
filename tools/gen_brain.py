# Writes the AI's instructions into the mod's resources, so the test here and the mod use the very same words.
import json,os,sys
sys.path.insert(0,os.path.dirname(os.path.abspath(__file__)))
import understand as u
out=sys.argv[1]
SCHEMA={"type":"array","prefixItems":[{"enum":list(u.KINDS)},{"type":"string","maxLength":32},{"type":"string","maxLength":32},{"type":"integer","minimum":0,"maximum":1000000},{"enum":["me","us","everyone","another_player"]},{"type":"array","items":{"enum":u.FINE},"maxItems":5}],"minItems":6,"maxItems":6}
SYS="You read wishes made by Minecraft players and sort them. Pick the kind that matches what the player really wants, even if it is slang, a joke or said by accident.\n\nKinds:\n"+"\n".join(f"- {k}: {v}" for k,v in u.KINDS.items())+"\n\nAnswer with a list: [kind, thing, closest, amount, for, fine_print]. 'thing' is what they named, in their own words. 'closest' is the real Minecraft id nearest to it, like diamond, creeper, white_bed or cooked_chicken. Both are empty if nothing was named. 'amount' is how many, or 0 if not said. 'fine_print' lists only the loopholes the player closed in their own words. Leave it empty if they closed none."
def a(k,t="",c="",n=0,f="me",p=()): return [k,t,c,n,f,list(p)]
EX=[("I wish for a stack of gold ingots",a("get_item","gold ingot","gold_ingot",64)),("ugh i wish zombies would just disappear",a("remove_mob","zombie","zombie")),
("I wish for a horse that never hurts me and is not a trick",a("get_animal","horse","horse",1,"me",["must_not_hurt_me","no_tricks"])),
("i wish jake would shut up",a("friends_behave","jake","",0,"another_player")),("I wish we were already in the nether",a("teleport","nether","the_nether",0,"us")),
("i wish spiders didnt hate me",a("mobs_friendly","spider","spider")),("I wish I was a wizard",a("something_else","wizard","blaze_rod")),("wish i had a burger",a("get_item","burger","cooked_beef",1)),
("man i wish i had somewhere to sit",a("get_item","chair","oak_stairs",1)),("I wish I could sprint forever",a("fast")),("I wish I was a little shorter",a("smaller")),("I wish the moon would come out",a("always_night")),
("i wish a bunch of slimes showed up",a("spawn_mob","slimes","slime")),("I wish bats were enormous",a("change_mob","bats","bat")),("i wish rabbits were evil",a("change_mob","rabbits","rabbit")),
("i wish all dirt was gold",a("change_block","gold","gold_block")),("I wish i got struck by lightning",a("hurt_me")),("i wish none of this ever happened",a("undo_all")),("I wish jake was super fast",a("fast","jake","",0,"another_player"))]
msgs=[{"role":"system","content":SYS}]
for w,x in EX: msgs+=[{"role":"user","content":w},{"role":"assistant","content":json.dumps(x,separators=(",",":"))}]
json.dump({"messages":msgs,"temperature":0.0,"max_tokens":140,"cache_prompt":True,"chat_template_kwargs":{"enable_thinking":False},"response_format":{"type":"json_schema","json_schema":{"name":"wish","schema":SCHEMA}}},open(out,"w"),indent=1)
