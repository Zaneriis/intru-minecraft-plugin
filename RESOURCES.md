# Commande de ressources — pack du mode « L'intrus »

Ce fichier liste toutes les ressources que le plugin attend dans le pack de ressources serveur.
Chaque ligne donne la clé que le code utilisera, ce que je voudrais, où elle sert et sa priorité.
Tu peux ajouter les ressources petit à petit : tant qu'une ressource manque, le plugin utilise le
repli indiqué dans la colonne « En attendant ».

Statut : ⬜ à faire · 🟨 en cours · ✅ livré

## Conventions du pack

- **Namespace** : `dulia`. Tous les fichiers vont sous `assets/dulia/…`.
- **Version** : Minecraft 26.3 (mettre le `pack_format` de la 26.3 dans `pack.mcmeta`).
- **Police** : une seule police, `dulia:hud` (`assets/dulia/font/hud.json`), avec un provider `bitmap`
  par image. Le code affiche une image en écrivant son caractère dans cette police. Je fournis le
  fichier `hud.json` et les caractères ; toi, tu fournis les PNG.
- **Espaces négatifs** (pour placer les images de la roue côte à côte) : provider `space` dans la
  même police. Je l'écris moi-même, rien à dessiner.
- **Objets** : modèles d'objet `assets/dulia/items/<nom>.json`, appliqués par le composant
  `item_model` (`dulia:<nom>`). Textures dans `assets/dulia/textures/item/`.
- **Sons** : déclarés dans `assets/dulia/sounds.json`, fichiers `.ogg` mono dans
  `assets/dulia/sounds/`. Le code les joue par leur clé, par exemple `dulia:infection.heartbeat`.

Priorités : **Requis** = le rendu prévu par le doc n'existe pas sans ; **Souhaité** = un repli vanilla
existe mais il est moins bon ; **Optionnel** = bonus.

---

## 1. Commun à toute la partie

### Images de la police `dulia:hud`

