from pathlib import Path
import sys
repo, out = map(Path, sys.argv[1:])
def read(file):
    return (repo/file).read_text()
setup = read('headless/setup.clj')
play = read('headless/play.clj').split('(defn monotime')[0]
game = read('practice/game.clj').replace('(load-file (file "rivals.clj"))',read('practice/rivals.clj'))
duel = read('practice/duel.clj')
duel = duel[:duel.index(';; One-time')] + duel[duel.index('(defn pair-priority'):duel.index('(defn load-pair')]
duel = duel.replace('(load-file (file "runner-bot.clj"))',read('practice/runner-bot.clj'))
recovery = read('practice/recovery.clj')
move = recovery[recovery.index('(defn make-move'):recovery.index('(defn events-for')]
(out/'src/arena.clj').write_text('\n'.join([setup,play,game,
    '(defn deal-selected [cfg] (deal (:deck cfg) (:corp cfg) (:seed cfg)))',duel,move,Path('offline.clj').read_text()]))
