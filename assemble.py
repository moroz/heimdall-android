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
parser=parser.replace("Core or Creation and Control","Core, Genesis or Creation and Control").replace("Use 45–100 cards.", 'Use " (:minimum_deck_size ident) "–100 cards.')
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
# Expansion 2. Append-only. Saved games use these array positions.
def remix(side,index,name,identity,plan,remove,add):
    deck=lists[side][index]["cards"].copy()
    for delta,changes in [(-1,remove),(1,add)]:
        for entry in changes.split():
            code,qty=entry.split(":")
            deck[code]=deck.get(code,0)+delta*int(qty)
            assert 0<=deck[code]<=3, (name,code)
    lists[side].append(dict(name=name,identity=identity,plan=plan,
                            cards={k:v for k,v in deck.items() if v}))

remix("runners",0,"The Professor · Toolbox","03029",
      "Tutor one-off programs with Self-modifying Code. Use Datasucker to make Mimic and Yog.0 reach stronger ice.",
      "01021:3 01035:2 01037:2 01046:1 01042:1 03048:1",
      "01007:1 01008:1 01009:1 01010:1 01011:1 01012:1 01014:1 01027:1 01028:1 03047:1")
remix("runners",0,"Kit · Cloak and Dagger","03028",
      "Break the first ice with a decoder. Keep a stealth credit for Dagger when a sentry waits deeper in the server.",
      "01046:1 01035:2 01049:2 03054:1 01021:1",
      "03041:3 03042:2 01043:1 01007:1")
remix("runners",0,"Kate · R&D lock","01033",
      "Build counters on Medium, then play The Maker’s Eye to see multiple cards in a single breach.",
      "01021:3 01035:2 01046:1 01037:2 01049:1",
      "01010:2 01008:3 01011:2 01007:1 01043:1")
remix("runners",3,"Gabriel · Siphon loop","01017",
      "Run HQ early. Reuse Account Siphon with Same Old Thing, and clear tags before the Corp retaliates.",
      "01010:1 01014:1 01025:1 01042:1 01034:2 01049:2",
      "01018:1 01024:2 01030:1 01007:2 03054:1 01043:1")
remix("runners",5,"Noise · Ice demolition","01001",
      "Install Parasite and lower ice strength with Datasucker. Recur viruses and check Archives before the Corp purges.",
      "01021:3 01003:2 01051:1 01004:1 01053:1",
      "01007:2 01015:2 01008:1 03038:3")
remix("runners",0,"Exile · Pawnshop","03030",
      "Sell depleted resources to Aesop. Use Clone Chip and Scavenge to turn heap installs into extra draws.",
      "01021:3 01035:2 01037:2 01049:2 01046:1",
      "01047:2 03038:1 03034:2 01012:2 01011:1 01007:1 01053:1")
remix("corps",0,"NEXT Design · Fortress","03003",
      "Use the identity’s opening install to guard a central early. Layer barriers around the scoring remote.",
      "01090:2 01103:3 03016:2 03015:1",
      "03026:3 03027:2 01061:2 01064:1")
remix("corps",4,"Jinteki · Neural barrage","01067",
      "Combine cheap net damage with Neural EMP. Keep four credits available for Snare! whenever possible.",
      "01064:2 01103:3 01083:1 03014:2 01098:1",
      "01072:1 01075:3 01076:1 01069:1 01079:1 01078:1 01071:1")
remix("corps",5,"NBN · Tag and bag","01080",
      "Use tags from Breaking News or SEA Source to threaten Scorched Earth. Save enough money to finish the turn.",
      "01059:2 01064:2 01103:3 01098:1 03014:1",
      "01099:3 01088:3 01086:1 01082:1 01083:1")
remix("corps",6,"Weyland · Big ice","01093",
      "Score Hostile Takeover to fund rezzes and feed Archer. Use Priority Requisition to bring a large barrier online.",
      "01086:2 01099:2 01112:2 01064:2 01083:2",
      "01102:3 01101:2 01056:3 01104:1 01090:1")
remix("corps",7,"HB · Brain damage","01054",
      "Score Sentinel Defense Program first, then punish late runs with Viktor, Heimdall and Cerebral Overwriter.",
      "01070:2 01098:3 01090:2 01059:3 01092:1 01064:2",
      "03009:3 03019:3 03015:2 03016:2 03017:2 01063:1")
remix("corps",4,"Jinteki · False fronts","01067",
      "Build several remotes and bluff with Junebug. Save Nisei counters to stop a run after the Runner spends credits.",
      "01064:2 01103:3 01083:1 03014:2 01098:1",
      "01069:1 03009:2 01057:2 01071:2 01075:2")

# Genesis. Keep previous positions stable for replay.
remix("runners",3,"Andromeda · HQ pressure","02083",
      "Start with nine cards. Install HQ Interface, run HQ, then use Emergency Shutdown to derez expensive ice.",
      "01034:2 01049:2 01025:1","02043:3 02085:2")
remix("runners",0,"Chaos Theory · Compact rig","02046",
      "Use the 40-card minimum and extra memory. Install R&D Interface before running R&D to see more cards.",
      "01021:3 01035:2 01037:2 01049:2","02107:2 02087:2")
remix("corps",0,"HB · Stronger bioroids","02010",
      "Defend your scoring remote with Eli. Bioroids gain one strength, so layers get expensive quickly.",
      "01103:3 03007:2","02110:3 02051:2")
remix("corps",4,"Jinteki · Central toll","02031",
      "Protect every central. The Runner has to run one before attacking a remote. Keep credits for ambushes.",
      "01107:2 01068:1","02032:2 02014:1")

(out/'assets/input.json').write_text(json.dumps(lists,ensure_ascii=False))