| Statut | Clé | Ce que je voudrais | Utilisé pour | Priorité | En attendant |
|---|---|---|---|---|---|
| ⬜ | `fade.black` | PNG noir opaque uni, 256 × 256. Il sera étiré pour couvrir tout l'écran en titre (je règle `height` et `ascent` dans `hud.json`). | Fondu au noir de chaque téléportation (doc : Règles communes, Technique) | Requis | Effet Cécité + Obscurité, moins propre |
| ⬜ | `icon.cross` | Croix rouge, 16 × 16, fond transparent, lisible de loin | Au-dessus de la tête : « pas prêt » (étape 4) et « n'a pas voté » (étape 7) | Requis | Caractère `✖` rouge |
| ⬜ | `icon.check` | Check vert, 16 × 16, même style que la croix | Au-dessus de la tête : « prêt » et « a voté » | Requis | Caractère `✔` vert |
| ⬜ | `wheel.infection` | Vignette de l'épreuve, 64 × 64 environ, même style pour les 10 | Case de la roue des épreuves (étape 3) | Requis | Nom de l'épreuve en texte |
| ⬜ | `wheel.woolbow` | idem | idem | Requis | idem |
| ⬜ | `wheel.escalier` | idem (L'escalier de la minorité) | idem | Requis | idem |
| ⬜ | `wheel.chrono` | idem (Chrono caché) | idem | Requis | idem |
| ⬜ | `wheel.bon_bloc` | idem (Le bon bloc) | idem | Requis | idem |
| ⬜ | `wheel.couloir` | idem (Le couloir des portes) | idem | Requis | idem |
| ⬜ | `wheel.tir_reflexe` | idem (Tir réflexe) | idem | Requis | idem |
| ⬜ | `wheel.coffres` | idem (Les coffres de mémoire) | idem | Requis | idem |
| ⬜ | `wheel.trouve_bloc` | idem (Trouve ton bloc) | idem | Requis | idem |
| ⬜ | `wheel.sumo` | idem (Sumo) | idem | Requis | idem |
| ⬜ | `wheel.frame` | Cadre de case, même taille que les vignettes, centre transparent | Entoure les 3 cases de la roue | Optionnel | Pas de cadre |
| ⬜ | `wheel.arrow` | Flèche vers le haut, 16 × 16 | Sous-titre de la roue, sous la case du centre | Souhaité | Caractère `▲` |
| ⬜ | `logo.intrus` | Logo « L'intrus », environ 128 × 32 | Titre de la présentation du mode (étape 2) et de la fin de partie | Optionnel | Texte « L'intrus » |

### Objets

| Statut | Clé | Ce que je voudrais | Utilisé pour | Priorité | En attendant |
|---|---|---|---|---|---|
| ⬜ | `ready_off` | Bloc ou bouton rouge « Pas prêt » | Barre du joueur avant chaque épreuve (étape 4) | Optionnel | Béton rouge |
| ⬜ | `ready_on` | Même objet en vert « Prêt » | idem | Optionnel | Béton vert lime |
| ⬜ | `start_game` | Objet « Lancer la partie » de l'hôte | Étape 1 | Optionnel | Étoile du Nether |

### Sons

| Statut | Clé | Ce que je voudrais | Utilisé pour | Priorité | En attendant |
|---|---|---|---|---|---|
| ⬜ | `ready.off` | Clic discret de désactivation | Un joueur annule « prêt » | Optionnel | `ui.button.click` grave |
| ⬜ | `rules.sting` | Petit jingle d'annonce (1 à 2 s) | Annonce des règles avant la phase « prêt » | Optionnel | `block.note_block.bell` |
| ✅ | `bonbloc.announce` | Ping montant à l'annonce du bloc | Le bon bloc : annonce | Livré | `epreuve/ping_montant.ogg` |
| ✅ | `bonbloc.pop` | Pop descendant, joué avec le bruit de lave | Le bon bloc : le sol disparaît | Livré | `epreuve/pop_descendant.ogg` |
| ✅ | `bonbloc.notif` | Notification positive | Le bon bloc : 2 s après la disparition du sol | Livré | `epreuve/notif_positive.ogg` |
| ⬜ | `bonbloc.fall` | Son de chute | Le bon bloc : joueur éliminé | Optionnel | `sfx/death` (ancien son conservé) |
| ⬜ | `intrus.role` | Son discret et court (moins de 1 s), entendu par l'intrus seul | Tirage : « Tu es l'intrus » (étapes 2 et 9) | Souhaité | `block.amethyst_block.chime` |
| ⬜ | `wheel.tick` | Clic de roue de loterie très court | Chaque décalage de la roue (étape 3) | Souhaité | `ui.button.click` aigu |
| ⬜ | `wheel.stop` | Petit jingle d'arrêt (1 s) | Roue arrêtée sur l'épreuve choisie | Souhaité | `entity.player.levelup` |
| ⬜ | `fade.whoosh` | Souffle de transition (0,5 s) | Fondu au noir | Optionnel | Aucun son |
| ⬜ | `vote.call` | Appel « trouvez l'intrus » (1 à 2 s) | Annonce du vote, 3 s après l'arrivée (étape 7) | Souhaité | `block.bell.use` |
| ⬜ | `vote.cast` | Clic de vote | Chaque vote ou changement de vote | Optionnel | `block.note_block.hat` |
| ⬜ | `reveal.sting` | Coup de théâtre (1 à 2 s) | Révélation « L'intrus était : Pseudo » (étape 8) | Souhaité | `entity.elder_guardian.curse` |
| ⬜ | `points.transfer` | Bruit de pièces | Chaque transfert de points (étape 8) | Optionnel | `entity.experience_orb.pickup` |
| ⬜ | `game.victory` | Fanfare de fin (3 à 5 s) | Titre du gagnant (étape 10) | Souhaité | `ui.toast.challenge_complete` |

---

## 2. Par épreuve

Les épreuves non listées ici n'ont besoin d'aucune ressource : leur fiche n'utilise que des blocs,
entités et sons vanilla.

### Infection

| Statut | Clé | Ce que je voudrais | Utilisé pour | Priorité | En attendant |
|---|---|---|---|---|---|
| ⬜ | `infection.heartbeat` (son) | Un seul battement de cœur, court et sec. Le plugin le rejoue de plus en plus vite (toutes les 2 s, puis jusqu'à 0,4 s). C'est le fichier que le doc dit « fourni par Léo ». | 30 dernières secondes, pour tous | Requis | `entity.warden.heartbeat` |

### Woolbow

Les ballons sont de vrais objets 3D : ils passent par des modèles d'objet du pack, affichés par une
entité d'affichage d'objet (`ItemDisplay`) avec le composant `item_model`. Les clés sont à renommer
dans le namespace `dulia` (pas de reprise des clés Celestia ni Champi). Je n'ai pas encore vu les
modèles actuels : dis-moi comment ils sont nommés pour que je cale les clés ci-dessous dessus.

| Statut | Clé | Ce que je voudrais | Utilisé pour | Priorité | En attendant |
|---|---|---|---|---|---|
| ⬜ | `woolbow.balloon_white` (objet, modèle 3D) | Ballon blanc (1 point) | Ballons à abattre | Requis | Bloc de laine blanche |
| ⬜ | `woolbow.balloon_green` (objet, modèle 3D) | Ballon vert (3 points) | idem | Requis | Laine verte |
| ⬜ | `woolbow.balloon_blue` (objet, modèle 3D) | Ballon bleu (5 points) | idem | Requis | Laine bleue |
| ⬜ | `woolbow.balloon_gold` (objet, modèle 3D) | Ballon or (10 points) | idem | Requis | Bloc d'or |
| ⬜ | `woolbow.pop` (son) | Éclatement de ballon | Ballon touché, entendu de tous | Optionnel | `entity.puffer_fish.blow_out` |

La silhouette du pouvoir de l'intrus utilise ces mêmes modèles (même `item_model`, avec l'effet
lumineux), visible par lui seul.

### L'escalier de la minorité

| Statut | Clé | Ce que je voudrais | Utilisé pour | Priorité | En attendant |
|---|---|---|---|---|---|
| ⬜ | `escalier.choice_1` (objet) | Objet avec un gros « 1 » lisible | Barre de choix, clic droit pour choisir 1 | Requis | Tête de joueur à texture « 1 » (sans pack) |
| ⬜ | `escalier.choice_3` (objet) | Même style, « 3 » | idem | Requis | Tête « 3 » |
| ⬜ | `escalier.choice_5` (objet) | Même style, « 5 » | idem | Requis | Tête « 5 » |
| ⬜ | `escalier.drumroll` (son) | Roulement de tambour d'exactement 1 s | « Dépouillement… » à chaque tour | Souhaité | `block.note_block.snare` répété |

Le doc prévoit des têtes de joueur à texture personnalisée pour les chiffres. Avec un pack, des
modèles d'objet sont plus nets ; sans pack, je prends des têtes « 1 », « 3 » et « 5 » existantes.

### Chrono caché

| Statut | Clé | Ce que je voudrais | Utilisé pour | Priorité | En attendant |
|---|---|---|---|---|---|
| ⬜ | `chrono.second` (son) | Bip neutre et court | Chaque seconde de 0 à 4, pour tous | Optionnel | `block.note_block.pling` |
| ⬜ | `chrono.hidden` (son) | Son « mystère », différent du bip | Le chrono disparaît à 5 s | Souhaité | `block.note_block.didgeridoo` |
| ⬜ | `chrono.tick` (son) | Tic-tac d'horloge très discret | Pouvoir : entendu par l'intrus seul à chaque seconde | Souhaité | `block.note_block.hat` à faible volume |
| ⬜ | clic du bouton (vanilla, pas de clé du pack) | — | Le joueur appuie sur le bouton de sa cabine (lui seul) | — | `block.stone_button.click_on` joué directement |

Les boutons, les cabines et le panneau d'affichage sont des blocs posés par l'admin et une entité de texte : aucun autre asset à fournir. Pas de musique pour cette épreuve.

### Le bon bloc

| Statut | Clé | Ce que je voudrais | Utilisé pour | Priorité | En attendant |
|---|---|---|---|---|---|
| ⬜ | `bonbloc.tick` (son) | « Tic » de minuteur de bombe, très sec | Avant la disparition du sol, un tic par seconde, de l'annonce à la disparition | Optionnel | `block.note_block.hat` |

### Le couloir des portes

Rien : les animations (golem, enclume, piston, explosion) utilisent des entités et sons vanilla.

### Tir réflexe

| Statut | Clé | Ce que je voudrais | Utilisé pour | Priorité | En attendant |
|---|---|---|---|---|---|
| ✅ | `tir.warning` (son) | « Non » d'un villageois | Pouvoir : 0,2 s avant un villageois, pour l'intrus seul | Livré | vanilla `entity.villager.no`, joué directement (clé du pack retirée) |

### Les coffres de mémoire

Le code utilise les caractères `■` et `□` pour la jauge du crochetage (barre d'action) : les icônes `icon.lock`, `icon.unlock`, `icon.bar_empty` et `icon.bar_full` du pack ne servent pas ici. Musique : « Spot the Sneak », comme Le bon bloc.

| Statut | Clé | Ce que je voudrais | Utilisé pour | Priorité | En attendant |
|---|---|---|---|---|---|
| ⬜ | `coffres.unlock` (son) | Cliquetis de crochetage, court | Un joueur commence à crocheter un coffre (lui seul) | Optionnel | `block.chest.locked` |
| ⬜ | `coffres.open` (son) | Couvercle qui s'ouvre, avec un petit éclat | Le coffre s'ouvre et son contenu surgit (tous) | Optionnel | `block.chest.open` |
| ⬜ | `coffres.gain` (son) | Petit gain agréable | Pommes gagnées (le joueur) | Optionnel | `entity.experience_orb.pickup` |
| ⬜ | `coffres.loss` (son) | Grognement dégoûté | Chair putréfiée (le joueur) | Optionnel | `entity.zombie_villager.hurt` |
| ⬜ | `coffres.hint` (son) | Note claire et tenue : le code la joue à 4 hauteurs (grave pour 1 pomme, aiguë pour 4) | Pouvoir de l'intrus, quand il vise un coffre à moins de 6 blocs | Souhaité | `block.note_block.bell` |

### Trouve ton bloc

Rien : têtes de joueur et sons vanilla.

### Sumo

Rien de nouveau : on garde l'affichage de ton Sumo existant tel quel.

---

## Ce qu'il me faut pour chaque livraison

Pour chaque ressource livrée : le fichier (PNG ou OGG), passer son statut à ✅, et me dire si tu
as changé la taille. Je m'occupe de `hud.json`, `sounds.json`, des modèles d'objet et du branchement
dans le code.
