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

(defn begin [as-corp runner corp seed]
  (let [room (open-game as-corp runner corp seed)
        result (project room)]
    (reset! table room)
    result))

(defn act [index]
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
      (catch Throwable t (reset! s snapshot) (throw t)))))

;; The upstream v1 node ID probes network interfaces on first use. These are
;; opaque event IDs, so generate them entirely locally on Android.
(alter-var-root #'clj-uuid/v1 (constantly random-uuid))

(defn import-text [s] (json/generate-string (parse-list s)))
(defn check-presets []
  (doseq [d (concat runners corps)]
    (parse-list (deck-text d)))
  true)
