# Pack de ressources Dulia (vanilla, sans ItemsAdder)

Pack serveur pour Minecraft 26.3 (`min_format` 97, `max_format` 99 dans `pack.mcmeta`).
Tout est sous le namespace `dulia`, sauf les sprites de la bossbar rose et verte, qui remplacent
`minecraft:gui/sprites/boss_bar/*` comme avant.

Les sources sont dans `dulia-pack/` (la racine du pack : `pack.mcmeta` et `assets/`). Elles sont versionnées avec le
code qui les utilise : une PR qui ajoute un son ou une texture modifie les deux ensemble. Le test
`PackConsistencyTest` vérifie que chaque identifiant `dulia:…` écrit dans le code existe dans le pack et que chaque
fichier cité par `sounds.json` et par les polices est bien présent.

Pour servir le pack, il faut le zipper avec `pack.mcmeta` à la racine du zip, puis le déclarer dans
`server.properties` (`resource-pack`, `resource-pack-sha1`). Le zip n'est pas dans le dépôt.

## Correspondance des clés : ItemsAdder → dulia

| Ancien (code Celestia) | Nouveau | Utilisé par |
|---|---|---|
| police `celestia:countdown` (3, 2, 1, 0=GO) | `dulia:countdown` | CountdownCelestia |
| police `champi:bitmap` (3, 2, 1, 0) | `dulia:countdown_classic` | Countdown |
| bossbar rose/verte | inchangé (`minecraft:gui/sprites/boss_bar/pink_*`, `green_*`) | BossBarVegetal (Woolbow) |

Le placeholder `%img_bossbar_overlay%` n'est plus utilisé par le code, il n'est pas repris.

## Ballons (modèles 3D)

Objets `dulia:woolbow.balloon_<couleur>` (composant `item_model`), à afficher avec une entité
`ItemDisplay` (+ une entité `Interaction` si on veut une hitbox).
Couleurs : `white`, `green`, `blue`, `gold` (commande RESOURCES.md), plus les 8 anciennes :
`black`, `gray`, `light_gray`, `lime`, `orange`, `purple`, `red`, `yellow`.
Le modèle Blockbench d'origine est repris tel quel. `green`, `blue` et `gold` sont des recolorations de la laine blanche.

## Commande RESOURCES.md : état dans le pack

Toutes les clés existent déjà, avec un contenu provisoire, pour que le code puisse s'en servir tout de suite.
Pour livrer un vrai asset, il suffit de remplacer le fichier au même chemin.

- **Police `dulia:hud`** (`assets/dulia/font/hud.json`, PNG dans `textures/font/hud/`) : images
  provisoires (croix, check, flèche, cadenas, jauge, vignettes de roue en couleur unie 64×64 (une couleur par épreuve, version validée pour l'instant),
  logo texte) ; livrés : `fade.black` (ton `black_bg.png` d'ItemsAdder), `icon.cross` et `icon.check` (128×128, affichés en `height` 9), les 10 `wheel.*` en couleur unie et `wheel.frame` (cadre doré classique 64×64, provisoire). Caractères :

| Clé | Caractère |
|---|---|
| `fade.black` | `\uE000` |
| `icon.cross` | `\uE001` |
| `icon.check` | `\uE002` |
| `wheel.infection` | `\uE003` |
| `wheel.woolbow` | `\uE004` |
| `wheel.escalier` | `\uE005` |
| `wheel.chrono` | `\uE006` |
| `wheel.bon_bloc` | `\uE007` |
| `wheel.couloir` | `\uE008` |
| `wheel.tir_reflexe` | `\uE009` |
| `wheel.coffres` | `\uE00A` |
| `wheel.trouve_bloc` | `\uE00B` |
| `wheel.sumo` | `\uE00C` |
| `wheel.frame` | `\uE00D` |
| `wheel.arrow` | `\uE00E` |
| `logo.intrus` | `\uE00F` |
| `icon.lock` | `\uE010` |
| `icon.unlock` | `\uE011` |
| `icon.bar_empty` | `\uE012` |
| `icon.bar_full` | `\uE013` |
| `presenter.quiet` | `\uE014` |
| `presenter.talk1` | `\uE015` |
| `presenter.talk2` | `\uE016` |
| `presenter.talk3` | `\uE017` |

  Les images du présentateur (127×256 : le jeu centre une image sur sa largeur réelle, jusqu'à la dernière colonne non transparente, donc l'image est rognée à gauche pour que le centre du personnage tombe au milieu de l'écran, et la dernière colonne touche le bord droit) sont affichées dans la barre d'action : `height` 192, `ascent` 151, ce qui pose
  leur bas juste au-dessus de la barre d'objets. Pour les monter ou les descendre, changer `ascent` dans `hud.json`
  (plus grand = plus haut) ; pour les agrandir, changer `height` (et `ascent` du même écart).

  Le provider `space` (espaces négatifs) reste à ajouter dans `hud.json` par le plugin.
- **Objets** : `dulia:ready_off` / `ready_on` → béton rouge/vert vanilla, `dulia:start_game` → étoile
  du Nether, `dulia:escalier.choice_1/3/5` → textures 16×16 provisoires avec le chiffre.
- **Sons** : les sons hérités des anciens packs Celestia et Champi (musiques, `sfx/*`, éclatement de ballon) ont été retirés, sauf ceux du Sumo (`sumo.shrink`, `sumo.kill`, `music.glitching_through_the_sky`). Il ne reste que les sons livrés par Léo (`epreuve/*`), `ready.on` → `sfx/checkpoint` (passage en « prêt »), `bonbloc.fall` → `sfx/death` (joueur éliminé) et `fade.whoosh` → `sfx/teleport` (le son de téléportation de Léo, `55853__sergenious__teleport.ogg`). Les autres clés pointent vers un son vanilla (entrée `"type": "event"`). Les sons attendus et leur repli vanilla sont listés dans `RESOURCES.md`. Pour livrer un son : déposer l'`.ogg` sous `assets/dulia/sounds/…` et changer l'entrée dans `sounds.json`.

## Catégories sonores (lang)

Le plugin joue tous ses sons dans la catégorie `WEATHER`, renommée dans le pack « Effets sonores » (fr_fr) / « Sound effects » (en_us). La catégorie `HOSTILE` est réservée à la future musique : « Musique custom » / « Custom music ». Fichiers : `assets/minecraft/lang/fr_fr.json` et `en_us.json` (clés `soundCategory.weather` et `soundCategory.hostile`).
