#!/usr/bin/env python3
"""Read-only NBT summary for player persistence verification."""
import gzip, struct, io, json, hashlib, sys
from pathlib import Path
def read_nbt(path):
    stream=io.BytesIO(gzip.decompress(Path(path).read_bytes()))
    def number(fmt):
        return struct.unpack(">"+fmt,stream.read(struct.calcsize(">"+fmt)))[0]
    def string():
        return stream.read(number("H")).decode("utf-8",errors="replace")
    def tag(t):
        if t in (1,2,3,4,5,6): return number({1:"b",2:"h",3:"i",4:"q",5:"f",6:"d"}[t])
        if t==7: return list(stream.read(number("i")))
        if t==8: return string()
        if t==9:
            subtype=number("B"); return [tag(subtype) for _ in range(number("i"))]
        if t==10:
            result={}
            while True:
                subtype=number("B")
                if not subtype: return result
                key=string(); result[key]=tag(subtype)
        if t in (11,12): return [number("i" if t==11 else "q") for _ in range(number("i"))]
        raise ValueError("Unknown tag "+str(t))
    root=number("B"); string()
    return tag(root)
if __name__=="__main__":
    for name in sys.argv[1:]:
        path=Path(name); data=read_nbt(path)
        keys=("Pos","Dimension","XpLevel","XpP","XpTotal","Inventory","EnderItems","SelectedItemSlot")
        selected={k:data.get(k) for k in keys}
        print(json.dumps({"file":str(path),"mtime_ns":path.stat().st_mtime_ns,"size":path.stat().st_size,"state_sha256":hashlib.sha256(json.dumps(selected,sort_keys=True).encode()).hexdigest(),"Pos":data.get("Pos"),"Dimension":data.get("Dimension"),"XpLevel":data.get("XpLevel"),"XpTotal":data.get("XpTotal"),"inventory_stacks":len(data.get("Inventory",[])),"inventory_sha256":hashlib.sha256(json.dumps(data.get("Inventory",[]),sort_keys=True).encode()).hexdigest()},ensure_ascii=True))
