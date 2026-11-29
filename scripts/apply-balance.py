#!/usr/bin/env python3
"""Apply only the reviewed balance keys. Stop Minecraft and back up first."""
from pathlib import Path
import json,re,sys,subprocess
root=Path(__file__).resolve().parent.parent
check=subprocess.run(["docker","inspect","-f","{{.State.Running}}","minecraft_infra-minecraft-1"],capture_output=True,text=True)
if check.returncode or check.stdout.strip()!="false":
    raise SystemExit("Refusing: Minecraft must be stopped before applying balance.")
profile=json.loads((root/"modpack/server/balance-20261102.json").read_text())
m=root/"data/config/majruszsdifficulty.json"
a=root/"data/config/apotheosis/adventure.cfg"
data=json.loads(m.read_text())
feature=data["features"]["mobs_spawn_stronger"]
if not feature["is_enabled"]:raise SystemExit("mobs_spawn_stronger is disabled")
for key,value in profile["majrusz"].items():feature[key]=value
text=a.read_text()
settings=profile["apotheosis"]
for key in ("Boss Spawn Cooldown","Boss Auto-Aggro","Gem Boss Bonus"):
    value=settings[key]
    value=str(value).lower() if isinstance(value,bool) else str(value)
    pattern=r"(?m)^([ \t]*[IBS]:\""+re.escape(key)+r"\"=)[^\r\n]+$"
    text,count=re.subn(pattern,lambda match:match[1]+value,text)
    if count!=1:raise SystemExit("Unexpected Apotheosis key count: "+key)
for dimension,key in (("overworld","overworld_chance"),("the_nether","nether_chance"),("the_end","end_chance")):
    pattern=r"(?m)^([ \t]*minecraft:"+dimension+r"\|)[0-9.]+(\|[^\r\n]+)$"
    text,count=re.subn(pattern,lambda match:match[1]+str(settings[key])+match[2],text)
    if count!=1:raise SystemExit("Unexpected dimension count: "+dimension)
m.write_text(json.dumps(data,indent=2)+"\n")
a.write_text(text)
print("Applied reviewed Majrusz/Apotheosis balance keys.")
