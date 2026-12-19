import sys; import os; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import nbtread
d=nbtread.load(sys.argv[1]); pal=d['palette']; sx,sy,sz=d['size']
g={}
for b in d['blocks']:
    x,y,z=b['pos']; g[(x,y,z)]=pal[b['state']]['Name'].split(':')[1]
for y in range(min(sy,int(sys.argv[2]) if len(sys.argv)>2 else 3)):
    print('--- y',y)
    for z in range(sz):
        print(' '.join((g.get((x,y,z),'.')[:5]).ljust(5) for x in range(sx)))
