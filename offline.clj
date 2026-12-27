;; One engine thread owns the live room. Only the player's projection crosses into Compose.
(defonce table (atom nil))

(defn open-game [as-corp runner corp seed]
  (let [cfg {:deck (if (string? runner) (json/parse-string runner) (int runner))
             :corp (if (string? corp) (json/parse-string corp) (int corp)) :seed (long seed) :version 0 :solo as-corp}]
    (if as-corp
      (pair-new "offline" cfg)
      (let [s (deal-selected cfg)]
        (swap! s assoc ::strategic true)
        (binding [*step-corp* true] (advance-bot s))
        (assoc cfg :s s)))))

(defn project [room]
  (let [bot (and (:solo room) (= :runner (:priority room)))
        view (if (:solo room) (get-in room [:views :corp]) (second (display (:s room))))]
    (json/generate-string
      (cond-> (assoc view :asCorp (:solo room) :version (:version room))
        bot (assoc :actions [{:id -1 :text "Next" :group "step"}])))))

;; The engine owns one active room. Bind its setup version for each move.
(def ^:dynamic *legacy-setup* false)
(defn begin [as-corp runner corp seed legacy]
  (binding [*legacy-setup* legacy]
  (let [room (assoc (open-game as-corp runner corp seed) :legacy legacy)
        result (project room)]
    (reset! table room)
    result)))

(defn act [index]
  (binding [*legacy-setup* (:legacy @table)]
    (let [room @table s (:s room) snapshot @s]
    (try
      (let [next (if (:solo room)
                   (pair-move room (if (= :runner (:priority room))
                     (runner-index (get-in room [:views :runner]) (:visited room #{}))
                     (int index)))
                   (let [item (nth (first (display s)) (int index))]
                     (binding [*step-corp* true] (make-move room item))
                     (update room :version inc)))
            result (project next)]
        (reset! table next)
        result)
      (catch Throwable t (reset! s snapshot) (throw t))))))

;; The upstream v1 node ID probes network interfaces on first use. These are
;; opaque event IDs, so generate them entirely locally on Android.
(alter-var-root #'clj-uuid/v1 (constantly random-uuid))

(defn import-text [s] (json/generate-string (parse-list s)))
(defn check-presets []
  (doseq [k (keys inventory)]
    (assert (= k (lookup-title (:title (card k)))) k)
    (assert (= k (:printing (compact (card k)))) k))
  (doseq [d (concat runners corps)]
    (parse-list (deck-text d)))
  true)

;; NEXT Design's final refill normally requires a separate identity button.
;; Resolve it once setup installs are complete on either seat.
(defn next-refill [s]
  (let [id (get-in @s [:corp :identity])]
    (when (and (not *legacy-setup*) (:fill-hq id) (not (prompt-owner s)))
      [:corp (activate id)])))

(alter-var-root #'automatic
  (fn [existing] (fn [s] (or (next-refill s) (existing s)))))
(alter-var-root #'settle-pair
  (fn [existing]
    (fn [s]
      (when-let [[role [cmd args]] (next-refill s)]
        (assert (main/handle-action s role cmd args)))
      (existing s))))

(defn opening-defense [s q]
  (let [choices (questions s q :corp)
        ice (filter #(= "select" (:cmd %)) choices)
        servers (get-in @s [:corp :servers])
        open (for [[k label] [[:rd "R&D"] [:hq "HQ"]]
                   :when (empty? (get-in servers [k :ices]))] label)
        dest (some (fn [label] (some #(when (= label (:text %)) %) choices))
                   (concat open ["New remote"]))
        op (or (first (sort-by #(get-in % [:args :card :cost] 0) ice)) dest (first choices))]
    (when op [(:cmd op) (:args op)])))

(alter-var-root #'rival-prompt
  (fn [existing]
    (fn [s q]
      (if (and (not *legacy-setup*) (= "NEXT Design: Guarding the Net" (get-in @s [:corp :identity :title]))
               (zero? (:turn @s)) (not= :mulligan (:prompt-type q)))
        (or (opening-defense s q) (existing s q))
        (existing s q)))))

;; The generic practice menu offers all servers. Replicating Perfection
;; restricts both human and bot Runners until a central run has been made.
(alter-var-root #'menu
  (fn [existing]
    (fn [s p]
      (let [ops (existing s p)]
        (if (and (= "Jinteki: Replicating Perfection" (get-in @s [:corp :identity :title]))
                 (some #(= "run" (:group %)) ops))
          (let [allowed (set (map server-name (game.core.runs/get-runnable-zones s)))]
            (filterv #(or (not= "run" (:group %)) (allowed (:text %))) ops))
          ops)))))
