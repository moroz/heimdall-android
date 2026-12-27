from pathlib import Path
import sys
repo, out = map(Path, sys.argv[1:])
def read(file):
    return (repo/file).read_text()
setup = read('headless/setup.clj')
play = read('headless/play.clj').split('(defn monotime')[0]
game = read('practice/game.clj').replace('(load-file (file "rivals.clj"))',read('practice/rivals.clj'))
# Let the HB player exploit a three-advance agenda in hand with Biotic Labor.
game = game.replace('(and shield (empty? ice)', '''(and (nil? agenda) pending (= 3 (:advancementcost pending)) (= 3 click)
            (>= credit 7) (named hand "Biotic Labor")) (play (named hand "Biotic Labor"))
   (and (nil? agenda) pending (= 3 (:advancementcost pending)) (>= click 4) (>= credit 3)) (play pending dest)
   (and shield (empty? ice)''').replace('["Ice Wall" "Enigma" "Wall of Static" "Viktor 1.0" "Tollbooth"','["Ice Wall" "Enigma" "Wall of Static" "Viktor 1.0" "Rototurret" "Tollbooth"')
duel = read('practice/duel.clj')
duel = duel[:duel.index(';; One-time')] + duel[duel.index('(defn pair-priority'):duel.index('(defn load-pair')]
duel = duel.replace('(load-file (file "runner-bot.clj"))',read('practice/runner-bot.clj'))
recovery = read('practice/recovery.clj')
move = recovery[recovery.index('(defn make-move'):recovery.index('(defn events-for')]
library=read('practice/library.clj')
parser=library[library.index('(defn require-input'):library.index('(defn deck-info')]
(out/'src/arena.clj').write_text('\n'.join([setup,play,game,
    '(defn deal-selected [cfg] (deal (:deck cfg) (:corp cfg) (:seed cfg)))',duel,move,parser,Path('offline.clj').read_text()]))

# Preserve previous preset positions so updated installs can replay SQLite games.
import json
lists=json.loads(read('practice/input.json'))
def variant(side,index,name,identity,**updates):
    base=lists[side][index]
    cards={**base["cards"],**updates}
    lists[side].append(dict(name=name,identity=identity,cards={k:n for k,n in cards.items() if n}))
variant("runners",0,"Kit · Toolbox","03028",**{"01049":1,"01043":2,"01041":1})
variant("runners",0,"Exile · Recursion","03030",**{"01035":0,"03034":3,"01049":2,"03038":3})
lists["corps"].append({"name":"HB · Biotic Labor & Snare!","identity":"01054","cards":{
    "01055":3,"03005":3,"03007":2,"03023":3,"03004":1,
    "01056":3,"01109":3,"01057":2,"01070":2,"01110":3,"01059":3,"01098":3,"01058":2,
    "01092":1,"01111":3,"01063":2,"01090":2,"01113":3,"01064":2,"01062":3}})
variant("corps",7,"Custom Biotics · Taxing ice","03002",**{"01070":0,"01090":3,"01064":3})
variant("corps",0,"Cerebral Imaging · Wotan","03001",**{"03016":0,"01064":2})
(out/'assets/input.json').write_text(json.dumps(lists,ensure_ascii=False))
