;; attributes3270.clj — Field attributes, typed SFE pairs and local pallet.
;; PANEL-ATTRIBUTES.md
(ns esa390.attributes3270
  (:require [clojure.string :as s]))


(def ^{:static true :edit "2026-12-20"} colors
  "The 16 IBM names in the order X'F0' to X'FF'."
  ["NEUTRALBLACK" "BLUE" "RED" "PINK" "GREEN" "TURQ" "YELLOW" "NEUTRAL"
   "BLACK" "DEEPBLUE" "ORANGE" "PURPLE" "PALEGREEN" "PALETURQ" "GREY" "WHITE"])


(def ^{:static true :edit "2026-12-20"} rgb
  "Creates the 16 basic colors, the 6x6x6 cube and 24 grayscales."
  (vec (concat [0x061312 0x508aff 0xff5353 0xff78cc 0x51e588 0x49e5e9 0xffdf55 0xf2f7fa
                0x000000 0x1648c0 0xff9430 0xac60eb 0xabffc0 0xb9ffff 0x969da4 0xffffff]
               (for [r [0 95 135 175 215 255] g [0 95 135 175 215 255] b [0 95 135 175 215 255]]
                 (+ (* 65536 r) (* 256 g) b))
               (map #(* 65793 %) (range 8 239 10)))))


(def ^{:static true :edit "2026-12-20"} extended
  "Assigns each additional pallet space exactly one unique EXT name."
  (mapv #(str "EXT-" %) (s/split
    "BLACK MIDNIGHT NAVY COBALT ROYALBLUE BLUE
     DARKGREEN TEAL OCEAN SEABLUE AZURE DEEPSKY
     PINE SEAGREEN DARKCYAN LAGOON CERULEAN SKYBLUE
     EMERALD JADE MARINE TURQUOISE PACIFIC DODGERBLUE
     LIMEGREEN SPRINGGREEN MINTGREEN AQUAMARINE DARKTURQ SKY
     LIME NEONSPRING SPRING MINT AQUA CYAN
     MAROON INDIGO GRAPE PURPLE VIOLET ELECTRICVIOLET
     MOSS CHARCOAL SLATE SLATEBLUE IRIS CORNFLOWER
     FERN EUCALYPTUS STEEL STEELBLUE AIRBLUE LIGHTSKY
     MEADOW SEAWEED CADET CADETBLUE GLACIER MAYABLUE
     LEAF LIGHTSEA MEDIUMSEA PALETURQ TURQ LIGHTCYAN
     CHARTREUSE LIGHTGREEN PALESPRING LIGHTMINT PALEAQUA ICE
     DARKRED PLUM DARKMAGENTA DARKVIOLET DEEPPURPLE BLUEVIOLET
     BROWN ROSEWOOD MAUVE AMETHYST LAVENDERBLUE MEDIUMPURPLE
     OLIVE KHAKI DIMGREY BLUEGREY PERIWINKLE LIGHTSTEEL
     APPLE SAGE CELADON PEWTER FOG BABYBLUE
     GRASS PALEGREEN LIGHTSAGE SEAFOAM POWDERBLUE LIGHTSKYBLUE
     GREENYELLOW TEAGREEN HONEYDEW PALEMINT MINTCREAM PALECYAN
     FIREBRICK BURGUNDY BERRY MAGENTA PURPLEHEART ELECTRICPURPLE
     RUST INDIANRED RASPBERRY ORCHID MEDIUMORCHID LILAC
     OCHRE CAMEL DUSTYROSE HEATHER WISTERIA LAVENDER
     OLIVEGREEN DARKKHAKI SANDSTONE SILVER LAVENDERGREY LIGHTLAVENDER
     YELLOWGREEN PISTACHIO LIGHTMOSS AQUAMIST POWDER ICEBLUE
     PEAR LIGHTLIME LIGHTPISTACHIO PALEJADE CELADONMIST LIGHTAQUA
     CRIMSON RUBY DEEPPINK FUCHSIAROSE DARKFUCHSIA FUCHSIA
     CHOCOLATE TOMATO ROSE HOTPINK ORCHIDPINK HELIOTROPE
     AMBER TERRACOTTA SALMON BLUSH PLUMPINK LIGHTORCHID
     GOLDENROD TAN PEACH DUSTYPINK THISTLE PALERLILAC
     MUSTARD KHAKILIGHT WHEAT LINEN LIGHTGREY ALICEBLUE
     CITRON PALELIME PALEYELLOWGREEN VANILLAMINT HONEY FROST
     RED CHERRY ROSEPINK SHOCKINGPINK NEONPINK MAGENTABRIGHT
     ORANGERED CORALRED WATERMELON HOTROSE NEONROSE PINKVIOLET
     DARKORANGE CORAL LIGHTCORAL CANDY PINKORCHID LILACPINK
     ORANGE APRICOT LIGHTSALMON LIGHTROSE PINK PALEPINK
     GOLD LIGHTGOLD SAND PEACHPUFF MISTYROSE LAVENDERBLUSH
     YELLOW LEMON CANARY PALEYELLOW CREAM WHITE
     GREY-01 GREY-02 GREY-03 GREY-04 GREY-05 GREY-06
     GREY-07 GREY-08 GREY-09 GREY-10 GREY-11 GREY-12
     GREY-13 GREY-14 GREY-15 GREY-16 GREY-17 GREY-18
     GREY-19 GREY-20 GREY-21 GREY-22 GREY-23 GREY-24" #"\s+")))


(def ^{:static true :edit "2026-12-20"} palette-index
  "Solve symbolic extensions without confusion with IBM color values."
  (zipmap extended (range 16 256)))


(def ^{:static true :edit "2026-12-20"} properties
  "Assigns the named extensions to the terminal's attribute bytes."
  {65 ["HILITE" {240 "NORMAL" 241 "BLINK" 242 "REVERSE" 244 "USCORE"}]
   70 ["TRANSPARENCY" {240 "OR" 241 "XOR" 255 "OPAQUE"}]
   227 ["CAPS" {1 "ON" 2 "IN" 3 "OUT" 4 "OFF"}]})


(defn ^{:static true :edit "2026-12-20"} option
  "Determines the type and value of an ISPF-like field option."
  [flag]
  (let [[_ key arg] (re-matches #"([A-Z]+)\(([A-Z0-9-]+)\)" flag)
        n (when arg (parse-long arg))
        invalid #(throw (ex-info "Invalid panel attribute" {:flag flag}))]
    (case key
      ("COLOR" "BGCOLOR")
      (let [bg (= key "BGCOLOR")
            n (or n (palette-index arg))
            idx (.indexOf colors (get {"TURQUOISE" "TURQ" "GRAY" "GREY" "PALETURQUOISE" "PALETURQ"} arg arg))]
        (cond (and n (<= 0 n 255)) [(if bg 226 225) n]
              (>= idx 0) [(if bg 69 66) (+ 240 idx)]
              :else (invalid)))
      "OUTLINE" [194 (or ({"BOX" 15 "LEFT" 8 "OVER" 4 "RIGHT" 2 "UNDER" 1 "NONE" 0} arg)
                          (when (and n (<= 0 n 15)) n) (invalid))]
      "CHARSET" [67 (if (and n (<= 0 n 254)) n (invalid))]
      "VALIDATE" [193 (if (and n (<= 0 n 7)) n (invalid))]
      (or (some (fn [[k [label vals]]]
                  (when (= label key)
                    (some (fn [[b text]] (when (= arg text) [k b])) vals))) properties)
          (invalid)))))


(defn ^{:static true :edit "2026-12-20"} parse
  "Combines mandatory field bits and discards conflicting presentation specifications."
  [flags]
  (let [aliases {"BLINK" "HILITE(BLINK)" "REVERSE" "HILITE(REVERSE)" "USCORE" "HILITE(USCORE)"
                 "UNDERSCORE" "HILITE(USCORE)" "HILITE(UNDERSCORE)" "HILITE(USCORE)"}
        basic #{"-" "NUMERIC" "BRIGHT" "HIDDEN" "CURSOR" "MDT" "SKIP" "SELECTABLE" "PROTECTED" "UNPROT"
                "INTENS(LOW)" "INTENS(HIGH)" "INTENS(NON)" "TYPE(INPUT)" "TYPE(OUTPUT)"}
        bits {"REQUIRED" 2 "ENTRY" 2 "FILL" 4 "TRIGGER" 1}
        validation (reduce bit-or 0 (keep bits flags))
        pairs (map #(option (get aliases % %)) (remove #(or (basic %) (bits %)) flags))
        xa (into (sorted-map) pairs)]
    (when (or (not= (count xa) (count pairs)) (and (xa 66) (xa 225)) (and (xa 69) (xa 226))
              (and (pos? validation) (xa 193)))
      (throw (ex-info "Conflicting extended attributes" {})))
    (cond-> xa (pos? validation) (assoc 193 validation))))


(defn ^{:static true :edit "2026-12-20"} options
  "Re-establishes the canonical spelling of all supported extended fields."
  [xa]
  (for [[k v] (sort xa)]
    (let [[label vals] (properties k)
          key (or label ({66 "COLOR" 69 "BGCOLOR" 225 "COLOR" 226 "BGCOLOR"
                          67 "CHARSET" 193 "VALIDATE" 194 "OUTLINE"} k))
          value (cond vals (vals v) (#{66 69} k) (get colors (- v 240)) (and (#{225 226} k) (>= v 16)) (extended (- v 16)) :else v)]
      (when-not (and key value) (throw (ex-info "Unsupported attribute" {:type k :value v})))
      (str key "(" value ")"))))


(defn ^{:static true :edit "2026-12-20"} field-order
  "Writes SF for simple fields and SFE for fields with type-value pairs."
  [basic xa]
  (if (seq xa)
    (into [41 (inc (count xa)) 192 basic] (mapcat identity (sort xa)))
    [29 basic]))
