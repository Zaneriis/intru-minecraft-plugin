# Bots Mineflayer

Des clients Minecraft automatisés (Mineflayer) se connectent à un vrai serveur Paper 26.3 avec le plugin et
vérifient **ce qu'un joueur reçoit** : titres, boss bars, sons, objets dans la barre, entités au-dessus des têtes,
gamemode. La checklist manuelle de chaque PR ne garde que le rendu visuel et sonore.

## Lancer en local

```bash
mvn -B clean verify                      # produit target/Intrus.jar
cd bots && npm ci && cd ..
scripts/bots-test.sh target/Intrus.jar   # télécharge Paper, ViaVersion et ViaBackwards (versions épinglées : PAPER_BUILD, VIA_VERSION), joue tous les scénarios
SCENARIO=partie scripts/bots-test.sh target/Intrus.jar   # seulement les scénarios dont le nom contient « partie »
```

## Pourquoi ViaVersion ?

Mineflayer ne publie pas encore les données de Minecraft 26.3. Les bots se connectent donc avec le protocole
**26.1** (`BOT_MC_VERSION`) et **ViaVersion + ViaBackwards**, installés uniquement sur ce serveur de test,
traduisent vers 26.3. Conséquence : on vérifie ce que le serveur envoie, traduit pour un client 26.1. Les
détails de rendu propres à 26.3 restent à vérifier à la main. Quand Mineflayer supportera 26.3, il suffira de
changer `BOT_MC_VERSION` et de retirer Via.

## Écrire un scénario

Un fichier dans `bots/scenarios/` (joués dans l'ordre alphabétique) :

```js
module.exports = {
  name: 'Description lisible',
  timeout: 60000, // optionnel
  async run(ctx) {
    // ctx.admin : bot opérateur (« Admin », joue aussi) ; ctx.players : Alice, Bob, Carol ; ctx.everyone : les quatre
    await ctx.cmd('start');                    // commande /intrus start
    await ctx.waitPhase('BRIEFING');           // attend une étape de la partie
    const alice = ctx.players.Alice;
    await alice.waitFor('title', (e) => e.text.includes('Vainqueur')); // ce que le bot a reçu
    alice.hotbar(4);                           // nom de l'objet de la barre rapide
  },
};
```

Journal de chaque bot (`client.log`) : `title`, `subtitle`, `title_clear`, `bossbar_add`, `bossbar_title`,
`bossbar_remove`, `chat`, `sound` (descriptif brut du paquet). Entre deux scénarios, le lanceur arrête la partie
et remet tout le monde « joueur ».

La configuration du plugin pendant les scénarios est `bots/fixtures/config.yml` (1 manche, durées raccourcies).
