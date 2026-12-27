(require '[clojure.edn :as edn] '[clojure.string :as str])
(let [[data dest] *command-line-args*
      source (:cards (edn/read-string (slurp data)))
      names (into {} (map (juxt :set_code :setname)) source)
      cards (->> source
                 (mapcat (fn [c] (cons c (map #(merge c %) (:previous-versions c)))))
                 (filter #(re-matches #"02\d{3}" (:code %)))
                 (sort-by :code))
      faction (fn [c] (case (:faction c)
                        "Neutral" (str "neutral-" (str/lower-case (:side c)))
                        "Weyland Consortium" "weyland-consortium"
                        (str/lower-case (:faction c))))]
  (assert (= 120 (count (distinct (map :code cards)))))
  (assert (= 6 (count (distinct (map :set_code cards)))))
  (doseq [c cards]
    (let [row [(:code c) (:title c) (faction c) (str/lower-case (:type c))
               (:cost c 0) (:factioncost c 0) 3 (:set_code c)
               (str/lower-case (:side c)) (:subtype c "") (:agendapoints c 0)
               (:minimumdecksize c 0) (:influencelimit c 0) (:deck-limit c 3) (:strength c 0)
               (get names (:set_code c))]]
      (assert (every? some? row) (str row))
      (spit dest (str (str/join "\t" row) "\n") :append true))))
